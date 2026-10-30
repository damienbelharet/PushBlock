package com.pushblock.app.settings

import com.pushblock.app.home.HomeLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Objectif quotidien de pompes : durcir (monter) = immédiat, assouplir (baisser) = demain ; badge de l'Accueil. */
class DailyGoalTest {
    private var state = SettingsState(AppSettings())

    @Test fun defaultsAndBounds() {
        assertEquals(50, AppSettings().dailyGoal)
        assertEquals(10..300, AppSettings.DAILY_GOAL_RANGE)
        assertEquals(10, AppSettings.DAILY_GOAL_STEP)
        assertEquals(300, AppSettings(dailyGoal = 999).clamped().dailyGoal)
        assertEquals(10, AppSettings(dailyGoal = 0).clamped().dailyGoal)
    }

    @Test fun raisingTheGoalIsImmediate() {
        val draft = state.requested.copy(dailyGoal = 80)
        val c = state.changes(draft).single()
        assertEquals("Objectif quotidien", c.label)
        assertTrue(c.immediate)
        state = state.request(draft)
        assertEquals(80, state.active.dailyGoal)
        assertNull(state.pendingFor("Objectif quotidien"))
    }

    @Test fun loweringTheGoalWaitsForTomorrow() {
        val draft = state.requested.copy(dailyGoal = 30)
        assertFalse(state.changes(draft).single().immediate)
        state = state.request(draft)
        assertEquals(50, state.active.dailyGoal) // inchangé aujourd'hui
        assertEquals(30, state.requested.dailyGoal)
        assertEquals("50 → 30 demain", state.pendingFor("Objectif quotidien")!!.text())
        assertEquals(30, state.applyMidnight().active.dailyGoal)
    }

    @Test fun cancellingAPendingLoweringRestoresTheActiveGoal() {
        state = state.request(state.requested.copy(dailyGoal = 30))
        val cancelled = state.cancelPendingIn(state.requested)
        assertEquals(50, cancelled.dailyGoal)
        state = state.request(cancelled)
        assertTrue(state.pending().isEmpty())
    }

    @Test fun badgeOnlyWhenTodaysPushUpsReachTheGoal() {
        assertFalse(HomeLogic.goalReached(0, 50))
        assertFalse(HomeLogic.goalReached(35, 50))
        assertFalse(HomeLogic.goalReached(49, 50))
        assertTrue(HomeLogic.goalReached(50, 50))
        assertTrue(HomeLogic.goalReached(72, 50))
    }
}

class WeeklyGoalSettingTest {
    @Test fun autoIsDailyTimesSeven() {
        assertEquals(350, AppSettings(dailyGoal = 50).effectiveWeeklyGoal)
        assertEquals(500, AppSettings(dailyGoal = 50, weeklyGoal = 500).effectiveWeeklyGoal)
    }

    @Test fun clampKeepsAutoAndBoundsTheRest() {
        assertEquals(0, AppSettings(weeklyGoal = -3).clamped().weeklyGoal)
        assertEquals(2100, AppSettings(weeklyGoal = 99999).clamped().weeklyGoal)
        assertEquals(10, AppSettings(weeklyGoal = 3).clamped().weeklyGoal)
    }

    @Test fun appliedImmediatelyInBothDirections() {
        val s = SettingsState().request(AppSettings(weeklyGoal = 700)).request(AppSettings(weeklyGoal = 100))
        assertEquals(100, s.active.weeklyGoal)
    }
}
