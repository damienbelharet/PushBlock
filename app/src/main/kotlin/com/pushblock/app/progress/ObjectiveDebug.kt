package com.pushblock.app.progress

import com.pushblock.app.BuildConfig
import com.pushblock.app.home.DayFailure
import com.pushblock.app.home.GoalKind
import com.pushblock.app.home.WeeklyGoal
import com.pushblock.app.home.WeeklyGoals
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Scénarios factices de « 7 jours sous tes limites » pour voir tous les états sans attendre la semaine (debug uniquement : sans effet si
 * `!BuildConfig.DEBUG`, en mémoire, ne touche jamais les statistiques). Les jours sont ceux de la vraie semaine en cours (vrais libellés).
 */
enum class ObjectiveScenario(val label: String) {
    IN_PROGRESS("En cours (jeudi)"),
    LATE_START("En cours, 2 jours sans données (jeudi)"),
    MISSED_CLOSED_DAY("Manqué : mardi raté, plusieurs raisons"),
    MISSED_TODAY("Manqué : aujourd'hui (mercredi) raté"),
    REACHED_MONDAY("Lundi : semaine finie, atteinte"),
    MISSED_MONDAY("Lundi : semaine finie, manquée"),
    NOT_ENOUGH_DATA_MONDAY("Lundi : semaine finie, pas assez de données"),
    /** Q38 (phase 4b) : mardi sans surveillance, mercredi coupure de plus de 15 min avec d'autres causes. */
    NOT_MONITORED("Manqué : PushBlock désactivé (jeudi)"),
}

object ObjectiveDebug {
    /** null = vraies données. */
    val scenario = MutableStateFlow<ObjectiveScenario?>(null)

    fun next() {
        val all = listOf<ObjectiveScenario?>(null) + ObjectiveScenario.entries
        scenario.value = all[(all.indexOf(scenario.value) + 1) % all.size]
    }

    /** Remplace l'objectif « sous tes limites » de [goals] par celui du scénario actif (debug seulement). */
    fun apply(goals: List<WeeklyGoal>, realToday: Long, sc: ObjectiveScenario?): List<WeeklyGoal> {
        if (!BuildConfig.DEBUG || sc == null) return goals
        val o = objective(sc, WeeklyGoals.mondayOf(realToday))
        return goals.map { if (it.kind == GoalKind.DAYS_UNDER_LIMITS) WeeklyGoal(it.kind, o.validatedCount, it.target, o) else it }
    }

    fun objective(sc: ObjectiveScenario, monday: Long): WeekObjective {
        val ig = "com.instagram.android"
        fun d(i: Int, state: ObjectiveDayState, vararg f: DayFailure, warn: Boolean = false, start: Long = monday) = ObjectiveDay(start + i, state, f.toList(), warn)
        val v = ObjectiveDayState.VALID; val t = ObjectiveDayState.TODAY; val fu = ObjectiveDayState.FUTURE; val nd = ObjectiveDayState.NO_DATA; val x = ObjectiveDayState.FAILED
        return when (sc) {
            ObjectiveScenario.IN_PROGRESS -> WeekObjective(monday, monday + 3, listOf(d(0, v), d(1, v), d(2, v), d(3, t, warn = true), d(4, fu), d(5, fu), d(6, fu)), false)
            ObjectiveScenario.LATE_START -> WeekObjective(monday, monday + 3, listOf(d(0, nd), d(1, nd), d(2, v), d(3, t), d(4, fu), d(5, fu), d(6, fu)), false)
            ObjectiveScenario.MISSED_CLOSED_DAY -> WeekObjective(
                monday, monday + 3,
                listOf(d(0, v), d(1, x, DayFailure.AppOverLimit(ig, 27 * 60_000L, 15 * 60_000L), DayFailure.Emergencies(1)), d(2, v), d(3, t), d(4, fu), d(5, fu), d(6, fu)), false,
            )
            ObjectiveScenario.MISSED_TODAY -> WeekObjective(
                monday, monday + 2, listOf(d(0, v), d(1, v), d(2, x, DayFailure.BlockChallenges(2)), d(3, fu), d(4, fu), d(5, fu), d(6, fu)), false,
            )
            ObjectiveScenario.REACHED_MONDAY -> {
                val start = monday - 7
                WeekObjective(start, monday, (0..6).map { d(it, v, start = start) }, true)
            }
            ObjectiveScenario.NOT_ENOUGH_DATA_MONDAY -> {
                val start = monday - 7
                WeekObjective(start, monday, (0..6).map { if (it < 3) d(it, v, start = start) else d(it, nd, start = start) }, true)
            }
            ObjectiveScenario.NOT_MONITORED -> WeekObjective(
                monday, monday + 3,
                listOf(
                    d(0, v), d(1, x, DayFailure.NotMonitored),
                    d(2, x, DayFailure.NotMonitored, DayFailure.AppOverLimit(ig, 27 * 60_000L, 15 * 60_000L), DayFailure.Emergencies(1)),
                    d(3, t), d(4, fu), d(5, fu), d(6, fu),
                ),
                false,
            )
            ObjectiveScenario.MISSED_MONDAY -> {
                val start = monday - 7
                WeekObjective(start, monday, (0..6).map { if (it == 4) d(it, x, DayFailure.Emergencies(2), start = start) else d(it, v, start = start) }, true)
            }
        }
    }
}
