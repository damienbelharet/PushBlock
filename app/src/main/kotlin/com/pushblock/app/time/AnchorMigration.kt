package com.pushblock.app.time

import java.time.ZoneId

/**
 * Migration d'un téléphone déjà installé (pas d'ancre sauvegardée), §15.2. Pure. La graine n'est **jamais provisoire** (Q26) :
 * l'heure réseau est adoptée au premier avancement sans `CORRECTION`, et le jour sauvegardé ne recule pas (R5).
 */
object AnchorMigration {
    /**
     * Graine tirée du dernier couple (heure murale, elapsedRealtime) du minuteur et de son jour. Null sans ce couple (très ancienne
     * sauvegarde) : l'appelant repart alors d'une première ancre ([TrustedClock.advance] avec null), comme une installation neuve.
     */
    fun seed(lastWallMs: Long, lastElapsedMs: Long, dayEpoch: Long, zone: ZoneId): TrustedAnchor? {
        if (lastWallMs == Long.MIN_VALUE || lastElapsedMs == Long.MIN_VALUE) return null
        return TrustedAnchor(
            wallMs = lastWallMs, elapsedMs = lastElapsedMs, bootCount = null, zoneId = zone.id, trustedDay = dayEpoch,
            lastElapsedMs = lastElapsedMs, lastNowMs = lastWallMs, provisional = false,
        )
    }

    /**
     * Ancienne grâce en heure murale, convertie une fois : reste = fin − heure murale, borné à [0, [maxMs]] (durée du joker réglée),
     * d'où la fin en elapsed = [elapsedNow] + reste. Un reste nul donne 0 (aucune grâce).
     */
    fun graceFromWall(graceWall: Map<String, Long>, wallNow: Long, elapsedNow: Long, maxMs: Long): Map<String, Long> =
        graceWall.mapValues { (_, end) ->
            val rest = (end - wallNow).coerceIn(0L, maxMs.coerceAtLeast(0L))
            if (rest > 0) elapsedNow + rest else 0L
        }

    /**
     * Grâce en elapsed à travers un redémarrage (§15.5) : reste au dernier avancement = fin − [lastElapsedBefore] ; après le
     * redémarrage, fin = elapsed actuel + max(0, reste − elapsed actuel), puisqu'au moins le temps de ce démarrage s'est écoulé.
     */
    fun graceAfterReboot(grace: Map<String, Long>, lastElapsedBefore: Long, elapsedNow: Long): Map<String, Long> =
        grace.mapValues { (_, end) ->
            val rest = (end - lastElapsedBefore - elapsedNow).coerceAtLeast(0L)
            if (end > 0 && rest > 0) elapsedNow + rest else 0L
        }
}
