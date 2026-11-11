package com.pushblock.app.progress

/**
 * Axe Y à pas ROND (Mouvement phase 4b, défaut 3) : l'axe a 3 intervalles égaux (4 graduations : 0, 1 pas, 2 pas, 3 pas) et le pas est le plus petit pas rond
 * qui couvre la plus grande valeur. Vue J : 0 / 20 / 40 / 60 min (et non 0 / 18 / 37 / 56). Fonctions pures.
 */
object NiceAxis {
    private const val SEC = 1_000L
    private const val MIN = 60_000L
    private const val H = 3_600_000L

    /** Pas ronds d'une durée (ms) : 5 s à 30 min, puis 1 h, 1 h 30, 2 h, 3 h… */
    private val DURATION_STEPS = listOf(
        5 * SEC, 10 * SEC, 15 * SEC, 20 * SEC, 30 * SEC,
        MIN, 2 * MIN, 5 * MIN, 10 * MIN, 15 * MIN, 20 * MIN, 30 * MIN,
        H, 90 * MIN, 2 * H, 3 * H, 4 * H, 6 * H, 8 * H, 12 * H, 24 * H,
    )

    /** Maximum de l'axe d'une durée : 3 pas ronds, le premier assez grand pour [dataMax]. */
    fun durationMax(dataMax: Long): Long = 3L * (DURATION_STEPS.firstOrNull { 3L * it >= dataMax } ?: (((dataMax / 3L) / H + 1) * H))

    /** Pas ronds d'un nombre : 1 à 5, puis 10, 20, 25, 30, 40, 50 × 10^k (0 / 25 / 50 / 75, 0 / 50 / 100 / 150). */
    private fun countSteps(): Sequence<Long> = sequence {
        listOf(1L, 2L, 3L, 4L, 5L).forEach { yield(it) }
        var p = 10L
        while (p < 1_000_000_000L) {
            listOf(10L, 20L, 25L, 30L, 40L, 50L).forEach { yield(it * p / 10L) }
            p *= 10L
        }
    }

    /** Maximum de l'axe d'un nombre (pompes, jours validés) : 3 pas ronds. */
    fun countMax(dataMax: Long): Long = 3L * (countSteps().firstOrNull { 3L * it >= dataMax } ?: dataMax)
}
