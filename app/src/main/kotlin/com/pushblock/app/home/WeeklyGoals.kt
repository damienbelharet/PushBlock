package com.pushblock.app.home

import com.pushblock.app.progress.ObjectiveDayState
import com.pushblock.app.progress.WeekObjective
import com.pushblock.app.progress.WeekObjectives
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData

enum class GoalKind { FREE_CHALLENGES, DAYS_UNDER_LIMITS, DAYS_WITHOUT_JOKER }

/**
 * Un objectif de la semaine tel que l'Accueil l'affiche. [days] : une case par jour de la semaine (objectif « sous tes limites », vrai =
 * validé) ; [objective] : le détail de cet objectif (états, causes, textes), seule source de son sous-titre et de sa phrase.
 */
data class WeeklyGoal(val kind: GoalKind, val done: Int, val target: Int, val days: List<Boolean> = emptyList(), val objective: WeekObjective? = null) {
    val reached: Boolean get() = done >= target
    val remaining: Int get() = (target - done).coerceAtLeast(0)

    val title: String get() = when (kind) {
        GoalKind.FREE_CHALLENGES -> "$target défis libres cette semaine"
        GoalKind.DAYS_UNDER_LIMITS -> "$target jours sous tes limites"
        GoalKind.DAYS_WITHOUT_JOKER -> "$target jours sans joker"
    }

    /** Sous-texte ; null une fois l'objectif atteint (« Atteint » pour « sous tes limites », qui a son état propre). */
    val subtitle: String? get() = if (kind == GoalKind.DAYS_UNDER_LIMITS && objective != null) objective.subtitle else if (reached) null else when (kind) {
        GoalKind.FREE_CHALLENGES -> "Encore $remaining ${if (remaining > 1) "défis" else "défi"}"
        GoalKind.DAYS_UNDER_LIMITS -> "Encore $remaining ${if (remaining > 1) "jours" else "jour"}"
        GoalKind.DAYS_WITHOUT_JOKER -> "$remaining ${if (remaining > 1) "jours restants" else "jour restant"}"
    }
}

/**
 * Objectifs de la semaine (lundi -> dimanche) et chiffres de la semaine : logique pure, jours en epoch day.
 *
 * Le lundi de départ ([nextWeekStart]) n'avance qu'au VRAI minuit : le minuteur l'appelle dans la même branche que la
 * remise à zéro des cumuls, donc une horloge modifiée à la main ne remet jamais la semaine à zéro (et ne la fait jamais reculer).
 */
object WeeklyGoals {
    const val FREE_CHALLENGES_TARGET = 3
    const val DAYS_UNDER_LIMITS_TARGET = 7
    const val DAYS_WITHOUT_JOKER_TARGET = 3

    /** Lundi de la semaine qui contient [day] (le 1er janvier 1970, jour 0, était un jeudi). */
    fun mondayOf(day: Long): Long = day - Math.floorMod(day + 3, 7L)

    /** Lundi de départ après un vrai changement de jour vers [today] : n'avance jamais en arrière. [current] MIN_VALUE = inconnu. */
    fun nextWeekStart(current: Long, today: Long): Long =
        if (current == Long.MIN_VALUE) mondayOf(today) else maxOf(current, mondayOf(today))

    /** Jours écoulés de la semaine [weekStart] jusqu'à [today] inclus (au plus 7 ; vide si l'horloge est en retard). */
    fun elapsedDays(weekStart: Long, today: Long): LongRange = weekStart..minOf(today, weekStart + 6)

    /**
     * Les trois objectifs. [freeChallengesThisWeek] : défis libres de la semaine (0 tant que le défi libre n'existe pas, UI-3).
     * « Sous tes limites » : voir [WeekObjectives.build] (même règle de jour que la série ; aujourd'hui jamais validé avant minuit ;
     * un jour sans données n'est jamais un jour raté ; le lundi, la semaine finie).
     */
    fun compute(
        stats: StatsData, weekStart: Long, today: Long, thresholdsMs: Map<String, Long>, blockedNow: Boolean,
        freeChallengesThisWeek: Int = 0,
    ): List<WeeklyGoal> {
        val objective = WeekObjectives.build(stats, weekStart, today, thresholdsMs, blockedNow)
        val days = objective.days.map { it.state == ObjectiveDayState.VALID }
        return listOf(
            WeeklyGoal(GoalKind.FREE_CHALLENGES, freeChallengesThisWeek.coerceIn(0, FREE_CHALLENGES_TARGET), FREE_CHALLENGES_TARGET),
            WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, objective.validatedCount, DAYS_UNDER_LIMITS_TARGET, days, objective),
            WeeklyGoal(GoalKind.DAYS_WITHOUT_JOKER, daysWithoutJoker(stats, weekStart, today).coerceAtMost(DAYS_WITHOUT_JOKER_TARGET), DAYS_WITHOUT_JOKER_TARGET),
        )
    }

    /** Jours d'affilée sans joker jusqu'à aujourd'hui (ou jusqu'à la fin de la semaine), sans remonter avant le lundi ni la première statistique. */
    fun daysWithoutJoker(stats: StatsData, weekStart: Long, today: Long): Int {
        val first = maxOf(weekStart, stats.days.keys.minOrNull() ?: today)
        var n = 0
        var day = minOf(today, weekStart + 6)
        while (day >= first && (stats.days[day]?.emergencies ?: 0) == 0) {
            n++
            day--
        }
        return n
    }

    /** Cumul des statistiques de la semaine en cours (lundi -> aujourd'hui). */
    fun weekTotals(stats: StatsData, weekStart: Long, today: Long): DayStats =
        elapsedDays(weekStart, today).fold(DayStats()) { acc, d -> acc + stats.today(d) }

    /** Temps moyen par jour sur les jours écoulés de la semaine (aujourd'hui compris) ; 0 si la semaine n'a pas commencé. */
    fun averageUsageMs(stats: StatsData, weekStart: Long, today: Long): Long {
        val n = elapsedDays(weekStart, today).count()
        return if (n == 0) 0L else weekTotals(stats, weekStart, today).usageMs / n
    }

    /**
     * Temps d'écran TOTAL moyen par jour sur les jours écoulés de la semaine qui ont des données de temps d'écran (les jours
     * d'avant ce suivi, à 0, sont ignorés comme dans Progrès) ; 0 s'il n'y en a aucun.
     */
    fun averageScreenMs(stats: StatsData, weekStart: Long, today: Long): Long {
        val days = elapsedDays(weekStart, today).map { stats.today(it).screenMs }.filter { it > 0L }
        return if (days.isEmpty()) 0L else days.sum() / days.size
    }
}
