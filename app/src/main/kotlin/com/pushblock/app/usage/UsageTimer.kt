package com.pushblock.app.usage

import com.pushblock.app.block.FreeChallenge
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.settings.TimerSettings
import com.pushblock.app.util.Constants
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** Cumul du jour et seuil d'une appli surveillée. */
data class AppUsage(val usedMs: Long, val thresholdMs: Long) {
    val remainingMs: Long get() = (thresholdMs - usedMs).coerceAtLeast(0L)
}

/** Photo de l'état du minuteur (immuable, exposée par UsageTracker). */
data class UsageState(
    val foregroundPackage: String? = null,
    /** Dernière appli surveillée vue au premier plan : c'est elle que l'écran de blocage concerne (le premier plan devient PushBlock). */
    val lastMonitoredPackage: String? = null,
    /** Cumul et seuil de chaque appli surveillée (ordre stable). */
    val usage: Map<String, AppUsage> = UsageTimer.defaultThresholds().mapValues { AppUsage(0L, it.value) },
    /** Applis dont le cumul a atteint le seuil (le blocage les concerne, chacune pour elle-même). */
    val blocked: Set<String> = emptySet(),
    /** Fin de grâce / d'urgence de chaque appli (0 ou absent = aucune). */
    val graceUntil: Map<String, Long> = emptyMap(),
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
) {
    val packages: Set<String> get() = usage.keys

    fun usedMs(pkg: String) = usage[pkg]?.usedMs ?: 0L
    fun thresholdMs(pkg: String) = usage[pkg]?.thresholdMs ?: UsageTimer.DEFAULT_THRESHOLD_MS
    fun remainingMs(pkg: String) = usage[pkg]?.remainingMs ?: 0L
    fun isBlocked(pkg: String) = pkg in blocked
    fun graceOf(pkg: String) = graceUntil[pkg] ?: 0L

    /** Au moins une appli est bloquée (même en urgence). */
    val anyBlocked: Boolean get() = blocked.isNotEmpty()

    /**
     * L'appli concernée par l'écran de blocage à l'instant [now] : bloquée et hors urgence/grâce. Préfère la dernière
     * appli surveillée vue au premier plan ; null si aucune n'est à bloquer.
     */
    fun blockTarget(now: Long): String? {
        val active = blocked.filter { graceOf(it) <= now }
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
    val graceUntil: Map<String, Long>,
    /** Dernier couple (heure murale, elapsedRealtime) vu : sert à détecter une modification manuelle de l'horloge. MIN_VALUE = inconnu. */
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
 * Logique pure du minuteur d'usage (sans Android) : l'horloge (ms epoch) est passée à chaque appel
 * pour pouvoir tout tester. Non thread-safe : UsageTracker sérialise les accès.
 * Chaque appli surveillée a son seuil et son cumul ; le cumul ne compte que pour l'appli au premier plan.
 *
 * @param isIgnoredPackage vrai pour les packages qui ne changent pas l'appli au premier plan (clavier actif…) ;
 *   com.android.systemui est toujours ignoré.
 * @param isForegroundCandidate vrai pour les packages qui peuvent devenir l'appli au premier plan (appli lançable ou
 *   lanceur) ; tous les autres (overlays, services système, gms, as…) sont ignorés.
 * @param activeWindowPackage package de la fenêtre d'application réellement active (getWindows), null si inconnu.
 * @param onBlockRequired appelé UNE fois (avec le package) au passage du cumul d'une appli au-dessus de son seuil.
 * @param elapsedNow elapsedRealtime (ms, ne saute pas quand on change l'heure, diminue au redémarrage) ; null = on suppose
 *   l'horloge murale cohérente (pas de détection).
 * @param onLog message de diagnostic (horloge modifiée…).
 * @param onUsage (jour local en epoch day, package, durée comptée en ms) : alimente les statistiques.
 * @param onRealMidnight appelé à chaque VRAI minuit (jamais sur horloge modifiée) ; renvoie les réglages en attente
 *   à appliquer maintenant (avant le rechargement des urgences), ou null.
 */
class UsageTimer(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val isIgnoredPackage: (String) -> Boolean = { false },
    private val isForegroundCandidate: (String) -> Boolean = { true },
    private val activeWindowPackage: () -> String? = { null },
    private val onBlockRequired: (String) -> Unit = {},
    private val elapsedNow: (() -> Long)? = null,
    private val onLog: (String) -> Unit = {},
    private val onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
    private val onRealMidnight: () -> TimerSettings? = { null },
) {
    private var foreground: String? = null
    private var lastMonitored: String? = null
    private var screenOn = true
    private var keyguardLocked = false
    private var thresholds: Map<String, Long> = defaultThresholds()
    private val used = LinkedHashMap<String, Long>().also { m -> thresholds.keys.forEach { m[it] = 0L } }
    private val blocked = LinkedHashSet<String>()
    private val graceUntil = HashMap<String, Long>()
    private var dayEpoch: Long = Long.MIN_VALUE
    private var lastWallMs = Long.MIN_VALUE
    private var lastElapsedMs = Long.MIN_VALUE
    private var emergencyPerDay = DEFAULT_EMERGENCY_PER_DAY
    private var emergencyLeft = DEFAULT_EMERGENCY_PER_DAY
    private var challengesToday = 0
    private var weekStart = Long.MIN_VALUE
    private var freeCreditMs = 0L

    /** Instant jusqu'auquel le temps a déjà été compté, et pour quelle appli ; null si on ne comptait pas. */
    private var countedUntil: Long? = null
    private var countedPkg: String? = null

    private fun isCounting() = screenOn && !keyguardLocked && foreground in thresholds

    private fun restartCounting(now: Long) {
        if (isCounting()) {
            countedUntil = now
            countedPkg = foreground
        } else {
            countedUntil = null
            countedPkg = null
        }
    }

    private fun graceOf(pkg: String) = graceUntil[pkg] ?: 0L

    private fun dayOf(now: Long) = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()

    private fun startOfDay(epochDay: Long) =
        java.time.LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * Vrai minuit ? Faux si l'horloge murale a été modifiée à la main : l'écart d'heure murale depuis le dernier point
     * diffère de plus de [CLOCK_TOLERANCE_MS] de l'écart d'elapsedRealtime. Un elapsedRealtime qui diminue = redémarrage
     * (l'écart n'est alors pas comparable) : le changement de jour est accepté.
     */
    private fun isRealDayChange(now: Long, elapsed: Long): Boolean {
        if (lastWallMs == Long.MIN_VALUE || lastElapsedMs == Long.MIN_VALUE) return true
        if (elapsed < lastElapsedMs) return true
        return abs((now - lastWallMs) - (elapsed - lastElapsedMs)) <= CLOCK_TOLERANCE_MS
    }

    /** Pose les seuils : les nouvelles applis démarrent à 0, les applis retirées disparaissent (cumul, blocage). */
    private fun applyThresholds(newThresholds: Map<String, Long>) {
        thresholds = newThresholds
        for (pkg in newThresholds.keys) used.putIfAbsent(pkg, 0L)
        used.keys.retainAll(newThresholds.keys)
        blocked.retainAll(newThresholds.keys)
        if (lastMonitored !in newThresholds) lastMonitored = null
    }

    /** Chaque appli dont le cumul a atteint le seuil est bloquée, avec un événement unique. */
    private fun checkBlocks() {
        for ((pkg, limit) in thresholds) {
            if (pkg !in blocked && (used[pkg] ?: 0L) >= limit) {
                blocked.add(pkg)
                onBlockRequired(pkg)
            }
        }
    }

    /** Intègre le temps écoulé depuis le dernier point (si on comptait) et gère le changement de jour. */
    private fun advance(now: Long) {
        val elapsed = elapsedNow?.invoke() ?: now
        val today = dayOf(now)
        if (dayEpoch == Long.MIN_VALUE) dayEpoch = today
        if (weekStart == Long.MIN_VALUE) weekStart = WeeklyGoals.mondayOf(dayEpoch)
        if (today != dayEpoch) {
            if (isRealDayChange(now, elapsed)) {
                // Le temps compté avant minuit appartient encore à la veille (statistiques).
                val from0 = countedUntil
                val pkg0 = countedPkg
                if (from0 != null && pkg0 != null) {
                    val d = startOfDay(today) - maxOf(from0, graceOf(pkg0))
                    if (d > 0) onUsage(dayEpoch, pkg0, d)
                }
                // Minuit passé : tous les cumuls repartent de zéro ; seul le temps après minuit compte pour le nouveau jour.
                dayEpoch = today
                for (k in used.keys) used[k] = 0L
                blocked.clear()
                onRealMidnight()?.let { applyThresholds(it.thresholds); emergencyPerDay = it.emergencyPerDay }
                emergencyLeft = emergencyPerDay
                challengesToday = 0
                freeCreditMs = 0L // le plafond du défi libre repart au vrai minuit seulement (jamais sur horloge modifiée)
                // La semaine des objectifs ne change qu'au vrai minuit, comme les cumuls (jamais sur horloge modifiée).
                weekStart = WeeklyGoals.nextWeekStart(weekStart, today)
                countedUntil = countedUntil?.let { maxOf(it, startOfDay(today)) }
            } else {
                // Horloge modifiée à la main : pas de remise à zéro, la prochaine se fera au prochain vrai minuit.
                onLog("horloge modifiée : changement de jour ignoré (heure murale ${now - lastWallMs} ms, elapsedRealtime ${elapsed - lastElapsedMs} ms)")
                dayEpoch = today
            }
        }
        lastWallMs = now
        lastElapsedMs = elapsed
        val from = countedUntil
        val pkg = countedPkg
        if (from != null && pkg != null && pkg in thresholds && now > from) {
            // Pendant la grâce de CETTE appli, son minuteur est suspendu.
            val effectiveFrom = maxOf(from, graceOf(pkg))
            if (now > effectiveFrom) {
                used[pkg] = (used[pkg] ?: 0L) + (now - effectiveFrom)
                onUsage(dayEpoch, pkg, now - effectiveFrom)
            }
        }
        restartCounting(now)
        checkBlocks()
    }

    fun onForegroundChanged(packageName: String?, now: Long): EventVerdict {
        advance(now)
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
        restartCounting(now)
        return EventVerdict(true, "premier plan")
    }

    /** Le service s'arrête : l'appli au premier plan n'est plus connue, on arrête de compter (pas de rattrapage à la reconnexion). */
    fun onServiceStopped(now: Long) {
        advance(now)
        foreground = null
        countedUntil = null
        countedPkg = null
    }

    fun onScreenChanged(on: Boolean, now: Long) {
        advance(now)
        screenOn = on
        restartCounting(now)
    }

    /** Écran verrouillé (keyguard affiché) : le comptage est suspendu, il reprend au déverrouillage. */
    fun onKeyguardChanged(locked: Boolean, now: Long) {
        advance(now)
        keyguardLocked = locked
        restartCounting(now)
    }

    /** Relecture de l'état système (écran interactif, keyguard) : à appeler à chaque événement, pas seulement aux transitions. */
    fun onSystemState(interactive: Boolean, locked: Boolean, now: Long) {
        advance(now)
        screenOn = interactive
        keyguardLocked = locked
        restartCounting(now)
    }

    /**
     * Appelé chaque seconde par le service tant que [state] indique counting. Vérifie la fenêtre d'application
     * réellement active : elle prime sur le dernier événement reçu. Renvoie un verdict si le premier plan a changé.
     */
    fun onTick(now: Long): EventVerdict? {
        advance(now)
        val active = activeWindowPackage() ?: return null
        if (active == foreground || active == SYSTEMUI_PACKAGE || isIgnoredPackage(active) || !isForegroundCandidate(active)) return null
        foreground = active
        if (active in thresholds) lastMonitored = active
        restartCounting(now)
        return EventVerdict(true, "vérif active : premier plan corrigé")
    }

    /** Remise à zéro du cumul de [pkg] seulement (ré-arme aussi son blocage). */
    fun resetAfterChallenge(pkg: String, now: Long) {
        advance(now)
        if (pkg in used) used[pkg] = 0L
        blocked.remove(pkg)
    }

    /** Debug : remet TOUS les cumuls à zéro. */
    fun resetAll(now: Long) {
        advance(now)
        for (k in used.keys) used[k] = 0L
        blocked.clear()
    }

    /** Défi réussi pour [pkg] : remise à zéro de CETTE appli + un défi de plus aujourd'hui (compteur global, remis à zéro au vrai minuit). */
    fun completeChallenge(pkg: String, now: Long) {
        resetAfterChallenge(pkg, now)
        challengesToday++
    }

    /**
     * Défi libre réussi : gagne jusqu'à [requestedMs] de temps, réduit pour ne pas dépasser le plafond du jour
     * (FreeChallenge.DAILY_CAP_MS). Renvoie le gain réel (0 une fois le plafond atteint). Le temps n'est attribué à une
     * appli qu'ensuite, par [applyFreeCredit].
     */
    fun earnFreeCredit(requestedMs: Long, now: Long): Long {
        advance(now)
        val gained = minOf(requestedMs.coerceAtLeast(0L), FreeChallenge.remainingMs(freeCreditMs))
        freeCreditMs += gained
        return gained
    }

    /**
     * Retire [ms] du cumul du jour de [pkg] (jamais sous 0). Renvoie le temps réellement retiré. Sans effet sur une appli
     * bloquée (le défi libre n'existe pas pendant un blocage) ou non surveillée.
     */
    fun applyFreeCredit(pkg: String, ms: Long, now: Long): Long {
        advance(now)
        if (pkg !in used || pkg in blocked) return 0L
        val before = used[pkg] ?: 0L
        val after = (before - ms.coerceAtLeast(0L)).coerceAtLeast(0L)
        used[pkg] = after
        return before - after
    }

    /** Debug : remet le plafond du défi libre à zéro gagné. */
    fun resetFreeCredit(now: Long) {
        advance(now)
        freeCreditMs = 0L
    }

    /**
     * Déblocage d'urgence pour [pkg], qui doit être bloquée : consomme une urgence (quota commun) et suspend le blocage
     * de CETTE appli seulement pendant [graceMs] ; son cumul n'est PAS remis à zéro, donc le blocage revient à la fin.
     * Faux (rien fait) s'il n'en reste plus ou si [pkg] n'est pas bloquée.
     */
    fun useEmergency(pkg: String, now: Long, graceMs: Long): Boolean {
        advance(now)
        if (pkg !in blocked || emergencyLeft <= 0) return false
        emergencyLeft--
        graceUntil[pkg] = now + graceMs
        return true
    }

    /** Debug : remet les urgences du jour au maximum. */
    fun reloadEmergencies(now: Long) {
        advance(now)
        emergencyLeft = emergencyPerDay
    }

    fun setEmergencyPerDay(n: Int, now: Long) {
        advance(now)
        emergencyPerDay = n.coerceAtLeast(0)
        emergencyLeft = emergencyLeft.coerceAtMost(emergencyPerDay)
    }

    /** Debug : cumul de [pkg] = son seuil, donc elle passe à bloquée (le blocage reste inactif pendant sa grâce). */
    fun forceBlock(pkg: String, now: Long) {
        advance(now)
        val limit = thresholds[pkg] ?: return
        used[pkg] = limit
        checkBlocks()
    }

    fun setThreshold(pkg: String, ms: Long, now: Long) {
        advance(now)
        applyThresholds(thresholds + (pkg to ms))
        checkBlocks()
    }

    /** Avance l'horloge interne (changement de jour compris) sans autre effet. */
    fun refresh(now: Long) = advance(now)

    /** Pose les réglages actifs (seuil de chaque appli, urgences par jour) en une fois. */
    fun applySettings(s: TimerSettings, now: Long) {
        advance(now)
        applyThresholds(s.thresholds)
        emergencyPerDay = s.emergencyPerDay.coerceAtLeast(0)
        emergencyLeft = emergencyLeft.coerceAtMost(emergencyPerDay)
        restartCounting(now)
        checkBlocks()
    }

    fun setGraceUntil(pkg: String, until: Long, now: Long) {
        advance(now)
        graceUntil[pkg] = until
    }

    /** Debug : fait croire que le jour enregistré est la veille, le prochain avancement passe donc minuit. */
    fun simulateMidnight(now: Long) {
        advance(now)
        dayEpoch -= 1
        advance(now)
    }

    /** Recharge l'état sauvegardé. Un jour différent d'aujourd'hui remet les cumuls à zéro. */
    fun restore(snapshot: UsageSnapshot, now: Long) {
        dayEpoch = snapshot.dayEpoch
        thresholds = snapshot.thresholds
        used.clear()
        for (pkg in thresholds.keys) used[pkg] = snapshot.used[pkg] ?: 0L
        graceUntil.clear()
        graceUntil.putAll(snapshot.graceUntil)
        lastWallMs = snapshot.lastWallMs
        lastElapsedMs = snapshot.lastElapsedMs
        emergencyPerDay = snapshot.emergencyPerDay
        emergencyLeft = if (snapshot.emergencyLeft < 0) emergencyPerDay else snapshot.emergencyLeft.coerceAtMost(emergencyPerDay)
        challengesToday = snapshot.challengesToday.coerceAtLeast(0)
        weekStart = if (snapshot.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(snapshot.dayEpoch) else snapshot.weekStart
        freeCreditMs = snapshot.freeCreditMs.coerceIn(0L, FreeChallenge.DAILY_CAP_MS)
        // Déjà au-dessus du seuil avant le redémarrage : l'état est restitué sans ré-émettre l'événement.
        blocked.clear()
        for ((pkg, limit) in thresholds) if ((used[pkg] ?: 0L) >= limit) blocked.add(pkg)
        restartCounting(now)
        advance(now) // si le jour a changé pendant l'arrêt, remet cumuls et blocages à zéro
    }

    fun snapshot(): UsageSnapshot = UsageSnapshot(
        used.toMap(), dayEpoch, thresholds, graceUntil.toMap(), lastWallMs, lastElapsedMs, emergencyLeft, emergencyPerDay, challengesToday, weekStart, freeCreditMs,
    )

    fun state(serviceConnected: Boolean = false) = UsageState(
        foregroundPackage = foreground,
        lastMonitoredPackage = lastMonitored,
        usage = thresholds.mapValues { (pkg, limit) -> AppUsage(used[pkg] ?: 0L, limit) },
        blocked = blocked.toSet(),
        graceUntil = graceUntil.toMap(),
        screenOn = screenOn,
        keyguardLocked = keyguardLocked,
        counting = isCounting(),
        serviceConnected = serviceConnected,
        emergencyLeft = emergencyLeft,
        emergencyPerDay = emergencyPerDay,
        challengesToday = challengesToday,
        weekStart = weekStart,
        freeCreditMs = freeCreditMs,
    )

    companion object {
        const val DEFAULT_THRESHOLD_MS = 15 * 60 * 1000L
        const val DEFAULT_EMERGENCY_PER_DAY = 2
        /** Écart toléré entre l'heure murale et elapsedRealtime avant de considérer l'horloge modifiée. */
        const val CLOCK_TOLERANCE_MS = 2 * 60 * 1000L
        const val SYSTEMUI_PACKAGE = "com.android.systemui"

        /** Applis surveillées par défaut (Instagram et Instagram Lite), 15 min chacune. */
        fun defaultThresholds(): Map<String, Long> = Constants.DEFAULT_MONITORED_PACKAGES.associateWith { DEFAULT_THRESHOLD_MS }
    }
}
