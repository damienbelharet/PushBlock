package com.pushblock.app.usage

import android.content.Context
import android.util.Log
import com.pushblock.app.block.BlockSettings
import com.pushblock.app.settings.AppLabels
import com.pushblock.app.settings.AppSettings
import com.pushblock.app.settings.MonitorableApps
import com.pushblock.app.settings.SettingsRepository
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.stats.StatsData
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.time.AndroidClockSource
import com.pushblock.app.time.AnchorMigration
import com.pushblock.app.time.ClockReading
import com.pushblock.app.time.ClockSource
import com.pushblock.app.time.ClockState
import com.pushblock.app.time.DayChange
import com.pushblock.app.time.Moment
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.time.TrustedClock
import com.pushblock.app.time.TrustedTime
import com.pushblock.app.xp.AppEligibility
import com.pushblock.app.xp.ProvisionalEnd
import com.pushblock.app.xp.XpInputs
import com.pushblock.app.xp.XpRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Seul appelant de [TrustedClock.advance] (PLAN_horloge_serie.md §15.3). Pur : la lecture des horloges est passée en entrée.
 * Garde l'ancre entre deux avancements, journalise les passages « horloge modifiée » / « cohérente » (Q33 : un message à chaque
 * passage, pas à chaque avancement) et rend un [Moment].
 */
internal class ClockDriver(private val onLog: (String) -> Unit = {}) {
    var anchor: TrustedAnchor? = null
        private set
    var last: TrustedTime? = null
        private set
    private var coherent = true

    fun advance(r: ClockReading): Moment {
        val t = TrustedClock.advance(anchor, r)
        anchor = t.anchor
        last = t
        if (t.coherent != coherent) {
            coherent = t.coherent
            onLog(
                if (!t.coherent) "horloge modifiée : heure du téléphone ignorée (écart ${r.wallMs - t.nowMs} ms)"
                else "horloge de nouveau cohérente",
            )
        }
        return Moment.of(t, r)
    }

    /**
     * Chargement (§15.2) : ancre sauvegardée, sinon graine de migration (jamais provisoire, Q26), sinon première ancre ; puis un
     * avancement. La grâce est reportée : ancienne grâce en heure murale convertie (migration, bornée à [jokerMaxMs]), ou reste
     * diminué du temps de ce démarrage après un redémarrage (Q32). Renvoie le moment et l'instantané à restaurer.
     */
    fun start(snapshot: UsageSnapshot?, r: ClockReading, jokerMaxMs: Long): Pair<Moment, UsageSnapshot?> {
        val saved = TrustedAnchor.decode(snapshot?.anchor)
        if (snapshot != null && saved != null) {
            anchor = saved
            val m = advance(r)
            val grace = if (m.rebooted) AnchorMigration.graceAfterReboot(snapshot.graceUntilElapsed, saved.lastElapsedMs, r.elapsedMs)
            else snapshot.graceUntilElapsed
            return m to snapshot.copy(graceUntilElapsed = grace)
        }
        anchor = snapshot?.let { AnchorMigration.seed(it.lastWallMs, it.lastElapsedMs, it.dayEpoch, r.zone) }
        val m = advance(r)
        val migrated = snapshot?.copy(graceUntilElapsed = AnchorMigration.graceFromWall(snapshot.graceUntil, r.wallMs, r.elapsedMs, jokerMaxMs))
        return m to migrated
    }
}

/**
 * Fin d'un défi libre (§17.2) : [gainedMs] = gain plafonné de CE défi ; [appliedPkg] / [appliedMs] = attribution directe (une seule
 * appli pouvait le recevoir), tout le crédit en attente compris ; [pendingMs] = crédit resté en attente (choix à faire, ou toutes
 * les applis bloquées).
 */
data class FreeOutcome(val gainedMs: Long, val appliedPkg: String?, val appliedMs: Long, val pendingMs: Long)

/**
 * Singleton qui relie le service d'accessibilité, l'UI et la persistance au [UsageTimer] pur.
 * Les accès au minuteur sont sérialisés par [lock] ; l'écriture disque se fait sur un thread unique.
 * Horloge : un seul avancement par opération ([advanceClock]), dont le [Moment] va au minuteur, au temps d'écran et aux stats.
 */
object UsageTracker {
    /** Cadence de sauvegarde pendant le comptage, en elapsedRealtime (un saut d'heure ne la bloque ni ne la déclenche). */
    private const val SAVE_EVERY_MS = 10_000L

    private val lock = Any()
    private const val TAG = "PushBlockA11y"

    private fun newDriver() = ClockDriver(onLog = { msg -> log(msg) })

    private fun newTimer() = UsageTimer(
        isIgnoredPackage = { it in imePackages },
        isForegroundCandidate = { foregroundCandidate(it) },
        activeWindowPackage = { activeWindowProvider() },
        onUsage = { day, pkg, ms -> StatsRepository.addUsage(day, pkg, ms) },
        // Nouveau jour (anti-horloge déjà appliqué par l'horloge de confiance) : les assouplissements en attente deviennent actifs.
        onRealMidnight = { SettingsRepository.applyMidnight(appContext) },
        // Phase 5a (§17.3) : supplément et crédit en attente d'un jour relus des stats (source unique), au chargement et à chaque
        // nouveau jour ; les stats sont déjà sous le moment (StatsRepository.onMoment, dans advanceClock, passe avant le minuteur).
        freeStateOf = { day -> StatsRepository.freeStateOf(day) },
    )

    /** Temps d'écran total, séparé du minuteur : il suit le premier plan que le minuteur a retenu (voir [mutate]). */
    private fun newScreenTime() = ScreenTimeTracker(
        isExcluded = { it == appContext?.packageName || screenTimeExcluded(it) },
        onUsage = { day, pkg, ms ->
            StatsRepository.addScreenTime(day, pkg, ms)
            screenTimeUnsaved = true
        },
    )

    private var driver = newDriver()
    private var timer = newTimer()
    private var screenTime = newScreenTime()
    private val eventLog = EventLog()
    private val _events = MutableStateFlow<List<EventLogEntry>>(emptyList())
    /** 30 derniers événements de fenêtre (le plus récent en premier), pour le panneau de debug. */
    val events: StateFlow<List<EventLogEntry>> = _events.asStateFlow()
    private val _state = MutableStateFlow(UsageState())
    val state: StateFlow<UsageState> = _state

    /** Packages des claviers installés : leurs événements ne changent pas l'appli au premier plan. */
    @Volatile var imePackages: Set<String> = emptySet()

    /** Règle de premier plan (appli lançable ou lanceur), fournie par le service ; tout accepté tant qu'elle n'est pas posée. */
    @Volatile var foregroundCandidate: (String) -> Boolean = { true }

    /** Packages jamais comptés dans le temps d'écran en plus de PushBlock (lanceur), fournis par le service. */
    @Volatile var screenTimeExcluded: (String) -> Boolean = { false }

    /** Package de la fenêtre d'application active (getWindows), fourni par le service. */
    @Volatile var activeWindowProvider: () -> String? = { null }

    private var appContext: Context? = null
    private var loaded = false
    private val loadedFlow = MutableStateFlow(false)
    private var started: Pair<Moment, UsageSnapshot?>? = null
    private var serviceConnected = false
    private var lastSaveElapsedMs = Long.MIN_VALUE
    private var screenTimeUnsaved = false
    private var lastFrozenDay = Long.MIN_VALUE
    private var deferred = StatsData()

    /** Une fin de jour provisoire vient d'être appliquée à l'XP : la sauvegarde suivante est forcée (elle l'écrit, §16.2). */
    private var xpEndToSave = false

    /** Repère de surveillance du dernier avancement (Q41) : sauvegardé avec l'ancre. */
    private var lastWatch: ServiceWatch? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val saveLock = Mutex()

    /** Tests : repart d'un minuteur non chargé (singleton de processus). */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTest() = synchronized(lock) {
        driver = newDriver()
        timer = newTimer()
        screenTime = newScreenTime()
        appContext = null
        loaded = false
        loadedFlow.value = false
        started = null
        serviceConnected = false
        lastSaveElapsedMs = Long.MIN_VALUE
        screenTimeUnsaved = false
        lastFrozenDay = Long.MIN_VALUE
        deferred = StatsData()
        xpEndToSave = false
        lastWatch = null
        _state.value = UsageState()
    }

    /** Tests : attend la fin des sauvegardes lancées (stats puis minuteur + ancre), y compris celles suspendues dans leur `edit`. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun awaitWritesForTest() = ioScope.launch { saveLock.withLock { } }.join()

    private fun log(msg: String) {
        Log.w(TAG, msg)
        eventLog.add(EventLogEntry(System.currentTimeMillis(), null, null, false, msg)) // heure du journal : diagnostic
        _events.value = eventLog.snapshot()
    }

    private fun source(): ClockSource = ClockState.source ?: error("ClockState.source non installée")

    /** LE point d'avancement de l'horloge de confiance (§15.3). Appelé sous [lock]. */
    private fun advanceClock(): Moment {
        val r = source().read()
        val m = driver.advance(r)
        ClockState.publish(driver.last!!, m, r)
        // Stats sous le moment (phase 3b) : jour provisoire, correction, plage enjambée, heure et fuseau des écritures qui suivent.
        StatsRepository.onMoment(m)
        // Phase 4a (§16.2) : fin du jour provisoire appliquée à l'XP en mémoire (sous le verrou de l'XP, avant toute décision) ; elle
        // est écrite par la sauvegarde qui suit, après les stats.
        if (!m.provisional) {
            val meta = StatsRepository.meta()
            val cf = meta.confirmedFrom
            if (cf != null && XpRepository.onProvisionalEnd(ProvisionalEnd(cf, meta.correctionDone))) xpEndToSave = true
        }
        return m
    }

    /**
     * Q41 : durée sans surveillance depuis le repère, ajoutée à la ligne de chaque jour (coupée aux minuits), AVANT la clôture des jours
     * ([freezePastDays]) : un jour est clos en connaissant sa coupure. [change] : changement de jour depuis le repère. Sous [lock].
     */
    private fun measureUnmonitored(m: Moment, change: DayChange?) {
        Unmonitored.parts(lastWatch, driver.anchor?.bootCount, m, change).forEach { (day, ms) -> StatsRepository.addUnmonitored(day, ms) }
    }

    /**
     * Après l'opération d'un avancement : repère de surveillance mis à jour (état du service APRÈS l'opération) et ligne vide du jour
     * si le service est connecté (Q34). Vrai si une ligne vient d'être créée (sauvegarde forcée). Sous [lock].
     */
    private fun afterAdvance(m: Moment): Boolean {
        lastWatch = ServiceWatch(driver.anchor?.bootCount, m.elapsedMs, serviceConnected)
        return serviceConnected && !m.provisional && StatsRepository.touch(m.day)
    }

    /** Heure de confiance du dernier avancement (instant des bonus d'XP) ; [Long.MIN_VALUE] avant le premier. */
    private fun trustedNowMs(): Long = driver.last?.nowMs ?: Long.MIN_VALUE

    /** Jour de confiance, pour les ÉCRITURES (stats, limites, XP). Erreur s'il n'y a pas encore eu d'avancement : jamais de repli. */
    internal fun trustedDay(): Long = driver.last?.day ?: error("jour de confiance demandé avant le premier avancement de l'horloge")

    /** Attend la fin du chargement (défis, jokers, XP : jamais ignorés, Q28 ne vise que les événements d'accessibilité). */
    private suspend fun awaitLoaded() {
        loadedFlow.first { it }
    }

    /** Recharge le cumul sauvegardé (idempotent). À appeler au démarrage du service et de l'écran d'accueil. */
    suspend fun ensureLoaded(context: Context) {
        val ctx = context.applicationContext
        if (synchronized(lock) { appContext = ctx; loaded }) return
        if (ClockState.source == null) ClockState.source = AndroidClockSource(ctx)
        installLabelResolver(ctx)
        val snapshot = UsageStore.load(ctx)
        BlockSettings.ensureLoaded(ctx)
        // Décision du 15/11 (option C, point 1) : l'ancre est lue et l'horloge avancée AVANT le chargement des stats.
        val (m0, restored) = synchronized(lock) {
            started ?: source().read().let { r ->
                driver.start(snapshot, r, BlockSettings.config.value.emergencyMs).also { ClockState.publish(driver.last!!, it.first, r) }
            }.also {
                started = it
            }
        }
        // Phase 3b : le moment du premier avancement (sa CORRECTION, sa plage enjambée) est appliqué aux stats après leur lecture.
        StatsRepository.ensureLoaded(ctx, m0)
        DayLimitsRepository.ensureLoaded(ctx)
        SettingsRepository.readDisk(ctx)
        val firstSave = synchronized(lock) {
            if (loaded) return
            // Premier lancement des réglages : reprise des valeurs déjà utilisées (minuteur et défi).
            val block = BlockSettings.config.value
            val legacy = AppSettings(
                apps = restored?.thresholds?.mapValues { (it.value / 60_000L).toInt() } ?: AppSettings().apps,
                pushUps = block.requiredPushUps,
                emergencyPerDay = restored?.emergencyPerDay ?: UsageTimer.DEFAULT_EMERGENCY_PER_DAY,
                emergencyMin = (block.emergencyMs / 60_000L).toInt(),
                defaultMode = block.lastMode,
            )
            SettingsRepository.install(ctx, legacy, MonitorableApps.forbidden(ctx))
            if (restored != null) timer.restore(restored, m0)
            // Q41 : repère du processus précédent, borné par sa mort (`ApplicationExitInfo`) : ensuite, coupé jusqu'à la reconnexion.
            lastWatch = Unmonitored.afterDeath(ServiceWatch.decode(restored?.watch), source().lastDeathElapsedMs())
            val m = advanceClock()
            measureUnmonitored(m, m.dayChange ?: m0.dayChange)
            // Les réglages actifs font foi sur ce que le minuteur avait sauvegardé.
            val active = SettingsRepository.state.value.active
            timer.applySettings(active.timerSettings(), m)
            BlockSettings.applyActive(null, active)
            loaded = true
            publish()
            freezePastDays(m)
            val s = _state.value
            noteDayLimits(m, s)
            screenTime.sync(s.foregroundPackage, s.screenOn, s.keyguardLocked, m)
            afterAdvance(m)
            // Ancre (et grâce migrée) écrites tout de suite : une migration n'est faite qu'une fois.
            save(ctx, m)
        }
        // Stats sur le disque AVANT le chargement de l'XP : une fin de jour provisoire (correction_done) n'est jamais écrite dans Room
        // avant les stats (§16.2, ordre stats → XP → ancre).
        firstSave.join()
        // XP : journal chargé (premier lancement : départ propre ; fin du jour provisoire ; défis des stats absents du journal
        // rattrapés, plancher d'XP), puis rattrapage des jours clos pendant que l'appli ne tournait pas.
        val today = trustedDay()
        val stats = StatsRepository.data.value
        val provisional = driver.last?.provisional == true
        XpRepository.ensureLoaded(ctx, today, stats = stats, provisional = provisional) {
            StatsRepository.meta().let { meta -> meta.confirmedFrom?.let { ProvisionalEnd(it, meta.correctionDone) } }
        }
        // Lignes d'un jour encore « à venir » pour l'ancre relue (processus tué entre les stats et l'ancre juste après minuit, §15.9) :
        // leurs défis sont rattrapés quand le jour de confiance atteint ce jour (retardés, jamais perdus).
        synchronized(lock) { deferred = StatsData(stats.days.filterKeys { it > today }) }
        // Seulement maintenant : les défis et jokers en attente reprennent avec le journal d'XP chargé (sinon leur XP serait perdue).
        loadedFlow.value = true
        evaluateXp()
    }

    /**
     * Clôture les jours passés avec les limites en vigueur. Appelé AVANT le traitement d'un événement qui peut franchir minuit
     * (les assouplissements en attente deviennent actifs à minuit : ils ne doivent pas rétro-agir sur la veille). Une fois par jour.
     */
    private fun freezePastDays(m: Moment) {
        // Pendant le jour provisoire : aucune clôture (ni jour validé, ni XP de jour) ; elle se fait à la première confirmation.
        if (m.provisional) return
        val today = m.day
        if (today == lastFrozenDay) return
        lastFrozenDay = today
        val active = SettingsRepository.state.value.active
        // Limites des jours clos = les plus basses entre celles du début de journée et celles en vigueur à la clôture (voir DayLimits) ;
        // un jour écrit pendant le jour provisoire est clos avec SES limites de début de journée (notées dans les stats).
        val current = _state.value.usage.mapValues { it.value.thresholdMs }
        val pastDays = DayLimitsRepository.effectiveForPastDays(current)
        StatsRepository.freezeBefore(
            today, active.screenLimitMin * 60_000L,
            { d -> StatsRepository.provisionalLimitsFor(d)?.let { DayLimits.effective(it, current) } ?: pastDays },
            active.dailyGoal, ::eligibleOf,
        )
        catchUpDeferred(today)
        // Les jours qui viennent d'être clos rapportent leur XP (aussi si l'appli n'a pas tourné pendant plusieurs jours).
        evaluateXp()
    }

    /** Défis des lignes « à venir » au chargement ([deferred]) : rattrapés quand le jour de confiance les atteint. Sous [lock]. */
    private fun catchUpDeferred(today: Long) {
        val d = deferred
        if (d.days.isEmpty() || d.days.keys.min() > today) return
        val ctx = appContext ?: return
        val reached = StatsData(d.days.filterKeys { it <= today })
        deferred = StatsData(d.days.filterKeys { it > today })
        XpRepository.catchUpChallenges(ctx, reached, today)
    }

    /**
     * Limites de début de journée : pendant le jour provisoire, notées dans les stats (même `edit` que les lignes) ; ensuite
     * `day_limits` reprend la main, avec les limites notées pour ce jour s'il était provisoire.
     */
    private fun noteDayLimits(m: Moment, s: UsageState) {
        val current = s.usage.mapValues { it.value.thresholdMs }
        if (m.provisional) StatsRepository.noteProvisionalLimits(m.day, current)
        else DayLimitsRepository.ensureDay(m.day, StatsRepository.provisionalLimitsFor(m.day) ?: current)
    }

    /**
     * P16 : applis éligibles du jour [day] = éligibles parmi les applis de ses limites de DÉBUT de journée (`day_limits`, ou limites
     * notées pendant le jour provisoire, décalées par une correction) : une appli ajoutée en cours de journée ne rend pas le jour
     * éligible. Limites de début inconnues (historique) : applis surveillées maintenant (règle d'avant).
     */
    private fun eligibleOf(day: Long): Set<String> {
        val start = DayLimitsRepository.startFor(day).ifEmpty { StatsRepository.provisionalLimitsFor(day).orEmpty() }
        return AppEligibility.eligibleAmong(start.keys.ifEmpty { _state.value.usage.keys })
    }

    /** Ce dont l'XP a besoin : statistiques, limites actuelles, blocage en cours et objectif de pompes du jour. */
    private fun xpInputs(): XpInputs {
        val s = _state.value
        val today = trustedDay()
        return XpInputs(
            StatsRepository.data.value, today, effectiveThresholds(s, today), s.anyBlocked,
            SettingsRepository.state.value.active.dailyGoal, eligibleNow = eligibleOf(today).isNotEmpty(),
            nowMs = trustedNowMs(),
        )
    }

    /**
     * Limites avec lesquelles on juge le jour courant (série, objectif 7 jours, XP, Accueil, Progrès) : la plus basse de chaque appli entre
     * le début de journée et maintenant. Fonction unique : ne jamais relire `thresholdMs` pour juger un jour. [today] = jour de
     * confiance ([com.pushblock.app.time.ClockState.today] pour les écrans). Pendant le jour provisoire, le début de journée est
     * celui noté dans les stats.
     */
    fun effectiveThresholds(usage: UsageState, today: Long): Map<String, Long> {
        val start = DayLimitsRepository.startFor(today).ifEmpty { StatsRepository.provisionalLimitsFor(today).orEmpty() }
        return DayLimits.effective(start, usage.usage.mapValues { it.value.thresholdMs })
    }

    /**
     * Recalcule l'XP à créditer : jours et semaines clos, objectif du jour, badges (ouverture de l'appli, minuit, données qui changent).
     * Avant la fin du chargement : attend le chargement (jamais ignoré).
     */
    fun evaluateXp() {
        val ctx = appContext ?: return
        if (!loaded) {
            ioScope.launch {
                awaitLoaded()
                evaluateXp()
            }
            return
        }
        XpRepository.evaluate(ctx, xpInputs())
    }

    /** Debug : mêmes entrées que le jeu, pour les outils développeur. */
    fun xpInputsForDebug(): XpInputs = xpInputs()

    /** Noms des applis tels qu'installés sur le téléphone (mis en cache) pour tous les écrans et la notification. */
    private fun installLabelResolver(ctx: Context) {
        val cache = ConcurrentHashMap<String, String>()
        val pm = ctx.packageManager
        AppLabels.resolver = { pkg ->
            cache[pkg] ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()?.also { cache[pkg] = it }
        }
        // Catégorie Android de l'appli (éligibilité aux récompenses liées aux limites) ; inconnue ou introuvable = -1.
        AppEligibility.categoryOf = { pkg ->
            runCatching { pm.getApplicationInfo(pkg, 0).category }.getOrDefault(AppEligibility.CATEGORY_UNDEFINED)
        }
    }

    fun setServiceConnected(connected: Boolean) = mutate(save = !connected) {
        serviceConnected = connected
        if (!connected) timer.onServiceStopped(it)
    }

    fun onForegroundChanged(packageName: String?, className: String? = null) = mutate {
        record(packageName, className, timer.onForegroundChanged(packageName, it))
    }

    fun onScreenChanged(on: Boolean) = mutate { timer.onScreenChanged(on, it) }

    fun onKeyguardChanged(locked: Boolean) = mutate { timer.onKeyguardChanged(locked, it) }

    /** Relit l'état réel de l'écran et du keyguard (jamais figé : appelé à chaque événement, SCREEN_ON, USER_PRESENT et tick). */
    fun onSystemState(interactive: Boolean, locked: Boolean) = mutate { timer.onSystemState(interactive, locked, it) }

    /**
     * Tick du service : état réel de l'écran et du keyguard ([interactive], [locked]) puis seconde comptée, sous UN SEUL avancement de l'horloge
     * (Q31 : un `read()` par tick ; avant, `onSystemState` puis `tick` en faisaient deux).
     */
    fun serviceTick(interactive: Boolean, locked: Boolean) = mutate {
        timer.onSystemState(interactive, locked, it)
        timer.onTick(it)?.let { v -> record(timer.state().foregroundPackage, null, v) }
    }

    /** Tick d'une seconde envoyé par le service tant que [UsageState.counting] est vrai. */
    fun tick() = mutate {
        timer.onTick(it)?.let { v -> record(timer.state().foregroundPackage, null, v) }
    }

    private fun record(pkg: String?, className: String?, verdict: EventVerdict) {
        Log.d(TAG, "${if (verdict.accepted) "ACCEPTÉ" else "IGNORÉ"} pkg=$pkg class=$className : ${verdict.reason}")
        eventLog.add(EventLogEntry(System.currentTimeMillis(), pkg, className, verdict.accepted, verdict.reason)) // heure : diagnostic
        _events.value = eventLog.snapshot()
    }

    /** Debug : remet TOUS les cumuls à zéro. */
    fun resetAll() = mutateLoaded(save = true) { timer.resetAll(it) }

    /**
     * Défi réussi pour [pkg] : son cumul à 0, son blocage levé, et sa grâce de [graceMs] de temps réel (une seule mutation).
     * Attend la fin du chargement : un défi terminé pendant le chargement est compté après, une seule fois.
     * P14 (§16.4) : [startDay] = jour de confiance au lancement du défi. Si le jour a changé pendant le défi (minuit passé), ce n'est
     * pas un défi de blocage : pompes et XP comptées comme un défi libre sans gain de temps (Q37), le jour qui commence n'est pas raté
     * et la difficulté ne monte pas ; le cumul de [pkg] et sa grâce suivent la règle habituelle s'il est encore bloqué.
     */
    suspend fun completeChallenge(pkg: String, graceMs: Long, pushUps: Int = 0, startDay: Long? = null) {
        awaitLoaded()
        var atMs = 0L
        var free = false
        mutateLoaded(save = true) {
            free = startDay != null && startDay < it.day
            if (free) {
                atMs = StatsRepository.addFreeChallenge(it, pushUps, 0)
                // Encore bloquée après minuit : débloquée, sans compter un défi du jour (difficulté inchangée).
                timer.refresh(it)
                if (pkg in timer.state().blocked) {
                    timer.resetAfterChallenge(pkg, it)
                    timer.setGraceUntilElapsed(pkg, it.elapsedMs + graceMs, it)
                }
            } else {
                atMs = StatsRepository.addChallenge(it, pushUps)
                timer.completeChallenge(pkg, it)
                timer.setGraceUntilElapsed(pkg, it.elapsedMs + graceMs, it)
            }
        }
        recordXp(pushUps, free = free, atMs = atMs)
    }

    /**
     * Défi libre réussi : les pompes comptent (stats, XP, badges) et le gain de temps, plafonné à 30 min par jour, s'ajoute au crédit
     * en attente (option A, §17.2). Une seule appli peut le recevoir (surveillée, non bloquée) : attribué dans la MÊME mutation.
     * Ligne du défi, crédit en attente et supplément : un seul objet de stats, donc une seule écriture (§17.3). Renvoie le gain réel
     * en ms (0 si le plafond est atteint ou s'il n'y a aucune appli surveillée). Attend la fin du chargement.
     */
    suspend fun completeFreeChallenge(pushUps: Int, rewardMin: Int): Long = completeFreeChallengeDetailed(pushUps, rewardMin).gainedMs

    /** Comme [completeFreeChallenge], avec l'attribution directe éventuelle (écran de fin) et le crédit resté en attente. */
    suspend fun completeFreeChallengeDetailed(pushUps: Int, rewardMin: Int): FreeOutcome {
        awaitLoaded()
        var out = FreeOutcome(0L, null, 0L, 0L)
        var atMs = 0L
        mutateLoaded(save = true) {
            val requested = if (timer.state().packages.isEmpty()) 0L else rewardMin * 60_000L
            val gained = timer.earnFreeCredit(requested, it)
            atMs = StatsRepository.addFreeChallenge(it, pushUps, 0) // freeMinutes : à l'attribution (gain réel)
            StatsRepository.addFreePending(it, gained)
            val pkg = timer.state().freeTargets.singleOrNull()
            val given = if (pkg != null && timer.state().freePendingMs > 0L) {
                timer.applyFreeCredit(pkg, timer.state().freePendingMs, it).also { g -> StatsRepository.attributeFree(it, pkg, g) }
            } else 0L
            out = FreeOutcome(gained, pkg.takeIf { given > 0L }, given, timer.state().freePendingMs)
        }
        recordXp(pushUps, free = true, atMs = atMs)
        return out
    }

    /**
     * Attribue au plus [ms] du crédit en attente à [pkg] : sa limite du jour monte d'autant, le cumul brut n'est jamais touché.
     * Renvoie le temps attribué ; 0 sans crédit en attente (second appui) ou pour une appli bloquée (Q43 (a)).
     */
    suspend fun applyFreeCredit(pkg: String, ms: Long = Long.MAX_VALUE): Long {
        awaitLoaded()
        var given = 0L
        mutateLoaded(save = true) {
            given = timer.applyFreeCredit(pkg, ms, it)
            StatsRepository.attributeFree(it, pkg, given)
        }
        return given
    }

    /** Debug : remet à zéro le temps gagné aujourd'hui par les défis libres. */
    fun resetFreeCredit() = mutateLoaded(save = true) { timer.resetFreeCredit(it) }

    /** Pompes d'un défi réussi à l'instant [atMs] (le même que dans les statistiques : même clé d'XP en direct et en reconstruction). */
    private fun recordXp(pushUps: Int, free: Boolean, atMs: Long) {
        val ctx = appContext ?: return
        XpRepository.recordChallenge(ctx, free, pushUps, atMs, xpInputs())
    }

    /** Appelé chaque minute par la notification : enregistre l'intervalle de temps d'écran en cours (jamais plus d'une minute perdue si le processus est tué). */
    fun heartbeat() = mutate(save = true) { timer.refresh(it) }

    /**
     * Déblocage d'urgence pour [pkg] seulement (grâce de [graceMs] de temps réel, cumul conservé). Faux s'il n'en reste plus ou si
     * [pkg] n'est pas bloquée. Attend la fin du chargement.
     */
    suspend fun useEmergency(pkg: String, graceMs: Long): Boolean {
        awaitLoaded()
        var ok = false
        mutateLoaded(save = true) {
            ok = timer.useEmergency(pkg, it, graceMs)
            if (ok) StatsRepository.addEmergency(it.day)
        }
        return ok
    }

    fun reloadEmergencies() = mutateLoaded(save = true) { timer.reloadEmergencies(it) }

    fun setEmergencyPerDay(n: Int) = mutateLoaded(save = true) { timer.setEmergencyPerDay(n, it) }

    /** Journalise un événement d'horloge (ACTION_TIME_CHANGED…) et avance l'horloge de confiance (P21). */
    fun onClockEvent(description: String) = mutate { log(description) }

    /** Debug : cumul de [pkg] = son seuil. */
    fun forceBlock(pkg: String) = mutateLoaded(save = true) { timer.forceBlock(pkg, it) }

    /** Réglages actifs (écran Réglages) : seuil de chaque appli, urgences par jour. */
    fun applySettings(s: TimerSettings) = mutate(save = true) { timer.applySettings(s, it) }

    /** Avance le minuteur (changement de jour compris) : appelé quand l'appli revient au premier plan. */
    fun refresh() = mutate { timer.refresh(it) }

    /** Debug : même seuil pour toutes les applis surveillées. */
    fun setAllThresholds(ms: Long) = mutateLoaded(save = true) { m ->
        timer.state().packages.forEach { timer.setThreshold(it, ms, m) }
    }

    fun simulateMidnight() = mutateLoaded(save = true) { timer.simulateMidnight(it) }

    private fun publish() {
        _state.value = timer.state(serviceConnected)
    }

    /**
     * P18 : les statistiques sont écrites AVANT le minuteur (et son ancre, même `edit`). Tué entre les deux après un défi de blocage :
     * le défi est dans les stats (pompes et jour raté gardés, XP rattrapée au chargement par [XpRepository.ensureLoaded]) mais pas
     * dans le minuteur (appli encore bloquée : défi à refaire). L'inverse (appli débloquée, défi absent des stats) n'est plus possible.
     */
    internal suspend fun persistInOrder(stats: suspend () -> Unit, timer: suspend () -> Unit, xp: suspend () -> Unit = {}) {
        stats()
        xp() // phase 4a : fin du jour provisoire de l'XP, après les stats (correction_done) et avant l'ancre (§16.2)
        timer()
    }

    /**
     * Sauvegarde stats puis (minuteur + ancre). Appelé sous [lock]. Les sauvegardes sont faites une par une, dans l'ordre de lancement
     * ([saveLock], équitable) : la file à un thread ne suffit pas, une sauvegarde suspendue dans son `edit` laissait passer la suivante,
     * et l'instantané le plus ancien pouvait être écrit en dernier (trouvé en phase 3b).
     */
    private fun save(ctx: Context, m: Moment): Job {
        lastSaveElapsedMs = m.elapsedMs
        screenTimeUnsaved = false
        xpEndToSave = false
        val snapshot = timer.snapshot().copy(anchor = driver.anchor?.encode(), watch = lastWatch?.encode())
        return launchSave({ StatsRepository.flush(ctx) }, { UsageStore.save(ctx, snapshot) })
    }

    /**
     * Lance une sauvegarde dans la file, une à la fois sous [saveLock] : stats, puis fin du jour provisoire de l'XP
     * ([XpRepository.writeCorrection], une tentative, sans effet s'il n'y a rien en attente), puis minuteur + ancre (§16.2).
     * Testée par `SaveLockTest` et `VerrousCorrectionTest`.
     */
    internal fun launchSave(
        stats: suspend () -> Unit, timer: suspend () -> Unit, xp: suspend () -> Unit = { XpRepository.writeCorrection() },
    ): Job = ioScope.launch { saveLock.withLock { persistInOrder(stats, timer, xp) } }

    /** Opération des outils développeur : sans effet avant la fin du chargement. */
    private fun mutateLoaded(save: Boolean = false, op: (Moment) -> Unit) = mutate(save) { m -> if (m != null) op(m) }

    /**
     * Avance l'horloge, applique [op], publie l'état et sauvegarde : sur demande, à chaque arrêt du comptage, toutes les 10 s
     * pendant le comptage, et toujours à un changement de jour, à une correction et quand une appli devient bloquée (§15.2).
     * Avant la fin du chargement, [op] reçoit null : pas d'ancre, donc aucun avancement ni temps compté, seul l'état est noté (Q28).
     */
    private fun mutate(save: Boolean = false, op: (Moment?) -> Unit) {
        synchronized(lock) {
            val m = if (loaded) advanceClock() else null
            val wasCounting = _state.value.counting
            val wasTiming = screenTime.counting
            val wasBlocked = _state.value.blocked
            if (m != null) {
                measureUnmonitored(m, m.dayChange) // coupure comptée AVANT la clôture (Q41)
                freezePastDays(m)
            }
            op(m)
            publish()
            if (m == null) return
            val s = _state.value
            // Limites de début de journée : mémorisées au premier passage du jour, après le minuit (assouplissements alors actifs).
            noteDayLimits(m, s)
            screenTime.sync(s.foregroundPackage, s.screenOn, s.keyguardLocked, m)
            val touched = afterAdvance(m)
            val stopped = wasCounting && !s.counting
            // Temps d'écran : sauvegardé à l'arrêt du comptage, ou au plus toutes les 10 s à l'occasion d'un événement (pas de tick dédié).
            val screenStopped = wasTiming && !screenTime.counting
            if (shouldSave(save || xpEndToSave || touched, m, wasBlocked, s.blocked, stopped || screenStopped, s.counting || screenTimeUnsaved, lastSaveElapsedMs)) {
                val ctx = appContext ?: return
                save(ctx, m)
            }
        }
    }

    /**
     * Règle de sauvegarde de [mutate], pure (testée) : sur demande ([asked]) ; toujours à un changement de jour, à une correction et
     * quand une appli devient bloquée ; à l'arrêt d'un comptage ([stopped]) ; au plus toutes les 10 s de temps réel pendant un
     * comptage ([pending]). Cadence en elapsedRealtime : un saut d'heure ne la déclenche ni ne la bloque.
     */
    internal fun shouldSave(
        asked: Boolean, m: Moment, wasBlocked: Set<String>, blocked: Set<String>, stopped: Boolean, pending: Boolean, lastSaveElapsedMs: Long,
    ): Boolean = asked || m.dayChange != null || m.correctionMs != null || !wasBlocked.containsAll(blocked) || stopped ||
        (pending && m.elapsedMs - lastSaveElapsedMs >= SAVE_EVERY_MS)
}
