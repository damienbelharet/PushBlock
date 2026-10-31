package com.pushblock.app.xp

/**
 * Garde d'horloge (anti-triche) : l'XP n'est jamais créditée « dans le passé » d'un instant déjà vu, et les données datées dans le futur
 * sont ignorées. Pure : l'instant le plus récent déjà vu ([highWaterMs]) est mémorisé par [XpRepository].
 */
object XpClock {
    /** Recul toléré de l'horloge (corrections réseau, petites dérives) avant de refuser tout crédit. */
    const val TOLERANCE_MS = 10 * 60_000L

    /** [allowed] faux = l'horloge a reculé au-delà de la tolérance : aucun crédit. [highWaterMs] = nouveau plus récent instant vu. */
    data class Check(val allowed: Boolean, val highWaterMs: Long)

    fun check(nowMs: Long, highWaterMs: Long): Check =
        if (nowMs < highWaterMs - TOLERANCE_MS) Check(false, highWaterMs) else Check(true, maxOf(nowMs, highWaterMs))

    /** Donnée datée dans le futur (au-delà de la tolérance) : à ignorer. */
    fun isFuture(atMs: Long, nowMs: Long): Boolean = atMs > nowMs + TOLERANCE_MS
}
