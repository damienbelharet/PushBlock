package com.pushblock.app.progress

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Vue J de la Série : série en cours ce jour-là et « Ce qui compte » = les conditions de [com.pushblock.app.home.HomeLogic.dayValid]. */
class StreakDayTest {
    private val today = LocalDate.of(2026, 10, 30).toEpochDay()
    private val min = 60_000L
    private val h = 60 * min
    private val ig = "com.instagram.android"
    private val lite = "com.instagram.lite"
    private val limits = mapOf(ig to 2 * h, lite to 15 * min)

    private fun frozen(ok: Boolean) = FrozenDay(3 * h, limits, 150, ok)

    private fun source(vararg days: Pair<Long, DayStats>, blocked: Boolean = false, thresholds: Map<String, Long> = limits) =
        StreakSource(StatsData(mapOf(*days)), today, thresholds, blocked, current = 3, record = 46)

    @Test fun streak_at_counts_validated_days_up_to_that_day_and_is_zero_on_a_failed_day() {
        val src = source(
            today - 4 to DayStats(frozen = frozen(true)), today - 3 to DayStats(frozen = frozen(false)),
            today - 2 to DayStats(frozen = frozen(true)), today - 1 to DayStats(frozen = frozen(true)), today to DayStats(),
        )
        assertEquals(1, src.streakAt(today - 4))
        assertEquals(0, src.streakAt(today - 3)) // jour raté : la série est à 0
        assertEquals(1, src.streakAt(today - 2))
        assertEquals(2, src.streakAt(today - 1))
        assertEquals(3, src.streakAt(today)) // aujourd'hui valide : la série continue
        assertEquals(0, source(today to DayStats(), blocked = true).streakAt(today))
    }

    @Test fun day_headline_is_the_streak_with_small_units_and_the_phrase_gives_the_record() {
        val src = source(today - 1 to DayStats(frozen = frozen(true)), today to DayStats())
        val m = ProgressModel.build(src, Span.DAY, 0, today)
        assertEquals(listOf("2", " jours"), m.bigParts.map { it.text })
        assertEquals(listOf(true, false), m.bigParts.map { it.big })
        assertEquals(" de série", m.unitText)
        assertTrue(m.coaching.endsWith("Record : 46 jours."))
        assertEquals("Tu es sous tes limites aujourd'hui : ta série continue. Record : 46 jours.", m.coaching)
        val failed = ProgressModel.build(source(today - 1 to DayStats(frozen = frozen(false)), today to DayStats()), Span.DAY, 1, today)
        assertEquals(listOf("0", " jour"), failed.bigParts.map { it.text })
        assertEquals("Jour non validé : une limite a été atteinte. Record : 46 jours.", failed.coaching)
    }

    @Test fun conditions_are_the_ones_of_day_valid_with_the_frozen_limits_and_no_screen_total() {
        val d = DayStats(perApp = mapOf(ig to 100 * min, lite to 15 * min), challenges = 1, frozen = FrozenDay(3 * h, limits, 150, false))
        val src = source(today - 1 to d, today to DayStats())
        val c = src.conditions(today - 1)
        assertEquals(listOf("Instagram", "Instagram Lite", "Défis de blocage"), c.map { it.name })
        assertEquals(ConditionState.WARN, c[0].state) // 100 min = 83 % de 2 h : à plus de 80 %, pas dépassé
        assertEquals("1 h 40 min sur 2 h", c[0].status)
        assertEquals(ConditionState.FAIL, c[1].state) // pile à la limite : bloquée
        assertEquals(ConditionState.FAIL, c[2].state)
        assertEquals("1 défi de blocage", c[2].status)
        assertEquals(listOf(ProgressMetricKey.app(ig), ProgressMetricKey.app(lite), ProgressMetricKey.PUSHUPS), c.map { it.metricKey })
        // 80 % pile : OK ; sans défi ni joker : « Aucun »
        val ok = source(today - 1 to DayStats(perApp = mapOf(ig to 96 * min), frozen = frozen(true))).conditions(today - 1)
        assertEquals(ConditionState.OK, ok[0].state)
        assertEquals("Aucun", ok.last().status)
        assertEquals(ConditionState.OK, ok.last().state)
    }

    @Test fun conditions_of_a_closed_day_use_its_frozen_limits_not_the_current_ones() {
        val d = DayStats(perApp = mapOf(ig to 90 * min), frozen = FrozenDay(3 * h, mapOf(ig to 60 * min), 150, false))
        val src = source(today - 1 to d, today to DayStats(), thresholds = mapOf(ig to 4 * h))
        val c = src.conditions(today - 1)
        assertEquals(listOf("Instagram", "Défis de blocage"), c.map { it.name }) // l'appli sans limite figée n'apparaît pas
        assertEquals("1 h 30 min sur 1 h", c[0].status)
        assertEquals(ConditionState.FAIL, c[0].state)
        // aujourd'hui : seuils actuels
        assertEquals("0 min sur 4 h", src.conditions(today)[0].status)
    }

    @Test fun day_view_titles_and_jokers() {
        val d = DayStats(emergencies = 2, frozen = frozen(false))
        val src = source(today - 1 to d, today to DayStats())
        assertEquals("Ce qui a compté", ProgressModel.build(src, Span.DAY, 1, today).conditionsTitle)
        assertEquals("Ce qui compte aujourd'hui", ProgressModel.build(src, Span.DAY, 0, today).conditionsTitle)
        assertEquals("2 jokers utilisés", src.conditions(today - 1).last().status)
        assertTrue(ProgressModel.build(src, Span.WEEK, 0, today).conditions.isEmpty())
    }
}
