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

    /** Où va le temps gagné (option A, §17.6) : feuille « Défi libre » et écran de fin. */
    const val DESTINATION = "Ajouté à ta limite d'aujourd'hui"

    /** Sous-titre de « Où mettre ton temps ? » : « +20 min à ajouter à ta limite d'aujourd'hui » (gain réel en attente). */
    fun pickerSubtitle(gainMs: Long): String = "+${com.pushblock.app.home.HomeLogic.durationLabel(gainMs)} à ajouter à ta limite d'aujourd'hui"

    /** Aperçu de la limite du jour d'une appli après le gain : « Limite du jour : 40 min → 1 h ». */
    // La valeur (avant → après) ne se coupe jamais à l'intérieur : espaces insécables autour de la flèche (les durées en ont déjà), elle passe en entier à la
    // ligne si elle ne tient pas ; seule l'espace après « : » peut couper.
    fun limitPreview(dayLimitMs: Long, gainMs: Long): String {
        val nb = com.pushblock.app.home.HomeLogic.NBSP
        return "Limite du jour$nb: ${com.pushblock.app.home.HomeLogic.durationLabel(dayLimitMs)}$nb→$nb${com.pushblock.app.home.HomeLogic.durationLabel(dayLimitMs + gainMs)}"
    }

    /** « Encore 25 min à gagner aujourd'hui » ou « Plafond atteint pour aujourd'hui ». */
    fun remainingLabel(earnedTodayMs: Long): String {
        val r = remainingMs(earnedTodayMs)
        return if (r <= 0L) "Plafond atteint pour aujourd'hui" else "Encore ${com.pushblock.app.home.HomeLogic.durationLabel(r)} à gagner aujourd'hui"
    }
}
