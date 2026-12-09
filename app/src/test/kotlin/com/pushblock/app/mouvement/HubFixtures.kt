package com.pushblock.app.mouvement

import com.pushblock.app.progress.MetricInputs
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import java.time.LocalDate

/** Données du hub Progrès pour les tests et captures de la phase 4 : 7 jours, une appli surveillée, des jours sous et au-dessus de la limite, des pompes. */
object HubFixtures {
    const val PKG = "com.instagram.android"
    private const val MIN = 60_000L
    /** Date FIXE (mercredi 18/11/2026, celle des captures de la phase 4) : mêmes données et mêmes captures quel que soit le jour d'exécution. */
    val today: Long = LocalDate.of(2026, 11, 18).toEpochDay()

    /** Temps d'écran de chaque jour (min), du plus ancien à aujourd'hui. */
    val screenMinutes = listOf(45, 90, 200, 60, 150, 30, 118)

    fun inputs(todayMinutes: Int = screenMinutes.last(), todayPushUps: Int = 37, appMinutesToday: Int = 45): MetricInputs {
        val days = screenMinutes.mapIndexed { i, m ->
            val day = today - 6 + i
            val isToday = i == screenMinutes.lastIndex
            val ms = (if (isToday) todayMinutes else m) * MIN
            val app = (if (isToday) appMinutesToday else minOf(m, 70)) * MIN
            day to DayStats(
                usageMs = app, pushUps = if (isToday) todayPushUps else 20 + 7 * i, perApp = mapOf(PKG to app), screenPerApp = mapOf(PKG to ms),
                frozen = if (isToday) null else FrozenDay(180 * MIN, mapOf(PKG to 60 * MIN), 50, m <= 150),
            )
        }
        return MetricInputs(StatsData(days.toMap()), today, 180 * MIN, 50, mapOf(PKG to 60 * MIN), false, 3, java.time.ZoneId.systemDefault())
    }
}
