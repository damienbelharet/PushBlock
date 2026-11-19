package com.pushblock.app.progress

import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ProgressSourcesTest {
    private val today = LocalDate.of(2026, 10, 30).toEpochDay()
    private val h = 3_600_000L
    private val ig = "com.instagram.android"
    private fun ms(day: Long, hour: Int) = day * 86_400_000L + hour * h

    @Test fun app_uses_its_own_frozen_limit_and_hours() {
        val d = DayStats(
            perApp = mapOf(ig to 40 * 60_000L), screenHours = mapOf(9 to h), appHours = mapOf(ig to mapOf(9 to 40 * 60_000L)),
            frozen = FrozenDay(3 * h, mapOf(ig to 30 * 60_000L), 150, false),
        )
        val src = AppSource(StatsData(mapOf(today - 1 to d)), ig, "Instagram", today, 120 * 60_000L)
        assertEquals(30 * 60_000L, src.goal(today - 1)) // limite figée, pas l'actuelle (2 h)
        assertEquals(120 * 60_000L, src.goal(today))
        assertEquals(40 * 60_000L, src.hours(today - 1)!![9])
        val m = ProgressModel.build(src, Span.WEEK, 0, today)
        assertFalse(m.bars[5].reached) // 40 min > 30 min figées
        assertEquals("Limite dépassée de 10 min.", src.dayPhrase(40 * 60_000L, 30 * 60_000L, false, true, true))
    }

    @Test fun app_without_activity_on_a_tracked_day_has_zero_hours() {
        val d = DayStats(perApp = mapOf("autre" to 1_000L), screenHours = mapOf(9 to h))
        val src = AppSource(StatsData(mapOf(today to d)), ig, "Instagram", today, h)
        assertEquals(0L, src.hours(today)!!.sum())
        assertNull(AppSource(StatsData(mapOf(today to DayStats(perApp = mapOf("autre" to 1L)))), ig, "I", today, h).hours(today))
    }

    @Test fun pushups_seal_today_as_soon_as_the_goal_is_reached() {
        val stats = StatsData(mapOf(
            today - 1 to DayStats(pushUps = 120, frozen = FrozenDay(h, emptyMap(), 100, true)), // objectif figé 100 : atteint
            today to DayStats(pushUps = 150),
        ))
        val src = PushUpsSource(stats, today, 150, java.time.ZoneId.systemDefault())
        val m = ProgressModel.build(src, Span.WEEK, 0, today)
        assertTrue(m.bars[5].reached) // veille : 120 ≥ 100 figé (même si l'objectif actuel est 150)
        assertTrue(m.bars[6].reached) // aujourd'hui : 150 ≥ 150, sceau immédiat
        assertEquals("Tu as atteint ton objectif 2 jours sur 2, pour un total de 270 pompes.", m.coaching)
        assertEquals("Objectif atteint 2 jours", ProgressModel.build(src, Span.MONTH, 0, today).rows.first().subtitle)
    }

    @Test fun pushups_axis_is_exact_with_goal_label() {
        val stats = StatsData(mapOf(today - 1 to DayStats(pushUps = 300, frozen = FrozenDay(h, emptyMap(), 150, true)), today to DayStats(pushUps = 40)))
        val m = ProgressModel.build(PushUpsSource(stats, today, 150, java.time.ZoneId.systemDefault()), Span.WEEK, 0, today)
        assertEquals(300L, m.axisMax)
        assertEquals(listOf("300", "200", "100", "0"), m.axisLabels.filter { !it.goal }.map { it.text })
        assertEquals("150", m.axisLabels.first { it.goal }.text)
    }

    @Test fun pushups_hours_come_from_challenge_timestamps() {
        val log = listOf(ChallengeEntry(ms(today, 8) + 60_000L, 10), ChallengeEntry(ms(today, 8) + 120_000L, 5), ChallengeEntry(ms(today, 19), 20))
        val src = PushUpsSource(StatsData(mapOf(today to DayStats(pushUps = 35, challengeLog = log))), today, 150, ZoneOffset.UTC)
        val hours = src.hours(today)!!
        assertEquals(15L, hours[8]); assertEquals(20L, hours[19]); assertEquals(35L, hours.sum())
        assertNull(PushUpsSource(StatsData(mapOf(today to DayStats(pushUps = 35))), today, 150, java.time.ZoneId.systemDefault()).hours(today)) // avant le journal : pas de détail horaire
    }

    @Test fun streak_is_binary_and_counts_validated_days() {
        val ok = FrozenDay(h, emptyMap(), 150, true)
        val ko = FrozenDay(h, emptyMap(), 150, false)
        val stats = StatsData(mapOf(
            today - 4 to DayStats(pushUps = 1, frozen = ok), today - 3 to DayStats(frozen = ko), today - 2 to DayStats(frozen = ok),
            today - 1 to DayStats(frozen = ok), today to DayStats(),
        ))
        val src = StreakSource(stats, today, emptyMap(), blockedNow = false, current = 4, record = 5)
        val m = ProgressModel.build(src, Span.WEEK, 0, today)
        assertTrue(m.binary)
        assertTrue(m.axisLabels.isEmpty())
        assertNull(m.goal)
        assertEquals(listOf(false, false, true, false, true, true, true), m.bars.map { it.reached })
        // 5 jours avec données (today-4 .. today) : 4 validés
        assertEquals(listOf("4"), m.bigParts.map { it.text })
        assertEquals(" sur 5 jours", m.unitText)
        assertEquals("Tu as validé 4 jours sur 5. Série actuelle : 4 jours, record : 5 jours.", m.coaching)
        assertEquals("Jours validés", ProgressModel.build(src, Span.MONTH, 0, today).listHeader)
        assertNull(ProgressModel.build(src, Span.MONTH, 0, today).rows.first().subtitle)
    }

    @Test fun streak_today_is_not_validated_while_an_app_is_blocked() {
        val src = StreakSource(StatsData(mapOf(today to DayStats())), today, emptyMap(), blockedNow = true, current = 0, record = 3)
        assertEquals(0L, src.value(today))
        assertEquals("Une limite est atteinte aujourd'hui : ta série est interrompue. Record : 3 jours.", src.dayPhrase(0, 1, true, true, false))
    }

    @Test fun streak_quarter_counts_validated_days_per_week() {
        val ok = FrozenDay(h, emptyMap(), 150, true)
        val stats = StatsData((today - 20..today - 1).associateWith { DayStats(frozen = ok) } + (today to DayStats()))
        val m = ProgressModel.build(StreakSource(stats, today, emptyMap(), false, 21, 21), Span.QUARTER, 0, today)
        assertFalse(m.binary)
        assertEquals(7L, m.bars.filter { it.present }.maxOf { it.value })
    }
}
