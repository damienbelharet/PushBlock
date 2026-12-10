package com.pushblock.app.xp

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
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
    /**
     * Heure de confiance du dernier avancement (instant des bonus, PLAN_horloge_serie.md §16.1). [Long.MIN_VALUE] (tests) : l'instant
     * d'une décision est alors « dernier instant du journal + 1 ».
     */
    val nowMs: Long = Long.MIN_VALUE,
)

/** Fin du jour provisoire lue dans les stats (§16.2) : premier jour confirmé et clé de correction `"<from>><to>"` éventuelle. */
data class ProvisionalEnd(val confirmedFrom: Long, val correction: String?)

/**
 * XP en mémoire (journal chargé une fois, état dérivé en StateFlow) + persistance : journal dans Room (clé primaire = idempotence),
 * petites valeurs dans le DataStore « journey ». Toute la logique est dans [XpEngine].
 *
 * **Écrire puis publier (P9 du chantier horloge + série)** : une décision met à jour la vue en mémoire tout de suite (ce qui empêche de
 * créditer deux fois la même clé), mais l'état d'XP, le dernier gain et les badges en attente ne sont publiés qu'APRÈS l'écriture Room,
 * hors du fil appelant ([commit]). Une écriture qui échoue est gardée et retentée à la décision suivante, sans plantage. Au chargement :
 * rattrapage des défis présents dans les statistiques et absents du journal, puis plancher d'XP (Q9) : le journal relu n'est jamais
 * publié sous le plus haut total déjà publié (entrée de réparation [XpSource.REPAIR]).
 *
 * **Phase 4a (PLAN_horloge_serie.md §16.1, §16.2)** : plus aucune horloge ni aucun refus global ; le jour vient de [XpInputs.today]
 * (jour de confiance), l'instant des défis vient des stats, celui des bonus de [XpInputs.nowMs] (toujours après tout le journal).
 * Fin du jour provisoire d'une installation neuve : entrées décalées en place ([onProvisionalEnd], [writeCorrection]), dans l'ordre
 * stats → XP → ancre, et jour de départ effectif = premier jour confirmé.
 */
object XpRepository {
    private const val TAG = "PushBlockXp"
    private val START_DAY = longPreferencesKey("xp_start_day")

    /** Le jour de départ a été posé pendant le jour provisoire : départ effectif = `confirmed_from` des stats (§16.2). */
    private val START_PROVISIONAL = booleanPreferencesKey("xp_start_provisional")
    private val GOAL_DAY = longPreferencesKey("xp_goal_day")
    private val GOAL_START = intPreferencesKey("xp_goal_start")
    private val REWARDS_GRANTED = stringSetPreferencesKey("xp_rewards_granted")

    /** Ancien repère de la garde d'horloge (supprimée en phase 4) : effacé au chargement. */
    private val OLD_HIGH_WATER = longPreferencesKey("xp_high_water_ms")
    private val BADGES_PENDING = stringPreferencesKey("xp_badges_pending")

    /** Plus haut total d'XP publié (plancher, Q9) : écrit AVANT toute publication qui le dépasse. */
    private val PUBLISHED_MAX = longPreferencesKey("xp_published_max")

    /** Clés de l'ancien Parcours (compteur à vie, niveaux, badges) : abandonnées à la migration. */
    private val OLD_KEYS = listOf("lifetime", "level_dates", "badge_dates", "pending").map { stringPreferencesKey(it) } +
        listOf(intPreferencesKey("free_challenges")) +
        listOf(androidx.datastore.preferences.core.booleanPreferencesKey("badges_seeded"))

    /** Relance d'une fin de jour provisoire en échec : 1 s, 2 s, 4 s… plafonnée à 30 s (§16.2). */
    private const val RETRY_MAX_MS = 30_000L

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

    private val lock = Any()
    @Volatile private var loaded = false
    private var view = XpLedgerView(emptyList())
    private var store: XpLedgerStore? = null
    private var appCtx: Context? = null
    private var startDay = Long.MIN_VALUE
    private var startProvisional = false
    private var goalDay = Long.MIN_VALUE
    private var goalStart = 0
    private var granted: Set<String> = emptySet()
    @Volatile private var lastStreak = 0
    private var database: XpDatabase? = null
    private var databasePath: String? = null
    private const val DB_NAME = "xp.db"

    /** Entrées décidées (déjà dans [view]) mais pas encore écrites dans le journal : exclues de l'état publié (gardé par [lock]). */
    private val unwritten = LinkedHashMap<String, XpEntry>()

    /**
     * Fin du jour provisoire décidée en mémoire mais pas encore écrite (décalage + marqueur dans Room, puis `journey`). Tant qu'elle
     * est là, [commit] n'écrit aucune autre entrée et ne publie rien. [statsWritten] : les stats (clé `correction_done`) sont sur le
     * disque ; avant, rien n'est tenté (ordre stats → XP → ancre).
     */
    private data class PendingEnd(val start: Long, val delta: Long, val marker: XpEntry?, val statsWritten: Boolean)
    private var pendingEnd: PendingEnd? = null

    /** Tests : stockage utilisé quand [ensureLoaded] n'en reçoit pas (chargement par `UsageTracker`). */
    @androidx.annotation.VisibleForTesting
    internal var ledgerForTest: XpLedgerStore? = null

    /** Tests : premier délai de relance d'une fin de jour provisoire en échec (1 s en vrai). */
    @androidx.annotation.VisibleForTesting
    internal var retryBaseMs = 1_000L
    private var retryDelayMs = 1_000L
    private var retryJob: Job? = null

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

    /** Écritures en cours (remplaçable par les tests de course de [flush], sans réflexion). */
    @androidx.annotation.VisibleForTesting
    internal var writes = CopyOnWriteArrayList<Job>()

    /**
     * Lancée en LAZY : la tâche est inscrite dans [writes] et son retrait branché AVANT qu'elle puisse s'exécuter (sinon le bloc pouvait tourner,
     * voire finir, avant d'être suivi par [flush]).
     */
    @androidx.annotation.VisibleForTesting
    internal fun io(block: suspend () -> Unit): Job {
        val job = ioScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) { writeLock.withLock { block() } }
        val list = writes
        list.add(job)
        job.invokeOnCompletion { list.remove(job) }
        job.start()
        return job
    }

    /**
     * Attend la fin de toutes les écritures lancées (déterministe, sans délai ni sondage) : l'état est alors publié. Utilisé par les
     * tests et par l'écran de fin du défi libre (qui fige l'XP d'arrivée à sa première composition). Une relance en attente de son
     * délai (fin de jour provisoire en échec) n'est pas attendue : [flush] rend toujours la main.
     */
    internal suspend fun flush() {
        while (true) {
            // Copie instantanée (toArray) : `toList()` lit la taille PUIS `get(0)`, et une écriture qui se termine entre les deux (retirée par
            // invokeOnCompletion) donnait ArrayIndexOutOfBoundsException (vu le 21/11 dans CorrectionTueAvantJourneyTest).
            // La copie ne perd ni ne double rien : un seul tableau lu d'un coup (chaque écriture présente y est une fois), une écriture n'est retirée
            // qu'une fois terminée, une écriture ajoutée après la copie est vue au tour suivant (la boucle ne rend la main que sur une liste vide).
            val pending = ArrayList(writes)
            if (pending.isEmpty()) return
            pending.joinAll()
        }
    }

    /**
     * Charge le journal (idempotent). Premier lancement avec le journal d'XP : départ propre — les anciennes données du Parcours sont
     * effacées, le jour de départ est [today] (noté « provisoire » si [provisional] : jour provisoire d'une installation neuve), le
     * niveau est 1 avec 0 XP.
     *
     * Avant la première publication :
     * 0. fin du jour provisoire ([provisionalEnd], lu au début du chargement) : décalage des entrées et jour de départ figé, AVANT tout
     *    rattrapage (un défi rattrapé doit voir les pompes décalées sur son jour) et avant le plancher (§16.2) ;
     * 1. [stats] fournies : les défis de la veille et d'aujourd'hui (jamais avant le jour de départ) présents dans les statistiques et
     *    absents du journal sont crédités (processus tué avant l'écriture de l'XP, P9 / P18 ; mêmes clés `pushups:<instant>`) ;
     * 2. plancher (Q9) : si le journal relu est sous le plus haut total déjà publié, l'écart est recrédité (entrée de réparation).
     * 1 et 2 sont écrits en une seule fois. Une écriture qui échoue ne bloque pas le chargement (journalisée) : rien n'est écrit, le
     * plancher est tenu en mémoire et le rattrapage sera refait au chargement suivant.
     */
    suspend fun ensureLoaded(
        context: Context, today: Long, ledger: XpLedgerStore? = null, stats: StatsData? = null, provisional: Boolean = false,
        provisionalEnd: () -> ProvisionalEnd? = { null },
    ) {
        if (loaded) return
        loadLock.withLock { load(context.applicationContext, today, ledger, stats, provisional, provisionalEnd) }
    }

    private suspend fun load(
        ctx: Context, today: Long, ledger: XpLedgerStore?, stats: StatsData?, provisional: Boolean, provisionalEnd: () -> ProvisionalEnd?,
    ) {
        if (loaded) return
        val prefs = ctx.journeyDataStore.data.first()
        var start = prefs[START_DAY]
        var startProv = prefs[START_PROVISIONAL] == true
        if (start == null) {
            start = today
            startProv = provisional
            ctx.journeyDataStore.edit { p ->
                OLD_KEYS.forEach { k -> p.remove(k) }
                p[START_DAY] = today
                if (provisional) p[START_PROVISIONAL] = true else p.remove(START_PROVISIONAL)
            }
        }
        if (prefs[OLD_HIGH_WATER] != null) tryWrite { ctx.journeyDataStore.edit { it.remove(OLD_HIGH_WATER) } }
        val s = ledger ?: ledgerForTest ?: RoomXpLedger(database(ctx).dao())
        var entries = s.load()
        val floor = prefs[PUBLISHED_MAX] ?: 0L
        // 0. Fin du jour provisoire (correction_done des stats sans marqueur au journal, ou départ pas encore figé) : avant tout le reste.
        var pending: PendingEnd? = null
        val end = if (startProv) provisionalEnd() else null
        if (end != null) {
            val p = endFor(XpLedgerView(entries), end, statsWritten = true)
            if (p.marker != null) entries = shifted(entries, p.delta) + p.marker
            start = end.confirmedFrom
            startProv = false
            if (!tryWrite { writeEnd(ctx, s, p) }) pending = p
        }
        fun repairFor(list: List<XpEntry>): XpEntry? {
            val total = list.sumOf { it.amount.toLong() }
            if (total >= floor) return null
            val t = XpLedgerView(list).nextAtMs(0L)
            return XpEntry("${XpSource.REPAIR}:$t", today, t, XpSource.REPAIR, (floor - total).toInt())
        }
        // 1. Rattrapage des défis comptés dans les statistiques mais absents du journal, la veille et aujourd'hui seulement (Q2 de la
        //    phase 1), sur le journal déjà décalé.
        val missing = if (stats != null) XpRebuild.missingChallenges(stats, maxOf(start, today - 1), today, XpLedgerView(entries)) else emptyList()
        // 2. Plancher : jamais sous le plus haut total publié. Rattrapage et réparation sont écrits en UNE fois (une transaction) : soit
        //    tout, soit rien. Sinon un défi rattrapé en échec puis une réparation écrite le compteraient deux fois au chargement suivant.
        val held = ArrayList<XpEntry>()
        if (pending != null) {
            // Fin du jour provisoire pas encore écrite : les défis rattrapés attendent qu'elle le soit (jamais écrits avant le décalage) ;
            // d'ici là, le plancher est tenu en mémoire seulement.
            held += missing
            entries = entries + missing + listOfNotNull(repairFor(entries))
        } else {
            val written = missing + listOfNotNull(repairFor(entries + missing))
            entries = if (written.isNotEmpty() && tryCredit(s, written)) {
                entries + written
            } else {
                // Rien d'écrit : les défis seront rattrapés au chargement suivant ; d'ici là, le plancher est tenu en mémoire seulement
                // (la réparation, sur le disque, sera recalculée avec eux).
                entries + listOfNotNull(repairFor(entries))
            }
        }
        val heldKeys = held.mapTo(HashSet()) { it.key }
        val st = XpState.from(entries.filter { it.key !in heldKeys })
        if (st.totalXp > floor) tryWrite { ctx.journeyDataStore.edit { it[PUBLISHED_MAX] = st.totalXp.toLong() } }
        val keys = entries.mapTo(HashSet()) { it.key }
        synchronized(lock) {
            store = s
            appCtx = ctx
            startDay = start
            startProvisional = startProv
            pendingEnd = pending
            goalDay = prefs[GOAL_DAY] ?: Long.MIN_VALUE
            goalStart = prefs[GOAL_START] ?: 0
            granted = prefs[REWARDS_GRANTED].orEmpty()
            publishedMax = maxOf(floor, st.totalXp.toLong())
            // P23 : un badge en attente dont l'entrée n'a pas été écrite (processus tué entre les deux) est écarté ; il sera recrédité.
            _pendingBadges.value = prefs[BADGES_PENDING].orEmpty().split(',')
                .mapNotNull { k -> BadgeFamilies.parse("badge:$k") }.filter { it.key in keys }
            view = XpLedgerView(entries)
            held.forEach { unwritten[it.key] = it }
            _state.value = st
            loaded = true
        }
        if (pending != null) scheduleRetry(ctx)
    }

    /** Fin du jour provisoire à appliquer à [v] : décalage et marqueur seulement pour une correction de jour, une seule par installation. */
    private fun endFor(v: XpLedgerView, end: ProvisionalEnd, statsWritten: Boolean): PendingEnd {
        val parts = end.correction?.split('>')
        val from = parts?.getOrNull(0)?.toLongOrNull()
        val to = parts?.getOrNull(1)?.toLongOrNull()
        val delta = if (from != null && to != null) to - from else 0L
        val marker = if (delta != 0L && !v.hasCorrection) {
            val t = v.nextAtMs(0L)
            XpEntry("${XpSource.CORRECTION}:${end.correction}", to!!, t, XpSource.CORRECTION, 0)
        } else null
        return PendingEnd(end.confirmedFrom, delta, marker, statsWritten)
    }

    private fun shifted(list: List<XpEntry>, delta: Long): List<XpEntry> =
        if (delta == 0L) list else list.map { if (it.source == XpSource.CORRECTION) it else it.copy(day = it.day + delta) }

    /** Écriture de la fin du jour provisoire : décalage + marqueur (une transaction Room), puis jour de départ figé dans `journey`. */
    private suspend fun writeEnd(ctx: Context, s: XpLedgerStore, p: PendingEnd) {
        p.marker?.let { s.shiftDays(p.delta, it) }
        ctx.journeyDataStore.edit { it[START_DAY] = p.start; it.remove(START_PROVISIONAL) }
    }

    /**
     * Fin du jour provisoire vue à un avancement de l'horloge (appelé par `UsageTracker` après les stats, sous son verrou, à chaque
     * avancement où `confirmed_from` existe). Sans effet si le journal n'est pas chargé (le chargement s'en charge, étape 0) ou si le
     * départ n'était pas provisoire. Sinon, sous le verrou de l'XP et avant toute nouvelle décision : vue et entrées non écrites
     * décalées, départ effectif = premier jour confirmé, fin notée « à écrire » ([writeCorrection], après les stats). Renvoie vrai si
     * elle vient d'être appliquée (une sauvegarde doit suivre).
     */
    fun onProvisionalEnd(end: ProvisionalEnd): Boolean {
        if (!loaded) return false
        synchronized(lock) {
            if (!loaded || !startProvisional) return false
            val p = endFor(view, end, statsWritten = false)
            if (p.marker != null) {
                view = XpLedgerView(shifted(view.entries, p.delta) + p.marker)
                unwritten.replaceAll { _, e -> e.copy(day = e.day + p.delta) }
            }
            startDay = end.confirmedFrom
            startProvisional = false
            pendingEnd = p
            return true
        }
    }

    /**
     * Deuxième étape de la sauvegarde de `UsageTracker` (stats → XP → minuteur + ancre) : les stats viennent d'être écrites, la fin du
     * jour provisoire en attente est écrite (attendu). Une seule tentative : en échec, rien n'est perdu (reprise à chaque [commit] et par
     * une relance plafonnée à 30 s), et la sauvegarde continue. Ne prend ni [loadLock] ni [flush] : sans attente circulaire (§16.2).
     */
    suspend fun writeCorrection() {
        val job = synchronized(lock) {
            val pe = pendingEnd ?: return
            if (!loaded) return
            if (!pe.statsWritten) pendingEnd = pe.copy(statsWritten = true)
            val ctx = appCtx ?: return
            io { commit(ctx, null) }
        }
        job.join()
    }

    /** Relance une fin de jour provisoire en échec, une seule à la fois ; son délai n'est pas suivi par [flush]. */
    private fun scheduleRetry(ctx: Context) {
        synchronized(lock) {
            if (retryJob?.isActive == true) return
            val d = retryDelayMs
            retryDelayMs = minOf(d * 2, RETRY_MAX_MS)
            retryJob = ioScope.launch {
                delay(d)
                io { commit(ctx, null) }
            }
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
            appCtx = null
            granted = emptySet()
            _pendingBadges.value = emptyList()
            goalDay = Long.MIN_VALUE
            goalStart = 0
            startDay = Long.MIN_VALUE
            startProvisional = false
            pendingEnd = null
            retryJob?.cancel()
            retryJob = null
            retryDelayMs = retryBaseMs
            _state.value = XpState()
            lastStreak = 0
            _lastGain.value = null
        }
    }

    /**
     * Base Room du journal, gardée pour le processus et liée au FICHIER `xp.db` du contexte. Sur le téléphone ce chemin ne change jamais (une seule ouverture) ;
     * en test, Robolectric donne à chaque test son propre dossier de données : la base d'un test précédent de la même JVM n'est donc plus reprise (journal
     * partagé entre classes, chantier « tests indépendants de l'ordre »), alors qu'un redémarrage simulé ([resetForTest]) dans un même test retrouve bien son fichier.
     * L'ancienne base n'est pas fermée : une écriture tardive du test précédent pourrait encore s'y terminer.
     */
    private fun database(ctx: Context): XpDatabase {
        val path = ctx.getDatabasePath(DB_NAME).absolutePath
        database?.let { if (databasePath == path) return it }
        return Room.databaseBuilder(ctx, XpDatabase::class.java, DB_NAME).build().also { database = it; databasePath = path }
    }

    /** Tests : vide le journal Room du test en cours (hors du fil principal : Room l'interdit). */
    @androidx.annotation.VisibleForTesting
    internal suspend fun clearLedgerForTest(ctx: Context) {
        // Pas de fichier, rien à vider : inutile d'ouvrir (et de créer) une base.
        if (!ctx.getDatabasePath(DB_NAME).exists()) return
        val db = database(ctx)
        kotlinx.coroutines.withContext(Dispatchers.IO) { db.clearAllTables() }
    }

    /**
     * Un défi de pompes réussi à l'instant [atMs] (heure de confiance, tirée des stats) : crédite ses pompes sur [XpInputs.today], puis
     * l'objectif du jour et les badges qu'il déclenche. Renvoie le gain du défi (null si le journal n'est pas chargé ou si ce défi y était
     * déjà). L'état et [lastGain] sont publiés après l'écriture ([flush] pour l'attendre).
     */
    fun recordChallenge(context: Context, free: Boolean, reps: Int, atMs: Long, inputs: XpInputs): XpGain? {
        if (!loaded) return null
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
     * Défis de [stats] absents du journal (mêmes clés que le direct), jusqu'au jour [today] : lignes restées « à venir » au chargement
     * (processus tué entre les stats et l'ancre juste après minuit), rattrapées quand le jour de confiance les atteint
     * (PLAN_horloge_serie.md §15.9 : retardés, jamais perdus).
     */
    fun catchUpChallenges(context: Context, stats: StatsData, today: Long) {
        if (!loaded || stats.days.isEmpty()) return
        val from = stats.days.keys.min()
        change(context) { v -> XpRebuild.missingChallenges(stats, from, today, v) }
    }

    /** Rattrapage, objectif du jour et badges (appelé à l'ouverture de l'appli, à minuit et quand les données changent). */
    fun evaluate(context: Context, inputs: XpInputs) {
        if (!loaded) return
        change(context) { v -> XpEngine.evaluate(v, contextFor(context, inputs), v.nextAtMs(inputs.nowMs)) }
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
        val rebuilt = XpRebuild.fromHistory(inputs.stats, fromDay, xc, ledger)
        val resulting = synchronized(lock) { XpState.from(view.entries + rebuilt.filter { !view.has(it.key) }.distinctBy { it.key }).level }
        LevelSeenRepository.acknowledge(ctx, resulting) // ÉCRIT (attendu) avant que le nouvel état d'XP soit publié par change()
        // Objectif de pompes : une fois par jour (clé toujours neuve), même si le direct l'a crédité entre-temps.
        change(ctx) { v -> rebuilt.filter { it.source != XpSource.DAY_GOAL || !v.hasDayGoal(it.day) } }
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
            startProvisional = false
            pendingEnd = null
        }
        io {
            // Plancher remis à 0 AVANT de vider le journal (tué entre les deux : le chargement suivant le remonte au journal intact).
            ctx.journeyDataStore.edit { it[PUBLISHED_MAX] = 0L; it[START_DAY] = today; it.remove(START_PROVISIONAL) }
            publishedMax = 0L
            store?.clear()
            _state.value = XpState.from(emptyList())
        }
        flush()
    }

    /** Ajoute [amount] XP sans autre effet (outil développeur) : clé unique, jamais rejouée ; instant ≥ [nowMs] et après tout le journal. */
    fun debugAddXp(context: Context, amount: Int, today: Long, nowMs: Long) {
        if (!loaded || amount <= 0) return
        change(context) { v ->
            val t = v.nextAtMs(nowMs)
            listOf(XpEntry("debug:$t", today, t, "debug", amount))
        }
    }

    /** Crédite le prochain palier pas encore obtenu (famille par famille), avec son XP (outil développeur). */
    fun debugUnlockNextBadge(context: Context, today: Long, nowMs: Long) {
        if (!loaded) return
        val have = _state.value.tierDays
        val next = BadgeFamilies.all.flatMap { f -> f.tiers.indices.map { TierId(f.id, it + 1) } }.firstOrNull { it !in have } ?: return
        change(context) { v -> listOf(XpEntry(next.key, today, v.nextAtMs(nowMs), XpSource.BADGE, BadgeFamilies.tier(next).xp)) }
    }

    /**
     * Applique la décision [decide] sur le journal courant (vue en mémoire mise à jour tout de suite), puis lance [commit] : écriture,
     * puis publication. [gain] : dernier gain à publier après l'écriture. Renvoie faux si rien n'a été décidé. Plus aucune garde
     * d'horloge (phase 4) : les pompes réelles sont toujours créditées.
     */
    private fun change(context: Context, gain: () -> XpGain? = { null }, decide: (XpLedgerView) -> List<XpEntry>): Boolean {
        val ctx = context.applicationContext
        val decided: Boolean
        synchronized(lock) {
            val proposed = decide(view)
            val added = proposed.filter { !view.has(it.key) }.distinctBy { it.key }
            view += added
            added.forEach { unwritten[it.key] = it }
            decided = added.isNotEmpty()
            // Rien de nouveau ni d'écriture en échec à reprendre : rien à faire.
            if (unwritten.isEmpty() && pendingEnd == null) return false
        }
        val g = gain()
        io { commit(ctx, g) }
        return decided
    }

    /**
     * Écrit (attendu) tout ce qui est décidé et pas encore écrit, puis publie : « publié » implique « écrit » (P9). Ordre :
     * fin du jour provisoire en attente (§16.2 : rien d'autre n'est écrit ni publié avant elle), snackbars des nouveaux badges (P23),
     * entrées du journal, plus haut total publié (Q9), récompenses de niveau, état, dernier gain.
     * Une écriture qui échoue arrête là, sans plantage : les entrées restent à écrire et seront reprises par le [commit] suivant.
     * Seulement dans [io] (écritures sérialisées).
     */
    private suspend fun commit(ctx: Context, gain: XpGain?) {
        val s = store ?: return
        val pe = synchronized(lock) { pendingEnd }
        if (pe != null) {
            if (!pe.statsWritten) return // stats pas encore écrites : la sauvegarde de UsageTracker s'en charge
            if (!tryWrite { writeEnd(ctx, s, pe) }) {
                scheduleRetry(ctx)
                return
            }
            synchronized(lock) {
                if (pendingEnd === pe) pendingEnd = null
                retryDelayMs = retryBaseMs
            }
        }
        // Lot pris sous le verrou : si une fin de jour provisoire vient d'être décidée, rien n'est écrit avant elle.
        val batch = synchronized(lock) { if (pendingEnd != null) return; unwritten.values.toList() }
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
        // Une fin de jour provisoire décidée pendant l'écriture du lot : publication après elle seulement.
        val shown = synchronized(lock) { if (pendingEnd != null) return; view.entries.filter { it.key !in unwritten } }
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
