package com.pushblock.app.usage

import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.Moment
import com.pushblock.app.time.splitAtDayStart
import com.pushblock.app.util.Constants

/**
 * Cumul du jour et seuil d'une appli surveillée. [thresholdMs] = limite réglée (celle que jugent `DayLimits` / `effectiveThresholds`) ;
 * [bonusMs] = supplément du jour gagné au défi libre (option A, §17.2) ; [dayLimitMs] = limite du jour, celle que l'usage compare.
 */
data class AppUsage(val usedMs: Long, val thresholdMs: Long, val bonusMs: Long = 0L) {
    val dayLimitMs: Long get() = thresholdMs + bonusMs
    val remainingMs: Long get() = (dayLimitMs - usedMs).coerceAtLeast(0L)
}

/** Supplément attribué ([bonus], par appli) et crédit en attente ([pendingMs]) d'un jour, relus des stats (§17.3). */
data class FreeState(val bonus: Map<String, Long> = emptyMap(), val pendingMs: Long = 0L)

/** Photo de l'état du minuteur (immuable, exposée par UsageTracker). */
data class UsageState(
    val foregroundPackage: String? = null,
    /** Dernière appli surveillée vue au premier plan : c'est elle que l'écran de blocage concerne (le premier plan devient PushBlock). */
    val lastMonitoredPackage: String? = null,
    /** Cumul et seuil de chaque appli surveillée (ordre stable). */
    val usage: Map<String, AppUsage> = UsageTimer.defaultThresholds().mapValues { AppUsage(0L, it.value) },
    /** Applis dont le cumul a atteint le seuil (le blocage les concerne, chacune pour elle-même). */
    val blocked: Set<String> = emptySet(),
    /** Fin de grâce / d'urgence de chaque appli, en **elapsedRealtime** (0 ou absent = aucune). Q25 : jamais en heure murale. */
    val graceUntilElapsed: Map<String, Long> = emptyMap(),
    val screenOn: Boolean = true,
    /** true quand le keyguard (écran de verrouillage) est affiché : le comptage est suspendu. */
    val keyguardLocked: Boolean = false,
    /** true quand une appli surveillée est au premier plan et l'écran allumé (le service tique alors chaque seconde). */
    val counting: Boolean = false,
    val serviceConnected: Boolean = false,
    /** Déblocages d'urgence restants aujourd'hui (quota commun à toutes les applis). */
    val emergencyLeft: Int = UsageTimer.DEFAULT_EMERGENCY_PER_DAY,
    val emergencyPerDay: Int = UsageTimer.DEFAULT_EMERGENCY_PER_DAY,
    /** Défis réussis aujourd'hui, toutes applis confondues (difficulté progressive) ; les urgences n'en font pas partie. */
    val challengesToday: Int = 0,
    /** Lundi (epoch day) de la semaine des objectifs ; MIN_VALUE = inconnu (l'Accueil prend alors le lundi d'aujourd'hui). */
    val weekStart: Long = Long.MIN_VALUE,
    /** Temps déjà gagné aujourd'hui par les défis libres (ms, plafonné à FreeChallenge.DAILY_CAP_MS) ; remis à 0 au vrai minuit. */
    val freeCreditMs: Long = 0L,
    /** Crédit du défi libre gagné aujourd'hui et pas encore attribué à une appli (ms, §17.2). */
    val freePendingMs: Long = 0L,
) {
    val packages: Set<String> get() = usage.keys

    /**
     * Applis qui peuvent recevoir le crédit en attente (§17.2) : surveillées et non bloquées (état durable : une appli sous joker reste
     * bloquée, Q43 (a)). Ce n'est pas l'éligibilité d'XP (`AppEligibility`).
     */
    val freeTargets: List<String> get() = usage.keys.filter { it !in blocked }

    /** Q44 : « Où mettre ton temps ? » est à afficher (crédit en attente et au moins une appli qui peut le recevoir). */
    val freePickerDue: Boolean get() = freePendingMs > 0L && freeTargets.isNotEmpty()

    fun usedMs(pkg: String) = usage[pkg]?.usedMs ?: 0L
    fun thresholdMs(pkg: String) = usage[pkg]?.thresholdMs ?: UsageTimer.DEFAULT_THRESHOLD_MS
    fun remainingMs(pkg: String) = usage[pkg]?.remainingMs ?: 0L
    fun isBlocked(pkg: String) = pkg in blocked

    /** Fin de grâce de [pkg] en elapsedRealtime (0 = aucune). */
    fun graceEndElapsed(pkg: String) = graceUntilElapsed[pkg] ?: 0L

    /** Au moins une appli est bloquée (même en urgence). */
    val anyBlocked: Boolean get() = blocked.isNotEmpty()

    /**
     * L'appli concernée par l'écran de blocage à l'instant [elapsedNow] (elapsedRealtime) : bloquée et hors urgence/grâce. Préfère la
     * dernière appli surveillée vue au premier plan ; null si aucune n'est à bloquer.
     */
    fun blockTarget(elapsedNow: Long): String? {
        val active = blocked.filter { graceEndElapsed(it) <= elapsedNow }
        return lastMonitoredPackage?.takeIf { it in active } ?: active.firstOrNull()
    }
}

/** Décision du minuteur pour un événement de fenêtre (pour le journal de diagnostic). */
data class EventVerdict(val accepted: Boolean, val reason: String)

/** Ligne du journal de diagnostic des événements d'accessibilité. */
data class EventLogEntry(
    val timeMs: Long,
    val packageName: String?,
    val className: String?,
    val accepted: Boolean,
    val reason: String,
)

/** Ce qui est sauvegardé sur disque. */
data class UsageSnapshot(
    val used: Map<String, Long>,
    val dayEpoch: Long,
    val thresholds: Map<String, Long>,
    /** Ancienne fin de grâce en HEURE MURALE : lue seulement pour la migration (sauvegarde sans [anchor]), plus jamais écrite. */
    val graceUntil: Map<String, Long> = emptyMap(),
    /** Ancien couple (heure murale, elapsedRealtime) : lu seulement pour la migration (graine de l'ancre, Q27), plus jamais écrit. */
    val lastWallMs: Long = Long.MIN_VALUE,
    val lastElapsedMs: Long = Long.MIN_VALUE,
    /** -1 = inconnu (ancienne sauvegarde) : rechargé à la valeur par jour. */
    val emergencyLeft: Int = -1,
    val emergencyPerDay: Int = UsageTimer.DEFAULT_EMERGENCY_PER_DAY,
    val challengesToday: Int = 0,
    /** Lundi (epoch day) de la semaine des objectifs ; MIN_VALUE = inconnu (calculé au premier avancement). */
    val weekStart: Long = Long.MIN_VALUE,
    /** Temps gagné aujourd'hui par les défis libres (ms). */
    val freeCreditMs: Long = 0L,
    /** Fin de grâce de chaque appli en elapsedRealtime (valable avec [anchor] : même `edit`). */
    val graceUntilElapsed: Map<String, Long> = emptyMap(),
    /** Ancre de l'horloge de confiance ([com.pushblock.app.time.TrustedAnchor.encode]) ; null = ancienne sauvegarde, à migrer. */
    val anchor: String? = null,
    /** Repère de surveillance ([ServiceWatch.encode], Q41), écrit avec l'ancre ; null = inconnu (aucune coupure comptée). */
    val watch: String? = null,
) {
    companion object {
        /**
         * Migration de l'ancien format (un cumul, un seuil et une fin de grâce uniques) : le seuil et la grâce sont
         * attribués à chaque appli déjà surveillée ; le cumul existant va à Instagram s'il est surveillé, sinon tout est à zéro.
         */
        fun fromLegacy(
            usedMs: Long, dayEpoch: Long, thresholdMs: Long, packages: Set<String>, graceUntilMs: Long,
            lastWallMs: Long = Long.MIN_VALUE, lastElapsedMs: Long = Long.MIN_VALUE,
            emergencyLeft: Int = -1, emergencyPerDay: Int = UsageTimer.DEFAULT_EMERGENCY_PER_DAY, challengesToday: Int = 0,
        ) = UsageSnapshot(
            used = packages.associateWith { if (it == Constants.DEFAULT_MONITORED_PACKAGE) usedMs else 0L },
            dayEpoch = dayEpoch,
            thresholds = packages.associateWith { thresholdMs },
            graceUntil = packages.associateWith { graceUntilMs },
            lastWallMs = lastWallMs, lastElapsedMs = lastElapsedMs,
            emergencyLeft = emergencyLeft, emergencyPerDay = emergencyPerDay, challengesToday = challengesToday,
        )
    }
}

/** Journal borné des derniers événements (le plus récent en premier). */
class EventLog(private val capacity: Int = 30) {
    private val entries = ArrayDeque<EventLogEntry>()

    fun add(entry: EventLogEntry) {
        entries.addFirst(entry)
        while (entries.size > capacity) entries.removeLast()
    }

    fun snapshot(): List<EventLogEntry> = entries.toList()
}

/**
 * Logique pure du minuteur d'usage (sans Android). Chaque appel reçoit un [Moment] de l'horloge de confiance (PLAN_horloge_serie.md
 * §15.3) : le jour vient de lui seul, les durées sont mesurées en elapsedRealtime (P13), l'heure de confiance ne sert qu'à couper un
 * intervalle au changement de jour (§15.4). Non thread-safe : UsageTracker sérialise les accès.
 * Chaque appli surveillée a son seuil et son cumul ; le cumul ne compte que pour l'appli au premier plan.
 *
 * Un [Moment] null (événement reçu avant la fin du chargement, Q28) : seul l'état (premier plan, écran) est noté, rien n'est compté.
 *
 * @param isIgnoredPackage vrai pour les packages qui ne changent pas l'appli au premier plan (clavier actif…) ;
 *   com.android.systemui est toujours ignoré.
 * @param isForegroundCandidate vrai pour les packages qui peuvent devenir l'appli au premier plan (appli lançable ou
 *   lanceur) ; tous les autres (overlays, services système, gms, as…) sont ignorés.
 * @param activeWindowPackage package de la fenêtre d'application réellement active (getWindows), null si inconnu.
 * @param onBlockRequired appelé UNE fois (avec le package) au passage du cumul d'une appli au-dessus de son seuil.
 * @param onUsage (jour de confiance en epoch day, package, durée comptée en ms) : alimente les statistiques.
 * @param onRealMidnight appelé à chaque remise à zéro (minuit, redémarrage confirmé, réancrage ; jamais sur une correction) ;
 *   renvoie les réglages en attente à appliquer maintenant (avant le rechargement des urgences), ou null.
 */
class UsageTimer(
    private val isIgnoredPackage: (String) -> Boolean = { false },
    private val isForegroundCandidate: (String) -> Boolean = { true },
    private val activeWindowPackage: () -> String? = { null },
    private val onBlockRequired: (String) -> Unit = {},
    private val onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
    private val onRealMidnight: () -> TimerSettings? = { null },
    private val freeStateOf: (Long) -> FreeState? = { null },
) {
    private var foreground: String? = null
    private var lastMonitored: String? = null
    private var screenOn = true
    private var keyguardLocked = false
    private var thresholds: Map<String, Long> = defaultThresholds()
    private val used = LinkedHashMap<String, Long>().also { m -> thresholds.keys.forEach { m[it] = 0L } }
    private val blocked = LinkedHashSet<String>()
    private val graceUntilElapsed = HashMap<String, Long>()
    private var dayEpoch: Long = Long.MIN_VALUE
    private var emergencyPerDay = DEFAULT_EMERGENCY_PER_DAY
    private var emergencyLeft = DEFAULT_EMERGENCY_PER_DAY
    private var challengesToday = 0
    private var weekStart = Long.MIN_VALUE
    private var freeCreditMs = 0L
    /**
     * Supplément du jour par appli (option A, §17.2) : copie en mémoire de `freeBonus` de la ligne de stats du jour, relue au chargement
     * et à chaque nouveau jour ([loadFree]). Jamais filtré par les applis surveillées : une appli retirée puis remise le retrouve.
     */
    private val bonus = HashMap<String, Long>()
    /** Crédit gagné aujourd'hui, pas encore attribué (copie de `free_pending`). */
    private var pendingMs = 0L

    private fun limitOf(pkg: String) = (thresholds[pkg] ?: 0L) + (bonus[pkg] ?: 0L)

    /** Supplément et crédit en attente relus des stats ; plafond jamais sous ce qui est accordé (`max`, §17.3). */
    private fun loadFree(s: FreeState?) {
        bonus.clear()
        s?.bonus?.forEach { (pkg, ms) -> if (ms > 0L) bonus[pkg] = ms }
        pendingMs = (s?.pendingMs ?: 0L).coerceAtLeast(0L)
        freeCreditMs = maxOf(freeCreditMs, bonus.values.sum() + pendingMs).coerceAtMost(FreeChallenge.DAILY_CAP_MS)
    }

    /** elapsedRealtime depuis lequel le temps n'est pas encore compté, et pour quelle appli ; null si on ne comptait pas. */
    private var countedSinceElapsed: Long? = null
    private var countedPkg: String? = null

    private fun isCounting() = screenOn && !keyguardLocked && foreground in thresholds

    private fun restartCounting(m: Moment?) {
        if (isCounting() && m != null) {
            countedSinceElapsed = m.elapsedMs
            countedPkg = foreground
        } else {
            countedSinceElapsed = null
            countedPkg = null
        }
    }

    private fun graceOf(pkg: String) = graceUntilElapsed[pkg] ?: 0L

    /** Pose les seuils : les nouvelles applis démarrent à 0, les applis retirées disparaissent (cumul, blocage). */
    private fun applyThresholds(newThresholds: Map<String, Long>) {
        thresholds = newThresholds
        for (pkg in newThresholds.keys) used.putIfAbsent(pkg, 0L)
        used.keys.retainAll(newThresholds.keys)
        blocked.retainAll(newThresholds.keys)
        if (lastMonitored !in newThresholds) lastMonitored = null
    }

    /** Chaque appli dont le cumul a atteint sa limite du jour (limite + supplément) est bloquée, avec un événement unique. */
    private fun checkBlocks() {
        for (pkg in thresholds.keys) {
            if (pkg !in blocked && (used[pkg] ?: 0L) >= limitOf(pkg)) {
                blocked.add(pkg)
                onBlockRequired(pkg)
            }
        }
    }

    /** Remise à zéro d'un nouveau jour (minuit, redémarrage confirmé, réancrage) : ce que faisait le vrai minuit. */
    private fun resetForNewDay(day: Long) {
        dayEpoch = day
        for (k in used.keys) used[k] = 0L
        blocked.clear()
        onRealMidnight()?.let { applyThresholds(it.thresholds); emergencyPerDay = it.emergencyPerDay }
        emergencyLeft = emergencyPerDay
        challengesToday = 0
        freeCreditMs = 0L // le plafond du défi libre repart à un nouveau jour seulement (jamais sur une correction)
        // Supplément vidé, crédit en attente de la veille expiré (Q45) ; la ligne du nouveau jour, si elle existe déjà, est relue (§17.3).
        loadFree(freeStateOf(day))
        weekStart = WeeklyGoals.nextWeekStart(weekStart, day) // n'avance jamais en arrière
    }

    /** Intègre le temps écoulé depuis le dernier point (si on comptait) et gère le changement de jour. */
    private fun advance(m: Moment?) {
        if (m == null) return
        if (dayEpoch == Long.MIN_VALUE) dayEpoch = m.day
        if (weekStart == Long.MIN_VALUE) weekStart = WeeklyGoals.mondayOf(dayEpoch)
        val from = countedSinceElapsed
        val pkg = countedPkg
        // Durée mesurée en elapsedRealtime (P13) ; pendant la grâce de CETTE appli, son minuteur est suspendu.
        var duration = if (from != null && pkg != null && pkg in thresholds) (m.elapsedMs - maxOf(from, graceOf(pkg))).coerceAtLeast(0L) else 0L
        if (m.day != dayEpoch) {
            val correction = m.dayChange?.cause == DayCause.CORRECTION
            if (m.day > dayEpoch && !correction) {
                // Nouveau jour : l'intervalle en cours est coupé (§15.4) ; la part de la veille ne va qu'aux statistiques.
                val (oldPart, newPart) = splitAtDayStart(duration, m)
                if (oldPart > 0 && pkg != null) onUsage(dayEpoch, pkg, oldPart)
                duration = newPart
                resetForNewDay(m.day)
            } else {
                // CORRECTION d'un jour provisoire : ce n'est pas un minuit. Jour et semaine suivent (la semaine peut reculer : seul cas),
                // cumuls, jokers et plafond gardés ; l'intervalle en cours va entièrement au nouveau jour.
                dayEpoch = m.day
                if (correction) weekStart = WeeklyGoals.mondayOf(m.day)
            }
        }
        if (duration > 0 && pkg != null) {
            used[pkg] = (used[pkg] ?: 0L) + duration
            onUsage(dayEpoch, pkg, duration)
        }
        restartCounting(m)
        checkBlocks()
    }

    fun onForegroundChanged(packageName: String?, m: Moment?): EventVerdict {
        advance(m)
        if (packageName == null) return EventVerdict(false, "package nul")
        if (packageName == SYSTEMUI_PACKAGE) return EventVerdict(false, "systemui ignoré")
        if (isIgnoredPackage(packageName)) return EventVerdict(false, "clavier ignoré")
        if (!isForegroundCandidate(packageName)) return EventVerdict(false, "non lançable (overlay/service)")
        // Événement vers une autre appli pendant le comptage : on vérifie la fenêtre réellement active.
        if (packageName !in thresholds && isCounting()) {
            val active = activeWindowPackage()
            if (active != null && active in thresholds) return EventVerdict(false, "vérif active : $active toujours actif")
        }
        foreground = packageName
        if (packageName in thresholds) lastMonitored = packageName
        restartCounting(m)
        return EventVerdict(true, "premier plan")
    }

    /** Le service s'arrête : l'appli au premier plan n'est plus connue, on arrête de compter (pas de rattrapage à la reconnexion). */
    fun onServiceStopped(m: Moment?) {
        advance(m)
        foreground = null
        countedSinceElapsed = null
        countedPkg = null
    }

    fun onScreenChanged(on: Boolean, m: Moment?) {
        advance(m)
        screenOn = on
        restartCounting(m)
    }

    /** Écran verrouillé (keyguard affiché) : le comptage est suspendu, il reprend au déverrouillage. */
    fun onKeyguardChanged(locked: Boolean, m: Moment?) {
        advance(m)
        keyguardLocked = locked
        restartCounting(m)
    }

    /** Relecture de l'état système (écran interactif, keyguard) : à appeler à chaque événement, pas seulement aux transitions. */
    fun onSystemState(interactive: Boolean, locked: Boolean, m: Moment?) {
        advance(m)
        screenOn = interactive
        keyguardLocked = locked
        restartCounting(m)
    }

    /**
     * Appelé chaque seconde par le service tant que [state] indique counting. Vérifie la fenêtre d'application
     * réellement active : elle prime sur le dernier événement reçu. Renvoie un verdict si le premier plan a changé.
     */
    fun onTick(m: Moment?): EventVerdict? {
        advance(m)
        val active = activeWindowPackage() ?: return null
        if (active == foreground || active == SYSTEMUI_PACKAGE || isIgnoredPackage(active) || !isForegroundCandidate(active)) return null
        foreground = active
        if (active in thresholds) lastMonitored = active
        restartCounting(m)
        return EventVerdict(true, "vérif active : premier plan corrigé")
    }

    /** Remise à zéro du cumul de [pkg] seulement (ré-arme aussi son blocage). */
    fun resetAfterChallenge(pkg: String, m: Moment) {
        advance(m)
        if (pkg in used) used[pkg] = 0L
        blocked.remove(pkg)
    }

    /** Debug : remet TOUS les cumuls à zéro. */
    fun resetAll(m: Moment) {
        advance(m)
        for (k in used.keys) used[k] = 0L
        blocked.clear()
    }

    /** Défi réussi pour [pkg] : remise à zéro de CETTE appli + un défi de plus aujourd'hui (compteur global, remis à zéro au nouveau jour). */
    fun completeChallenge(pkg: String, m: Moment) {
        resetAfterChallenge(pkg, m)
        challengesToday++
    }

    /**
     * Défi libre réussi : gagne jusqu'à [requestedMs] de temps, réduit pour ne pas dépasser le plafond du jour
     * (FreeChallenge.DAILY_CAP_MS). Renvoie le gain réel (0 une fois le plafond atteint). Le gain s'AJOUTE au crédit en attente (défis
     * successifs, §17.2) ; il n'est attribué à une appli qu'ensuite, par [applyFreeCredit].
     */
    fun earnFreeCredit(requestedMs: Long, m: Moment): Long {
        advance(m)
        val gained = minOf(requestedMs.coerceAtLeast(0L), FreeChallenge.remainingMs(freeCreditMs))
        freeCreditMs += gained
        pendingMs += gained
        return gained
    }

    /**
     * Option A (§17.2) : attribue au plus [ms] du crédit en attente à [pkg], dont la limite du jour monte d'autant ; le cumul brut
     * n'est jamais touché. Renvoie le temps attribué. Garde « déjà crédité » : sans crédit en attente, 0 (un second appui ne crédite
     * rien). Q43 (a) : 0 pour une appli bloquée (état durable, joker compris) ou non surveillée ; le crédit reste alors en attente.
     */
    fun applyFreeCredit(pkg: String, ms: Long, m: Moment): Long {
        advance(m)
        if (pkg !in thresholds || pkg in blocked) return 0L
        val given = minOf(ms.coerceAtLeast(0L), pendingMs)
        if (given <= 0L) return 0L
        pendingMs -= given
        bonus[pkg] = (bonus[pkg] ?: 0L) + given
        return given
    }

    /** Debug : remet le plafond du défi libre à zéro gagné. */
    fun resetFreeCredit(m: Moment) {
        advance(m)
        freeCreditMs = 0L
    }

    /**
     * Déblocage d'urgence pour [pkg], qui doit être bloquée : consomme une urgence (quota commun) et suspend le blocage
     * de CETTE appli seulement pendant [graceMs] de temps réel (elapsedRealtime) ; son cumul n'est PAS remis à zéro, donc le
     * blocage revient à la fin. Faux (rien fait) s'il n'en reste plus ou si [pkg] n'est pas bloquée.
     */
    fun useEmergency(pkg: String, m: Moment, graceMs: Long): Boolean {
        advance(m)
        if (pkg !in blocked || emergencyLeft <= 0) return false
        emergencyLeft--
        graceUntilElapsed[pkg] = m.elapsedMs + graceMs
        return true
    }

    /** Debug : remet les urgences du jour au maximum. */
    fun reloadEmergencies(m: Moment) {
        advance(m)
        emergencyLeft = emergencyPerDay
    }

    fun setEmergencyPerDay(n: Int, m: Moment) {
        advance(m)
        emergencyPerDay = n.coerceAtLeast(0)
        emergencyLeft = emergencyLeft.coerceAtMost(emergencyPerDay)
    }

    /** Debug : cumul de [pkg] = son seuil, donc elle passe à bloquée (le blocage reste inactif pendant sa grâce). */
    fun forceBlock(pkg: String, m: Moment) {
        advance(m)
        if (pkg !in thresholds) return
        used[pkg] = limitOf(pkg) // limite du jour, supplément compris
        checkBlocks()
    }

    fun setThreshold(pkg: String, ms: Long, m: Moment) {
        advance(m)
        applyThresholds(thresholds + (pkg to ms))
        checkBlocks()
    }

    /** Avance le minuteur (changement de jour compris) sans autre effet. */
    fun refresh(m: Moment?) = advance(m)

    /** Pose les réglages actifs (seuil de chaque appli, urgences par jour) en une fois. */
    fun applySettings(s: TimerSettings, m: Moment?) {
        advance(m)
        applyThresholds(s.thresholds)
        emergencyPerDay = s.emergencyPerDay.coerceAtLeast(0)
        emergencyLeft = emergencyLeft.coerceAtMost(emergencyPerDay)
        restartCounting(m)
        checkBlocks()
    }

    /** Fin de grâce de [pkg] en elapsedRealtime. */
    fun setGraceUntilElapsed(pkg: String, untilElapsed: Long, m: Moment) {
        advance(m)
        graceUntilElapsed[pkg] = untilElapsed
    }

    /** Debug : applique une remise à zéro de nouveau jour sans toucher à l'horloge de confiance (le jour enregistré passe à la veille). */
    fun simulateMidnight(m: Moment) {
        advance(m)
        dayEpoch -= 1
        advance(m)
    }

    /**
     * Recharge l'état sauvegardé (grâce déjà en elapsed, reportée à travers un redémarrage par l'appelant). Un jour de confiance
     * en avant du jour sauvegardé remet les cumuls à zéro.
     */
    fun restore(snapshot: UsageSnapshot, m: Moment) {
        dayEpoch = snapshot.dayEpoch
        thresholds = snapshot.thresholds
        used.clear()
        for (pkg in thresholds.keys) used[pkg] = snapshot.used[pkg] ?: 0L
        graceUntilElapsed.clear()
        graceUntilElapsed.putAll(snapshot.graceUntilElapsed)
        emergencyPerDay = snapshot.emergencyPerDay
        emergencyLeft = if (snapshot.emergencyLeft < 0) emergencyPerDay else snapshot.emergencyLeft.coerceAtMost(emergencyPerDay)
        challengesToday = snapshot.challengesToday.coerceAtLeast(0)
        weekStart = if (snapshot.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(snapshot.dayEpoch) else snapshot.weekStart
        freeCreditMs = snapshot.freeCreditMs.coerceIn(0L, FreeChallenge.DAILY_CAP_MS)
        // §17.3 : supplément et crédit en attente relus des stats (déjà chargées et décalées par une éventuelle CORRECTION), sur le jour
        // où le minuteur se trouvera après [advance] quand celui-ci ne remet rien à zéro ; sinon c'est resetForNewDay qui relit.
        val reset = m.day > dayEpoch && m.dayChange?.cause != DayCause.CORRECTION
        bonus.clear()
        pendingMs = 0L
        if (!reset) loadFree(freeStateOf(m.day))
        // Déjà au-dessus de la limite du jour avant le redémarrage : l'état est restitué sans ré-émettre l'événement.
        blocked.clear()
        for (pkg in thresholds.keys) if ((used[pkg] ?: 0L) >= limitOf(pkg)) blocked.add(pkg)
        restartCounting(m)
        advance(m) // si le jour de confiance a avancé pendant l'arrêt, remet cumuls et blocages à zéro
    }

    /** L'ancre ([UsageSnapshot.anchor]) est ajoutée par le propriétaire de l'horloge. */
    fun snapshot(): UsageSnapshot = UsageSnapshot(
        used = used.toMap(), dayEpoch = dayEpoch, thresholds = thresholds,
        emergencyLeft = emergencyLeft, emergencyPerDay = emergencyPerDay, challengesToday = challengesToday,
        weekStart = weekStart, freeCreditMs = freeCreditMs, graceUntilElapsed = graceUntilElapsed.toMap(),
    )

    fun state(serviceConnected: Boolean = false) = UsageState(
        foregroundPackage = foreground,
        lastMonitoredPackage = lastMonitored,
        usage = thresholds.mapValues { (pkg, limit) -> AppUsage(used[pkg] ?: 0L, limit, bonus[pkg] ?: 0L) },
        blocked = blocked.toSet(),
        graceUntilElapsed = graceUntilElapsed.toMap(),
        screenOn = screenOn,
        keyguardLocked = keyguardLocked,
        counting = isCounting(),
        serviceConnected = serviceConnected,
        emergencyLeft = emergencyLeft,
        emergencyPerDay = emergencyPerDay,
        challengesToday = challengesToday,
        weekStart = weekStart,
        freeCreditMs = freeCreditMs,
        freePendingMs = pendingMs,
    )

    companion object {
        const val DEFAULT_THRESHOLD_MS = 15 * 60 * 1000L
        const val DEFAULT_EMERGENCY_PER_DAY = 2
        const val SYSTEMUI_PACKAGE = "com.android.systemui"

        /** Applis surveillées par défaut (Instagram et Instagram Lite), 15 min chacune. */
        fun defaultThresholds(): Map<String, Long> = Constants.DEFAULT_MONITORED_PACKAGES.associateWith { DEFAULT_THRESHOLD_MS }
    }
}
