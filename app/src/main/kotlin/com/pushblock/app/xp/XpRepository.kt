package com.pushblock.app.xp

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.pushblock.app.stats.StatsData
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.CopyOnWriteArrayList

internal val Context.journeyDataStore by preferencesDataStore(name = "journey")

/** Ce que le dépôt lit hors du journal pour décider des crédits (construit par UsageTracker). */
data class XpInputs(
    val stats: StatsData,
    val today: Long,
    val thresholdsMs: Map<String, Long>,
    val blockedNow: Boolean,
    val dailyGoal: Int,
    /** Au moins une appli surveillée éligible maintenant (récompenses liées aux limites : voir [AppEligibility]). */
    val eligibleNow: Boolean = true,
)

/**
 * XP en mémoire (journal chargé une fois, état dérivé en StateFlow) + persistance : journal dans Room (clé primaire = idempotence),
 * petites valeurs dans le DataStore « journey ». Toute la logique est dans [XpEngine].
 *
 * **Écrire puis publier (P9 du chantier horloge + série)** : une décision met à jour la vue en mémoire tout de suite (ce qui empêche de
 * créditer deux fois la même clé), mais l'état d'XP, le dernier gain et les badges en attente ne sont publiés qu'APRÈS l'écriture Room,
 * hors du fil appelant ([commit]). Une écriture qui échoue est gardée et retentée à la décision suivante, sans plantage. Au chargement :
 * rattrapage des défis présents dans les statistiques et absents du journal, puis plancher d'XP (Q9) : le journal relu n'est jamais
 * publié sous le plus haut total déjà publié (entrée de réparation [XpSource.REPAIR]).
 */
object XpRepository {
    private const val TAG = "PushBlockXp"
    private val START_DAY = longPreferencesKey("xp_start_day")
    private val GOAL_DAY = longPreferencesKey("xp_goal_day")
    private val GOAL_START = intPreferencesKey("xp_goal_start")
    private val REWARDS_GRANTED = stringSetPreferencesKey("xp_rewards_granted")
    private val HIGH_WATER = longPreferencesKey("xp_high_water_ms")
    private val BADGES_PENDING = stringPreferencesKey("xp_badges_pending")

    /** Plus haut total d'XP publié (plancher, Q9) : écrit AVANT toute publication qui le dépasse. */
    private val PUBLISHED_MAX = longPreferencesKey("xp_published_max")

    /** Clés de l'ancien Parcours (compteur à vie, niveaux, badges) : abandonnées à la migration. */
    private val OLD_KEYS = listOf("lifetime", "level_dates", "badge_dates", "pending").map { stringPreferencesKey(it) } +
        listOf(intPreferencesKey("free_challenges")) +
        listOf(androidx.datastore.preferences.core.booleanPreferencesKey("badges_seeded"))

    private val _state = MutableStateFlow(XpState())
    val state: StateFlow<XpState> = _state.asStateFlow()

    /** Dernier gain de pompes (écran de fin d'un défi). */
    private val _lastGain = MutableStateFlow<XpGain?>(null)
    val lastGain: StateFlow<XpGain?> = _lastGain.asStateFlow()

    /**
     * Badges crédités dont la snackbar « Badge … · +N XP » n'a pas encore été montrée (dans l'ordre) : mémorisés, donc montrés à la
     * prochaine ouverture si l'appli n'était pas au premier plan. [dismissBadgeNotice] retire le premier une fois affiché.
     */
    private val _pendingBadges = MutableStateFlow<List<TierId>>(emptyList())
    val pendingBadges: StateFlow<List<TierId>> = _pendingBadges.asStateFlow()

    /** Horloge (ms) : remplaçable par les tests. */
    internal var clock: () -> Long = { System.currentTimeMillis() }
    private var highWater = 0L

    private val lock = Any()
    @Volatile private var loaded = false
    private var view = XpLedgerView(emptyList())
    private var store: XpLedgerStore? = null
    private var startDay = Long.MIN_VALUE
    private var goalDay = Long.MIN_VALUE
    private var goalStart = 0
    private var granted: Set<String> = emptySet()
    @Volatile private var lastStreak = 0
    private var database: XpDatabase? = null

    /** Entrées décidées (déjà dans [view]) mais pas encore écrites dans le journal : exclues de l'état publié (gardé par [lock]). */
    private val unwritten = LinkedHashMap<String, XpEntry>()

    /** Plus haut total publié (Q9), relu au chargement ; ne change que dans [io] et au chargement. */
    private var publishedMax = 0L

    /** Un seul chargement à la fois : le rattrapage et la réparation du plancher ne doivent jamais être faits deux fois. */
    private val loadLock = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) + CoroutineExceptionHandler { _, e -> Log.e(TAG, "écriture d'XP en échec", e) },
    )

    /**
     * Écritures en arrière-plan **dans l'ordre d'appel** : `limitedParallelism(1)` ne suffit pas (une coroutine suspendue dans DataStore libère
     * la place), deux écritures de la même clé pouvaient donc se doubler et laisser la plus ancienne valeur ; le verrou, pris dans l'ordre de
     * lancement, les sérialise. Les tâches en cours sont suivies pour [flush].
     */
    private val writeLock = Mutex()
    private val writes = CopyOnWriteArrayList<Job>()

    private fun io(block: suspend () -> Unit) {
        val job = ioScope.launch { writeLock.withLock { block() } }
        writes += job
        job.invokeOnCompletion { writes -= job }
    }

    /**
     * Attend la fin de toutes les écritures lancées (déterministe, sans délai ni sondage) : l'état est alors publié. Utilisé par les
     * tests et par l'écran de fin du défi libre (qui fige l'XP d'arrivée à sa première composition).
     */
    internal suspend fun flush() {
        while (true) {
            val pending = writes.toList()
            if (pending.isEmpty()) return
            pending.joinAll()
        }
    }

    /**
     * Charge le journal (idempotent). Premier lancement avec le journal d'XP : départ propre — les anciennes données du Parcours sont
     * effacées, le jour de départ est [today], le niveau est 1 avec 0 XP.
     *
     * Avant la première publication :
     * 1. [stats] fournies : les défis de la veille et d'aujourd'hui (jamais avant le jour de départ) présents dans les statistiques et
     *    absents du journal sont crédités (processus tué avant l'écriture de l'XP, P9 / P18 ; mêmes clés `pushups:<instant>`) ;
     * 2. plancher (Q9) : si le journal relu est sous le plus haut total déjà publié, l'écart est recrédité (entrée de réparation).
     * 1 et 2 sont écrits en une seule fois. Une écriture qui échoue ne bloque pas le chargement (journalisée) : rien n'est écrit, le
     * plancher est tenu en mémoire et le rattrapage sera refait au chargement suivant.
     */
    suspend fun ensureLoaded(context: Context, today: Long, ledger: XpLedgerStore? = null, stats: StatsData? = null) {
        if (loaded) return
        loadLock.withLock { load(context.applicationContext, today, ledger, stats) }
    }

    private suspend fun load(ctx: Context, today: Long, ledger: XpLedgerStore?, stats: StatsData?) {
        if (loaded) return
        val prefs = ctx.journeyDataStore.data.first()
        var start = prefs[START_DAY]
        if (start == null) {
            start = today
            ctx.journeyDataStore.edit { p ->
                OLD_KEYS.forEach { k -> p.remove(k) }
                p[START_DAY] = today
            }
        }
        val s = ledger ?: RoomXpLedger(database(ctx).dao())
        var entries = s.load()
        val hw = prefs[HIGH_WATER] ?: 0L
        val floor = prefs[PUBLISHED_MAX] ?: 0L
        val now = clock()
        fun repairFor(list: List<XpEntry>): XpEntry? {
            val total = list.sumOf { it.amount.toLong() }
            return if (total >= floor) null else XpEntry("${XpSource.REPAIR}:$now", today, now, XpSource.REPAIR, (floor - total).toInt())
        }
        // 1. Rattrapage des défis comptés dans les statistiques mais absents du journal, la veille et aujourd'hui seulement (Q2 de la
        //    phase 1), garde d'horloge respectée comme en direct.
        val missing = if (stats != null && XpClock.check(now, hw).allowed) {
            XpRebuild.missingChallenges(stats, maxOf(start, today - 1), today, XpLedgerView(entries), now)
        } else emptyList()
        // 2. Plancher : jamais sous le plus haut total publié. Rattrapage et réparation sont écrits en UNE fois (une transaction) : soit
        //    tout, soit rien. Sinon un défi rattrapé en échec puis une réparation écrite le compteraient deux fois au chargement suivant.
        val written = missing + listOfNotNull(repairFor(entries + missing))
        if (written.isNotEmpty() && tryCredit(s, written)) {
            entries = entries + written
        } else {
            // Rien d'écrit : les défis seront rattrapés au chargement suivant ; d'ici là, le plancher est tenu en mémoire seulement
            // (la réparation, sur le disque, sera recalculée avec eux).
            entries = entries + listOfNotNull(repairFor(entries))
        }
        val st = XpState.from(entries)
        if (st.totalXp > floor) tryWrite { ctx.journeyDataStore.edit { it[PUBLISHED_MAX] = st.totalXp.toLong() } }
        val keys = entries.mapTo(HashSet()) { it.key }
        synchronized(lock) {
            store = s
            startDay = start
            goalDay = prefs[GOAL_DAY] ?: Long.MIN_VALUE
            goalStart = prefs[GOAL_START] ?: 0
            granted = prefs[REWARDS_GRANTED].orEmpty()
            highWater = hw
            publishedMax = maxOf(floor, st.totalXp.toLong())
            // P23 : un badge en attente dont l'entrée n'a pas été écrite (processus tué entre les deux) est écarté ; il sera recrédité.
            _pendingBadges.value = prefs[BADGES_PENDING].orEmpty().split(',')
                .mapNotNull { k -> BadgeFamilies.parse("badge:$k") }.filter { it.key in keys }
            view = XpLedgerView(entries)
            _state.value = st
            loaded = true
        }
    }

    /** Écrit dans le journal ; faux (journalisé, sans plantage) si l'écriture échoue. */
    private suspend fun tryCredit(s: XpLedgerStore, entries: List<XpEntry>): Boolean = tryWrite { s.credit(entries) }

    private suspend fun tryWrite(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "écriture d'XP en échec", e)
        false
    }

    /** Tests : simule un nouveau démarrage du processus (mémoire vidée, stockage conservé). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() {
        synchronized(lock) {
            loaded = false
            view = XpLedgerView(emptyList())
            unwritten.clear()
            publishedMax = 0L
            store = null
            granted = emptySet()
            highWater = 0L
            _pendingBadges.value = emptyList()
            clock = { System.currentTimeMillis() }
            goalDay = Long.MIN_VALUE
            goalStart = 0
            startDay = Long.MIN_VALUE
            _state.value = XpState()
            lastStreak = 0
            _lastGain.value = null
        }
    }

    private fun database(ctx: Context): XpDatabase =
        database ?: Room.databaseBuilder(ctx, XpDatabase::class.java, "xp.db").build().also { database = it }

    /**
     * Un défi de pompes réussi à l'instant [atMs] : crédite ses pompes, puis l'objectif du jour et les badges qu'il déclenche.
     * Renvoie le gain du défi (null si le journal n'est pas chargé ou si ce défi y était déjà). L'état et [lastGain] sont publiés
     * après l'écriture ([flush] pour l'attendre).
     */
    fun recordChallenge(context: Context, free: Boolean, reps: Int, atMs: Long, inputs: XpInputs): XpGain? {
        if (!loaded || XpClock.isFuture(atMs, clock())) return null
        var gain: XpGain? = null
        val decided = change(context, { gain }) { v ->
            val r = XpEngine.afterChallenge(v, free, reps, atMs, contextFor(context, inputs))
            gain = r.gain
            r.entries
        }
        if (!decided) _lastGain.value = null
        return gain
    }

    /**
     * Défis de [stats] absents du journal (mêmes clés que le direct, garde d'horloge comprise), jusqu'au jour [today] : lignes restées
     * « à venir » au chargement (processus tué entre les stats et l'ancre juste après minuit), rattrapées quand le jour de confiance
     * les atteint (PLAN_horloge_serie.md §15.9 : retardés, jamais perdus).
     */
    fun catchUpChallenges(context: Context, stats: StatsData, today: Long) {
        if (!loaded || stats.days.isEmpty()) return
        val from = stats.days.keys.min()
        change(context) { v -> XpRebuild.missingChallenges(stats, from, today, v, clock()) }
    }

    /** Rattrapage, objectif du jour et badges (appelé à l'ouverture de l'appli, à minuit et quand les données changent). */
    fun evaluate(context: Context, inputs: XpInputs) {
        if (!loaded) return
        change(context) { v -> XpEngine.evaluate(v, contextFor(context, inputs), System.currentTimeMillis()) }
    }

    /**
     * Reconstruit l'XP depuis l'historique des statistiques ([XpRebuild], mêmes clés que le direct : sans effet sur ce qui est déjà au journal).
     * **Aucun écran de montée de niveau** : le niveau résultant est marqué « vu » AVANT que l'état soit publié, même si la reconstruction
     * fait monter le niveau (docs/PLAN_levelup.md §4.1).
     */
    suspend fun rebuildFromHistory(context: Context, inputs: XpInputs, fromDay: Long) {
        if (!loaded) return
        val ctx = context.applicationContext
        val xc = contextFor(ctx, inputs)
        val ledger = synchronized(lock) { view } // P20 : calculé sur le journal réel, pas sur un journal vide
        val rebuilt = XpRebuild.fromHistory(inputs.stats, fromDay, xc, ledger, clock())
        val resulting = synchronized(lock) { XpState.from(view.entries + rebuilt.filter { !view.has(it.key) }.distinctBy { it.key }).level }
        LevelSeenRepository.acknowledge(ctx, resulting) // ÉCRIT (attendu) avant que le nouvel état d'XP soit publié par change()
        change(ctx) { rebuilt }
        flush() // au retour, l'état reconstruit est écrit et publié
    }

    /** Entrées du journal d'un jour (détail de l'XP du jour). */
    fun entriesOfDay(day: Long): List<XpEntry> = synchronized(lock) { view.entries.filter { it.day == day } }

    /** Remet l'XP à zéro : journal vidé, nouveau jour de départ = [today] (outil développeur). */
    suspend fun debugReset(context: Context, today: Long) {
        if (!loaded) return
        val ctx = context.applicationContext
        LevelSeenRepository.reset(ctx, 1) // écrit (attendu) avant de publier l'XP remise à zéro : la remontée suivante sera montrée
        XpShownRepository.reset(ctx, com.pushblock.app.mouvement.XpPos(1, 0)) // idem pour la dernière valeur d'XP vue : rien d'animé au retour
        synchronized(lock) {
            view = XpLedgerView(emptyList())
            unwritten.clear()
            startDay = today
        }
        io {
            // Plancher remis à 0 AVANT de vider le journal (tué entre les deux : le chargement suivant le remonte au journal intact).
            ctx.journeyDataStore.edit { it[PUBLISHED_MAX] = 0L; it[START_DAY] = today }
            publishedMax = 0L
            store?.clear()
            _state.value = XpState.from(emptyList())
        }
        flush()
    }

    /** Ajoute [amount] XP sans autre effet (outil développeur) : clé unique, jamais rejouée. */
    fun debugAddXp(context: Context, amount: Int, today: Long) {
        if (!loaded || amount <= 0) return
        val now = System.currentTimeMillis()
        change(context) { listOf(XpEntry("debug:$now", today, now, "debug", amount)) }
    }

    /** Crédite le prochain palier pas encore obtenu (famille par famille), avec son XP (outil développeur). */
    fun debugUnlockNextBadge(context: Context, today: Long) {
        if (!loaded) return
        val have = _state.value.tierDays
        val next = BadgeFamilies.all.flatMap { f -> f.tiers.indices.map { TierId(f.id, it + 1) } }.firstOrNull { it !in have } ?: return
        change(context) { listOf(XpEntry(next.key, today, System.currentTimeMillis(), XpSource.BADGE, BadgeFamilies.tier(next).xp)) }
    }

    /**
     * Applique la décision [decide] sur le journal courant (vue en mémoire mise à jour tout de suite), puis lance [commit] : écriture,
     * puis publication. [gain] : dernier gain à publier après l'écriture. Renvoie faux si rien n'a été décidé.
     */
    private fun change(context: Context, gain: () -> XpGain? = { null }, decide: (XpLedgerView) -> List<XpEntry>): Boolean {
        val ctx = context.applicationContext
        val decided: Boolean
        synchronized(lock) {
            // Garde d'horloge : si l'horloge a reculé au-delà de la tolérance, aucune XP n'est créditée (ni défi, ni jour, ni badge).
            val check = XpClock.check(clock(), highWater)
            if (!check.allowed) return false
            if (check.highWaterMs != highWater) {
                highWater = check.highWaterMs
                val hw = highWater
                io { ctx.journeyDataStore.edit { it[HIGH_WATER] = hw } }
            }
            val proposed = decide(view)
            val added = proposed.filter { !view.has(it.key) }.distinctBy { it.key }
            view += added
            added.forEach { unwritten[it.key] = it }
            decided = added.isNotEmpty()
            // Rien de nouveau ni d'écriture en échec à reprendre : rien à faire.
            if (unwritten.isEmpty()) return false
        }
        val g = gain()
        io { commit(ctx, g) }
        return decided
    }

    /**
     * Écrit (attendu) tout ce qui est décidé et pas encore écrit, puis publie : « publié » implique « écrit » (P9). Ordre :
     * snackbars des nouveaux badges (P23), entrées du journal, plus haut total publié (Q9), récompenses de niveau, état, dernier gain.
     * Une écriture qui échoue arrête là, sans plantage : les entrées restent à écrire et seront reprises par le [commit] suivant.
     * Seulement dans [io] (écritures sérialisées).
     */
    private suspend fun commit(ctx: Context, gain: XpGain?) {
        val s = store ?: return
        val batch = synchronized(lock) { unwritten.values.toList() }
        if (batch.isNotEmpty()) {
            val badges = batch.mapNotNull { e -> if (e.source == XpSource.BADGE) BadgeFamilies.parse(e.key) else null }
            val newBadges = badges.filter { it !in _pendingBadges.value }
            // P23 : la snackbar est mémorisée AVANT l'entrée du journal (une snackbar sans entrée est écartée au chargement suivant).
            if (newBadges.isNotEmpty() &&
                !tryWrite { ctx.journeyDataStore.edit { it[BADGES_PENDING] = encodeBadges(_pendingBadges.value + newBadges) } }
            ) return
            if (!tryCredit(s, batch)) return
            synchronized(lock) { batch.forEach { unwritten.remove(it.key) } }
            if (newBadges.isNotEmpty()) _pendingBadges.update { cur -> cur + newBadges.filter { it !in cur } }
        }
        val shown = synchronized(lock) { view.entries.filter { it.key !in unwritten } }
        val st = XpState.from(shown)
        if (st.totalXp > publishedMax) {
            if (!tryWrite { ctx.journeyDataStore.edit { it[PUBLISHED_MAX] = st.totalXp.toLong() } }) return
            publishedMax = st.totalXp.toLong()
        }
        val newGrants = LevelRewards.toGrant(st.level, granted).map { it.id }.toSet()
        if (newGrants.isNotEmpty()) {
            val all = granted + newGrants
            if (tryWrite { ctx.journeyDataStore.edit { it[REWARDS_GRANTED] = all } }) granted = all
        }
        _state.value = st.withStreak(lastStreak)
        if (gain != null) _lastGain.value = gain
    }

    /** La snackbar du premier badge en attente vient d'être montrée : on le retire. */
    fun dismissBadgeNotice(context: Context) {
        if (_pendingBadges.value.isEmpty()) return
        _pendingBadges.update { it.drop(1) }
        val ctx = context.applicationContext
        // Liste relue au moment d'écrire (après un éventuel commit en cours) : un badge ajouté entre-temps n'est pas effacé du disque.
        io { ctx.journeyDataStore.edit { it[BADGES_PENDING] = encodeBadges(_pendingBadges.value) } }
    }

    private fun encodeBadges(badges: List<TierId>): String = badges.joinToString(",") { "${it.family}:${it.n}" }

    private fun contextFor(context: Context, i: XpInputs): XpContext {
        val ctx = context.applicationContext
        if (goalDay != i.today) {
            goalDay = i.today
            goalStart = i.dailyGoal
            val day = goalDay
            val goal = goalStart
            io { ctx.journeyDataStore.edit { it[GOAL_DAY] = day; it[GOAL_START] = goal } }
        }
        val xc = XpContext(i.stats, i.today, i.thresholdsMs, i.blockedNow, i.dailyGoal, goalStart, startDay, i.eligibleNow)
        val streak = XpEngine.streakOf(xc)
        if (streak != lastStreak) {
            lastStreak = streak
            _state.update { it.withStreak(streak) } // atomique : ne doit jamais écraser un état publié entre-temps par commit()
        }
        return xc
    }
}
