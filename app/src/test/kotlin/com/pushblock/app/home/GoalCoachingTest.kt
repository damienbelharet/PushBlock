package com.pushblock.app.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coaching des objectifs : bonne variante selon les données, jamais de texte vide. */
class GoalCoachingTest {
    private val ctx = GoalContext(daysLeft = 4, jokersUsedThisWeek = 0)
    private fun goal(kind: GoalKind, done: Int, target: Int = when (kind) {
        GoalKind.FREE_CHALLENGES -> 3; GoalKind.DAYS_UNDER_LIMITS -> 7; GoalKind.DAYS_WITHOUT_JOKER -> 3
    }) = WeeklyGoal(kind, done, target)

    @Test fun everyKindAndProgressGivesText() {
        for (kind in GoalKind.entries) for (done in 0..7) for (left in 0..6) for (jokers in 0..1) {
            val g = goal(kind, done.coerceAtMost(goal(kind, 0).target))
            val c = GoalContext(left, jokers)
            if (kind == GoalKind.DAYS_UNDER_LIMITS) continue // texte et progression de cet objectif : WeekObjective (WeekObjectiveTest)
            assertTrue(GoalCoaching.coaching(g, c).isNotBlank())
            assertTrue(GoalCoaching.progress(g).isNotBlank())
        }
    }

    @Test fun freeChallengesVariants() {
        assertTrue(GoalCoaching.coaching(goal(GoalKind.FREE_CHALLENGES, 3), ctx).startsWith("Objectif atteint"))
        assertTrue(GoalCoaching.coaching(goal(GoalKind.FREE_CHALLENGES, 0), ctx).contains("défi rapide"))
        assertTrue(GoalCoaching.coaching(goal(GoalKind.FREE_CHALLENGES, 2), ctx).startsWith("Plus qu'un"))
        assertTrue(GoalCoaching.coaching(goal(GoalKind.FREE_CHALLENGES, 1), GoalContext(0, 0)).contains("un défi par jour"))
    }

    @Test fun underLimitsTextComesFromTheWeekObjective() {
        val objective = com.pushblock.app.progress.WeekObjectives.build(com.pushblock.app.stats.StatsData(), 0L, 3L, emptyMap(), false)
        val g = WeeklyGoal(GoalKind.DAYS_UNDER_LIMITS, 0, 7, objective)
        assertEquals(objective.headline, GoalCoaching.coaching(g, ctx))
        assertEquals("", GoalCoaching.progress(g)) // plus de « Ta progression » pour cet objectif
    }

    @Test fun withoutJokerVariants() {
        assertTrue(GoalCoaching.coaching(goal(GoalKind.DAYS_WITHOUT_JOKER, 0), GoalContext(4, 1)).contains("repart de zéro"))
        assertTrue(GoalCoaching.coaching(goal(GoalKind.DAYS_WITHOUT_JOKER, 0), ctx).contains("défi libre"))
        assertTrue(GoalCoaching.coaching(goal(GoalKind.DAYS_WITHOUT_JOKER, 2), ctx).contains("Encore un jour"))
    }

    @Test fun progressSentences() {
        assertEquals("Objectif atteint cette semaine : 3 sur 3 défis libres.", GoalCoaching.progress(goal(GoalKind.FREE_CHALLENGES, 3)))
        assertTrue(GoalCoaching.progress(goal(GoalKind.FREE_CHALLENGES, 0)).startsWith("Tu n'as encore validé aucun défi libre"))
        assertEquals("Tu en es à 1 jour sans joker sur 3. Encore 2 pour atteindre l'objectif.", GoalCoaching.progress(goal(GoalKind.DAYS_WITHOUT_JOKER, 1)))
    }
}
