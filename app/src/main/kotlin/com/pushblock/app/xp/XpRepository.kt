package com.pushblock.app.xp

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.pushblock.app.stats.StatsData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
 * Les écritures Room se font hors du fil appelant : l'état en mémoire est à jour tout de suite, la base le suit. Une clé déjà présente
 * dans la vue n'est jamais proposée, et Room ignore de toute façon une clé existante.
 */
object XpRepository {
    private val START_DAY = longPreferencesKey("xp_start_day")
    private val GOAL_DAY = longPreferencesKey("xp_goal_day")
    private val GOAL_START = intPreferencesKey("xp_goal_start")
    private val REWARDS_GRANTED = stringSetPreferencesKey("xp_rewards_granted")
    private val HIGH_WATER = longPreferencesKey("xp_high_water_ms")
    private val BADGES_PENDING = stringPreferencesKey("xp_badges_pending")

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
    private var lastStreak = 0
    private var database: XpDatabase? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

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

    /** Tests : attend la fin de toutes les écritures lancées (déterministe, sans délai ni sondage). */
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
     */
    suspend fun ensureLoaded(context: Context, today: Long, ledger: XpLedgerStore? = null) {
        if (loaded) return
        val ctx = context.applicationContext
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
        val entries = s.load()
        synchronized(lock) {
            if (loaded) return
            store = s
            startDay = start
            goalDay = prefs[GOAL_DAY] ?: Long.MIN_VALUE
            goalStart = prefs[GOAL_START] ?: 0
            granted = prefs[REWARDS_GRANTED].orEmpty()
            highWater = prefs[HIGH_WATER] ?: 0L
            _pendingBadges.value = prefs[BADGES_PENDING].orEmpty().split(',').mapNotNull { k -> BadgeFamilies.parse("badge:$k") }
            view = XpLedgerView(entries)
            _state.value = XpState.from(entries)
            loaded = true
        }
    }

    /** Tests : simule un nouveau démarrage du processus (mémoire vidée, stockage conservé). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() {
        synchronized(lock) {
            loaded = false
            view = XpLedgerView(emptyList())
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
     * Renvoie le gain du défi (null si le journal n'est pas chargé ou si ce défi y était déjà).
     */
    fun recordChallenge(context: Context, free: Boolean, reps: Int, atMs: Long, inputs: XpInputs): XpGain? {
        if (!loaded || XpClock.isFuture(atMs, clock())) return null
        var gain: XpGain? = null
        change(context) { v ->
            val r = XpEngine.afterChallenge(v, free, reps, atMs, contextFor(context, inputs))
            gain = r.gain
            r.entries
        }
        _lastGain.value = gain
        return gain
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
        val rebuilt = XpRebuild.fromHistory(inputs.stats, fromDay, contextFor(ctx, inputs), clock())
        val resulting = synchronized(lock) { XpState.from(view.entries + rebuilt.filter { !view.has(it.key) }.distinctBy { it.key }).level }
        LevelSeenRepository.acknowledge(ctx, resulting) // ÉCRIT (attendu) avant que le nouvel état d'XP soit publié par change()
        change(ctx) { rebuilt }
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
            startDay = today
            _state.value = XpState.from(emptyList())
        }
        io {
            store?.clear()
            ctx.journeyDataStore.edit { it[START_DAY] = today }
        }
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

    /** Applique la décision [decide] sur le journal courant, met l'état à jour, puis persiste ce qui est nouveau. */
    private fun change(context: Context, decide: (XpLedgerView) -> List<XpEntry>) {
        val ctx = context.applicationContext
        val added: List<XpEntry>
        val newGrants: Set<String>
        val badgesNow: List<TierId>
        synchronized(lock) {
            // Garde d'horloge : si l'horloge a reculé au-delà de la tolérance, aucune XP n'est créditée (ni défi, ni jour, ni badge).
            val check = XpClock.check(clock(), highWater)
            if (!check.allowed) return
            if (check.highWaterMs != highWater) {
                highWater = check.highWaterMs
                val hw = highWater
                io { ctx.journeyDataStore.edit { it[HIGH_WATER] = hw } }
            }
            val proposed = decide(view)
            added = proposed.filter { !view.has(it.key) }.distinctBy { it.key }
            if (added.isEmpty()) return
            view += added
            val st = XpState.from(view.entries).withStreak(lastStreak)
            _state.value = st
            newGrants = LevelRewards.toGrant(st.level, granted).map { it.id }.toSet()
            granted = granted + newGrants
        }
        badgesNow = added.mapNotNull { e -> if (e.source == XpSource.BADGE) BadgeFamilies.parse(e.key) else null }
        if (badgesNow.isNotEmpty()) {
            _pendingBadges.value = _pendingBadges.value + badgesNow
            persistPendingBadges(ctx)
        }
        io {
            store?.credit(added)
            if (newGrants.isNotEmpty()) ctx.journeyDataStore.edit { it[REWARDS_GRANTED] = granted }
        }
    }

    /** La snackbar du premier badge en attente vient d'être montrée : on le retire. */
    fun dismissBadgeNotice(context: Context) {
        if (_pendingBadges.value.isEmpty()) return
        _pendingBadges.value = _pendingBadges.value.drop(1)
        persistPendingBadges(context.applicationContext)
    }

    private fun persistPendingBadges(ctx: Context) {
        val text = _pendingBadges.value.joinToString(",") { "${it.family}:${it.n}" }
        io { ctx.journeyDataStore.edit { it[BADGES_PENDING] = text } }
    }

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
            _state.value = _state.value.withStreak(streak)
        }
        return xc
    }
}
