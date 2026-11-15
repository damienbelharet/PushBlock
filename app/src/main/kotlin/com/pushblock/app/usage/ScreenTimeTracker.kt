package com.pushblock.app.usage

import com.pushblock.app.time.DayCause
import com.pushblock.app.time.Moment
import com.pushblock.app.time.splitAtDayStart

/**
 * Temps d'écran total : cumule, par jour et par package, le temps de TOUTE appli au premier plan (hors lanceur et
 * PushBlock), seulement écran allumé et déverrouillé. Séparé du minuteur de blocage ([UsageTimer]) : il n'a ni seuil,
 * ni blocage, ni grâce, et ne décide jamais du premier plan, il suit celui que le minuteur a déjà établi (appli
 * lançable, overlays ignorés, fenêtre active vérifiée).
 *
 * Pas de tick permanent : le temps n'est ajouté qu'aux changements (appli, écran, verrouillage) via [sync]. Chaque appel reçoit
 * un [Moment] de l'horloge de confiance : la durée se mesure en elapsedRealtime, le jour vient du jour de confiance, et un
 * intervalle est coupé au changement de jour par la même formule que le minuteur (PLAN_horloge_serie.md §15.4). Logique pure.
 * Non thread-safe : UsageTracker sérialise les accès.
 *
 * @param isExcluded vrai pour les packages jamais comptés (lanceur, PushBlock).
 * @param onUsage (jour de confiance en epoch day, package, durée en ms).
 */
class ScreenTimeTracker(
    private val isExcluded: (String) -> Boolean = { false },
    private val onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
) {
    private var dayEpoch = Long.MIN_VALUE
    private var lastElapsedMs = Long.MIN_VALUE

    /** Appli en cours de comptage depuis le dernier point (null = on ne comptait pas). */
    private var countedPkg: String? = null

    /** Vrai tant qu'une appli est comptée (écran allumé et déverrouillé, appli non exclue). */
    val counting: Boolean get() = countedPkg != null

    /**
     * Intègre le temps écoulé depuis le dernier point à l'état PRÉCÉDENT, puis adopte le nouvel état : [foreground]
     * (premier plan retenu par le minuteur ; null quand le service s'arrête : plus de comptage, pas de rattrapage), écran allumé
     * ([screenOn]) et keyguard ([locked]). [m] null (avant la fin du chargement) : rien n'est compté, l'état n'est pas adopté.
     */
    fun sync(foreground: String?, screenOn: Boolean, locked: Boolean, m: Moment?) {
        if (m == null) return
        advance(m)
        countedPkg = foreground?.takeIf { screenOn && !locked && !isExcluded(it) }
    }

    private fun advance(m: Moment) {
        if (dayEpoch == Long.MIN_VALUE) dayEpoch = m.day
        val pkg = countedPkg
        // Durée mesurée en elapsedRealtime : une modification de l'heure ne gonfle jamais le temps compté ; un redémarrage
        // (elapsed plus petit) ne compte rien.
        var duration = if (pkg == null || lastElapsedMs == Long.MIN_VALUE) 0L else (m.elapsedMs - lastElapsedMs).coerceAtLeast(0L)
        if (m.day != dayEpoch) {
            if (m.day > dayEpoch && m.dayChange?.cause != DayCause.CORRECTION && pkg != null) {
                val (oldPart, newPart) = splitAtDayStart(duration, m)
                if (oldPart > 0) onUsage(dayEpoch, pkg, oldPart)
                duration = newPart
            }
            dayEpoch = m.day // correction : tout au nouveau jour
        }
        if (pkg != null && duration > 0) onUsage(dayEpoch, pkg, duration)
        lastElapsedMs = m.elapsedMs
    }
}
