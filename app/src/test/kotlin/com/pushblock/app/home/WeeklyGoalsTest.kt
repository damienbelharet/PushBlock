package com.pushblock.app.home

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import com.pushblock.app.usage.UsageTimer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyGoalsTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val limits = mapOf(ig to 15 * min)

    // 2026-10-26 est un lundi.
    private val monday = LocalDate.of(2026, 10, 26).toEpochDay()

    private fun stats(vararg d: Pair<Long, DayStats>) = StatsData(mapOf(*d))
    private fun ok(used: Long = 5 * min) = DayStats(usageMs = used, perApp = mapOf(ig to used))

    // --- calendrier ---

    @Test fun mondayOfIsAlwaysAMondayAndNeverAfterTheDay() {
        for (d in monday - 20..monday + 20) {
            val m = WeeklyGoals.mondayOf(d)
            assertEquals(DayOfWeek.MONDAY, LocalDate.ofEpochDay(m).dayOfWeek)
            assertTrue(m <= d && d - m <= 6)
        }
        assertEquals(monday, WeeklyGoals.mondayOf(monday))
        assertEquals(monday, WeeklyGoals.mondayOf(monday + 6))
        assertEquals(monday + 7, WeeklyGoals.mondayOf(monday + 7))
    }

    @Test fun weekStartOnlyMovesForward() {
        assertEquals(monday, WeeklyGoals.nextWeekStart(Long.MIN_VALUE, monday + 3))
        assertEquals(monday, WeeklyGoals.nextWeekStart(monday, monday + 6)) // dimanche : même semaine
        assertEquals(monday + 7, WeeklyGoals.nextWeekStart(monday, monday + 7)) // lundi suivant
        assertEquals(monday + 7, WeeklyGoals.nextWeekStart(monday + 7, monday + 2)) // horloge reculée : pas de retour
    }

    // --- objectif « sous tes limites » ---

    @Test fun daysUnderLimitsMarksSuccessfulDaysOnly() {
        val s = stats(monday to ok(), monday + 1 to ok(), monday + 2 to DayStats(challenges = 1, pushUps = 10), monday + 3 to ok())
        val days = WeeklyGoals.underLimitsDays(s, monday, monday + 3, limits, blockedNow = false)
        assertEquals(listOf(true, true, false, true, false, false, false), days)
    }

    @Test fun todayFailsWhenAnAppIsBlocked() {
        val s = stats(monday to ok())
        val days = WeeklyGoals.underLimitsDays(s, monday, monday + 1, limits, blockedNow = true)
        assertEquals(listOf(true, false, false, false, false, false, false), days)
    }

    @Test fun daysBeforeTheFirstStatAreNotCounted() {
        val s = stats(monday + 2 to ok())
        val days = WeeklyGoals.underLimitsDays(s, monday, monday + 3, limits, blockedNow = false)
        assertEquals(listOf(false, false, true, true, false, false, false), days)
    }

    @Test fun sevenSuccessfulDaysReachTheGoal() {
        val s = stats(monday to ok())
        val goals = WeeklyGoals.compute(s, monday, monday + 6, limits, blockedNow = false)
        val g = goals.single { it.kind == GoalKind.DAYS_UNDER_LIMITS }
        assertEquals(7, g.done)
        assertTrue(g.reached)
        assertNull(g.subtitle)
    }

    @Test fun subtitleCountsWhatIsLeft() {
        val s = stats(monday to ok())
        val g = WeeklyGoals.compute(s, monday, monday + 3, limits, false).single { it.kind == GoalKind.DAYS_UNDER_LIMITS }
        assertEquals(4, g.done)
        assertEquals("Encore 3 jours", g.subtitle)
        assertEquals("7 jours sous tes limites", g.title)
    }

    // --- sans joker ---

    @Test fun daysWithoutJokerStopAtTheLastJoker() {
        val s = stats(monday to ok(), monday + 1 to DayStats(emergencies = 1), monday + 2 to ok())
        assertEquals(2, WeeklyGoals.daysWithoutJoker(s, monday, monday + 3)) // jours 3 et 2 ; le 1 casse
        assertEquals(0, WeeklyGoals.daysWithoutJoker(s, monday, monday + 1))
    }

    @Test fun daysWithoutJokerNeverLookBeforeMonday() {
        val s = stats(monday - 3 to ok(), monday - 2 to ok())
        assertEquals(1, WeeklyGoals.daysWithoutJoker(s, monday, monday)) // seulement lundi
    }

    @Test fun noJokerGoalIsReachedAtThreeDays() {
        val s = stats(monday to ok())
        val two = WeeklyGoals.compute(s, monday, monday + 1, limits, false).single { it.kind == GoalKind.DAYS_WITHOUT_JOKER }
        assertEquals(2, two.done); assertFalse(two.reached); assertEquals("1 jour restant", two.subtitle)
        val three = WeeklyGoals.compute(s, monday, monday + 2, limits, false).single { it.kind == GoalKind.DAYS_WITHOUT_JOKER }
        assertTrue(three.reached); assertNull(three.subtitle)
        assertEquals("3 jours sans joker", three.title)
    }

    // --- défis libres ---

    @Test fun freeChallengesStayAtZeroUntilTheyExist() {
        val g = WeeklyGoals.compute(StatsData(), monday, monday + 2, limits, false).single { it.kind == GoalKind.FREE_CHALLENGES }
        assertEquals(0, g.done)
        assertEquals("Encore 3 défis", g.subtitle)
        assertEquals("3 défis libres cette semaine", g.title)
        val full = WeeklyGoals.compute(StatsData(), monday, monday + 2, limits, false, freeChallengesThisWeek = 5).single { it.kind == GoalKind.FREE_CHALLENGES }
        assertEquals(3, full.done); assertTrue(full.reached)
    }

    // --- chiffres de la semaine ---

    @Test fun weekTotalsIgnoreOtherWeeks() {
        val s = stats(
            monday - 1 to DayStats(pushUps = 100), monday to DayStats(pushUps = 10, usageMs = 30 * min),
            monday + 2 to DayStats(pushUps = 20, usageMs = 60 * min), monday + 8 to DayStats(pushUps = 500),
        )
        val t = WeeklyGoals.weekTotals(s, monday, monday + 2)
        assertEquals(30, t.pushUps)
        assertEquals(30 * min, WeeklyGoals.averageUsageMs(s, monday, monday + 2)) // 90 min sur 3 jours
    }

    // --- remise à zéro du lundi, au vrai minuit seulement (via le minuteur) ---

    private val zone = ZoneId.of("Europe/Paris")
    private fun at(day: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private var elapsed = 5_000_000L
    private fun timer() = UsageTimer(zone, elapsedNow = { elapsed })

    @Test fun timerKeepsTheWeekUntilTheNextMondayRealMidnight() {
        val t = timer()
        t.refresh(at(30, 10, 0)) // vendredi 30 octobre
        assertEquals(monday, t.state().weekStart)
        elapsed += (14 * 60 + 5) * min
        t.refresh(at(31, 0, 5)) // samedi : même semaine
        assertEquals(monday, t.state().weekStart)
        elapsed += 48 * 60 * min
        t.refresh(LocalDateTime.of(2026, 11, 2, 0, 5).atZone(zone).toInstant().toEpochMilli()) // lundi 2 novembre
        assertEquals(monday + 7, t.state().weekStart)
    }

    @Test fun changingTheClockByHandDoesNotResetTheWeek() {
        val t = timer()
        t.refresh(at(28, 10, 0)) // mercredi
        assertEquals(monday, t.state().weekStart)
        // On avance l'horloge murale au lundi suivant sans que elapsedRealtime bouge : pas un vrai minuit.
        t.refresh(LocalDateTime.of(2026, 11, 3, 10, 0).atZone(zone).toInstant().toEpochMilli())
        assertEquals(monday, t.state().weekStart)
        // Et revenir en arrière ne la fait pas reculer non plus.
        t.refresh(at(20, 10, 0))
        assertEquals(monday, t.state().weekStart)
    }

    @Test fun weekStartSurvivesSaveAndRestore() {
        val t = timer()
        t.refresh(at(28, 10, 0))
        val snap = t.snapshot()
        assertEquals(monday, snap.weekStart)
        val t2 = timer()
        t2.restore(snap, at(28, 11, 0))
        assertEquals(monday, t2.state().weekStart)
    }

    @Test fun free_challenges_feed_the_weekly_goal() {
        val monday = WeeklyGoals.mondayOf(20_000L)
        val stats = StatsData().addFreeChallenge(monday, 10, 5).addFreeChallenge(monday + 1, 20, 12).addChallenge(monday + 1, 10)
        val week = WeeklyGoals.weekTotals(stats, monday, monday + 2)
        assertEquals(2, week.freeChallenges)
        val goal = WeeklyGoals.compute(stats, monday, monday + 2, emptyMap(), false, week.freeChallenges).first { it.kind == GoalKind.FREE_CHALLENGES }
        assertEquals(2, goal.done)
        assertEquals("Encore 1 défi", goal.subtitle)
    }

    @Test fun average_screen_time_uses_total_screen_time_and_skips_days_without_data() {
        val monday = WeeklyGoals.mondayOf(20_000L)
        val stats = StatsData()
            .addScreenTime(monday, "a", 2 * 3_600_000L).addScreenTime(monday, "b", 1 * 3_600_000L)
            .addScreenTime(monday + 2, "a", 1 * 3_600_000L)
            .addUsage(monday + 1, "a", 99 * 60_000L) // temps surveillé seulement : ne compte pas dans le temps d'écran
        // Lundi 3 h, mardi sans temps d'écran (ignoré), mercredi 1 h : moyenne 2 h.
        assertEquals(2 * 3_600_000L, WeeklyGoals.averageScreenMs(stats, monday, monday + 2))
        assertEquals(0L, WeeklyGoals.averageScreenMs(StatsData(), monday, monday + 2))
    }
}
