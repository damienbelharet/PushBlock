package com.pushblock.app.block

/** Un choix du défi libre : [pushUps] pompes pour [minutes] minutes gagnées. */
data class FreeOption(val pushUps: Int, val minutes: Int)

/**
 * Barème et plafond du défi libre (logique pure). Le gain est plafonné à 30 min par jour ; le compteur de minutes déjà
 * gagnées vit dans UsageTimer et repart de zéro au VRAI minuit (même règle anti-horloge que les cumuls).
 */
object FreeChallenge {
    val OPTIONS = listOf(FreeOption(10, 5), FreeOption(20, 12), FreeOption(30, 20))
    /** « Séries » : 3 séries de 10 pompes, 20 minutes de récompense à la fin (même plafond journalier que le défi libre). */
    const val SERIES_SETS = 3
    const val SERIES_PUSHUPS = 10
    const val SERIES_REWARD_MIN = 20
    const val DAILY_CAP_MS = 30 * 60_000L

    /** Temps qu'il reste à gagner aujourd'hui (ms). */
    fun remainingMs(earnedTodayMs: Long): Long = (DAILY_CAP_MS - earnedTodayMs).coerceAtLeast(0L)

    /** Gain réel d'un choix : le barème, réduit s'il dépasse le plafond (0 une fois le plafond atteint). */
    fun gainMs(option: FreeOption, earnedTodayMs: Long): Long = minOf(option.minutes * 60_000L, remainingMs(earnedTodayMs))

    /** « +12 min », ou « 0 min (plafond atteint) ». */
    fun gainLabel(gainMs: Long): String =
        if (gainMs <= 0L) "${com.pushblock.app.home.HomeLogic.durationLabel(0L)} (plafond atteint)" else "+${com.pushblock.app.home.HomeLogic.durationLabel(gainMs)}"

    /** « Encore 25 min à gagner aujourd'hui » ou « Plafond atteint pour aujourd'hui ». */
    fun remainingLabel(earnedTodayMs: Long): String {
        val r = remainingMs(earnedTodayMs)
        return if (r <= 0L) "Plafond atteint pour aujourd'hui" else "Encore ${com.pushblock.app.home.HomeLogic.durationLabel(r)} à gagner aujourd'hui"
    }
}
