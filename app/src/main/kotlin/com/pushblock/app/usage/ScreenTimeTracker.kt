package com.pushblock.app.usage

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Temps d'écran total : cumule, par jour et par package, le temps de TOUTE appli au premier plan (hors lanceur et
 * PushBlock), seulement écran allumé et déverrouillé. Séparé du minuteur de blocage ([UsageTimer]) : il n'a ni seuil,
 * ni blocage, ni grâce, et ne décide jamais du premier plan, il suit celui que le minuteur a déjà établi (appli
 * lançable, overlays ignorés, fenêtre active vérifiée).
 *
 * Pas de tick permanent : le temps n'est ajouté qu'aux changements (appli, écran, verrouillage) via [sync]. La durée
 * se mesure avec elapsedRealtime (qui ne saute pas quand on change l'heure) ; l'horloge murale ne sert qu'à choisir le
 * jour. Logique pure, horloges passées en paramètre. Non thread-safe : UsageTracker sérialise les accès.
 *
 * @param isExcluded vrai pour les packages jamais comptés (lanceur, PushBlock).
 * @param elapsedNow elapsedRealtime (ms) ; null = on suppose l'horloge murale cohérente.
 * @param onUsage (jour local en epoch day, package, durée en ms).
 * @param onLog message de diagnostic (horloge modifiée…).
 */
class ScreenTimeTracker(
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val isExcluded: (String) -> Boolean = { false },
    private val elapsedNow: (() -> Long)? = null,
    private val onLog: (String) -> Unit = {},
    private val onUsage: (Long, String, Long) -> Unit = { _, _, _ -> },
) {
    private var dayEpoch = Long.MIN_VALUE
    private var lastWallMs = Long.MIN_VALUE
    private var lastElapsedMs = Long.MIN_VALUE

    /** Appli en cours de comptage depuis le dernier point (null = on ne comptait pas). */
    private var countedPkg: String? = null

    /** Vrai tant qu'une appli est comptée (écran allumé et déverrouillé, appli non exclue). */
    val counting: Boolean get() = countedPkg != null

    /**
     * Intègre le temps écoulé depuis le dernier point à l'état PRÉCÉDENT, puis adopte le nouvel état : [foreground]
     * (premier plan retenu par le minuteur ; null quand le service s'arrête : plus de comptage, pas de rattrapage), écran allumé ([screenOn]) et keyguard ([locked]).
     */
    fun sync(foreground: String?, screenOn: Boolean, locked: Boolean, now: Long) {
        val elapsed = elapsedNow?.invoke() ?: now
        advance(now, elapsed)
        countedPkg = foreground?.takeIf { screenOn && !locked && !isExcluded(it) }
    }

    private fun dayOf(now: Long) = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()

    private fun startOfDay(epochDay: Long) = LocalDate.ofEpochDay(epochDay).atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * Vrai minuit ? Même règle que le minuteur : faux si l'heure murale a bougé d'un autre écart que elapsedRealtime
     * (plus de [UsageTimer.CLOCK_TOLERANCE_MS]) ; un elapsedRealtime qui diminue = redémarrage, accepté.
     */
    private fun isRealDayChange(now: Long, elapsed: Long): Boolean {
        if (lastWallMs == Long.MIN_VALUE || lastElapsedMs == Long.MIN_VALUE) return true
        if (elapsed < lastElapsedMs) return true
        return abs((now - lastWallMs) - (elapsed - lastElapsedMs)) <= UsageTimer.CLOCK_TOLERANCE_MS
    }

    private fun advance(now: Long, elapsed: Long) {
        val today = dayOf(now)
        if (dayEpoch == Long.MIN_VALUE) dayEpoch = today
        val pkg = countedPkg
        // Durée mesurée par elapsedRealtime : une modification de l'horloge murale ne gonfle jamais le temps compté.
        var duration = if (pkg == null || lastElapsedMs == Long.MIN_VALUE) 0L else (elapsed - lastElapsedMs).coerceAtLeast(0L)
        if (today != dayEpoch) {
            if (isRealDayChange(now, elapsed)) {
                // Vrai minuit : ce qui précède minuit appartient encore à la veille.
                if (pkg != null && today > dayEpoch && lastWallMs != Long.MIN_VALUE) {
                    val before = (startOfDay(today) - lastWallMs).coerceIn(0L, duration)
                    if (before > 0) onUsage(dayEpoch, pkg, before)
                    duration -= before
                }
            } else {
                // Horloge modifiée à la main : pas de découpage, le jour est simplement adopté (comme le minuteur).
                onLog("horloge modifiée : changement de jour ignoré par le temps d'écran")
            }
            dayEpoch = today
        }
        if (pkg != null && duration > 0) onUsage(dayEpoch, pkg, duration)
        lastWallMs = now
        lastElapsedMs = elapsed
    }
}
