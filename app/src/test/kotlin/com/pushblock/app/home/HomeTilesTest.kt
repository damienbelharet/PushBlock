package com.pushblock.app.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTilesTest {
    private val min = 60_000L
    private val level = LevelProgress(level = 2, total = 60, from = 50, to = 100)
    private fun row(used: Long, thr: Long = 15 * min, blocked: Boolean = false, jokerLeft: Long = 0L) =
        AppRow("a", "Insta", used, thr, blocked, jokerLeftMs = jokerLeft, jokerTotalMs = 5 * min)

    private fun input(
        screen: Long = 60 * min, limit: Long = 180 * min, minute: Int = 12 * 60, apps: List<AppRow> = listOf(row(0)),
        challenges: Int = 0, left: Int = 2, total: Int = 2, weekJokers: Int = 0, reachedToday: Boolean = false, avg: Long = 90 * min,
    ) = HomeTilesInput(screen, limit, minute, apps, challenges, left, total, weekJokers, level, reachedToday, avg)

    @Test fun screenFillIsBudgetLeft() {
        assertEquals(2f / 3, HomeTiles.screenToday(input()).fill, 0.001f)
        assertEquals(0f, HomeTiles.screenToday(input(screen = 200 * min)).fill, 0f)
    }

    @Test fun screenSealOnlyFromTheSealHourAndUnderTheLimit() {
        assertFalse(HomeTiles.screenToday(input(minute = 20 * 60 + 59)).rewarded)
        assertTrue(HomeTiles.screenToday(input(minute = 21 * 60)).rewarded)
        assertFalse(HomeTiles.screenToday(input(minute = 22 * 60, screen = 180 * min)).rewarded)
    }

    @Test fun appToneFollowsRemainingTime() {
        assertEquals(TileTone.GREEN, HomeTiles.blockedApp(input(apps = listOf(row(5 * min)))).tone) // 67 % restant
        assertEquals(TileTone.AMBER, HomeTiles.blockedApp(input(apps = listOf(row(11 * min)))).tone) // 27 % restant
        assertEquals(TileTone.RED, HomeTiles.blockedApp(input(apps = listOf(row(15 * min, blocked = true)))).tone)
    }

    @Test fun appFillIsRemainingShareAndRedIsEmpty() {
        assertEquals(2f / 3, HomeTiles.blockedApp(input(apps = listOf(row(5 * min)))).fill, 0.001f)
        assertEquals(0f, HomeTiles.blockedApp(input(apps = listOf(row(15 * min, blocked = true)))).fill, 0f)
    }

    @Test fun appSealNeedsAChallengeAndAnUnblockedApp() {
        assertFalse(HomeTiles.blockedApp(input(challenges = 0)).rewarded)
        assertTrue(HomeTiles.blockedApp(input(challenges = 1)).rewarded)
        assertFalse(HomeTiles.blockedApp(input(challenges = 1, apps = listOf(row(15 * min, blocked = true)))).rewarded)
        assertFalse(HomeTiles.blockedApp(input(challenges = 1, apps = listOf(row(15 * min, blocked = true, jokerLeft = 3 * min)))).rewarded)
    }

    @Test fun appWithoutAppsIsNoData() = assertTrue(HomeTiles.blockedApp(input(apps = emptyList())).noData)

    @Test fun jokersGrayAtZeroColoredOtherwise() {
        assertEquals(TileTone.GRAY, HomeTiles.jokers(input(left = 0)).tone)
        assertEquals(TileTone.BLUE, HomeTiles.jokers(input(left = 1)).tone)
        assertEquals(0.5f, HomeTiles.jokers(input(left = 1)).fill, 0f)
    }

    @Test fun jokersSealWhenNoneUsedThisWeek() {
        assertTrue(HomeTiles.jokers(input(weekJokers = 0)).rewarded)
        assertFalse(HomeTiles.jokers(input(left = 1, weekJokers = 1)).rewarded)
    }

    @Test fun levelFillAndSeal() {
        assertEquals(0.2f, HomeTiles.level(input()).fill, 0.001f)
        assertTrue(HomeTiles.level(input(reachedToday = true)).rewarded)
    }

    @Test fun averageScreenComparedToLimit() {
        assertTrue(HomeTiles.averageScreen(input(avg = 120 * min)).rewarded)
        assertFalse(HomeTiles.averageScreen(input(avg = 200 * min)).rewarded)
        assertTrue(HomeTiles.averageScreen(input(avg = 0L)).noData)
    }

    @Test fun challengesTileIsPlainTeal() {
        val t = HomeTiles.challengesToday(input(challenges = 3))
        assertEquals("3", t.value)
        assertEquals(TileTone.TEAL, t.tone)
        assertFalse(t.rewarded)
    }

    @Test fun ringFractionIsCappedAtFull() {
        assertEquals(1f, RingUiState(120, 50, "Pompes").fraction, 0f)
        assertEquals(0f, RingUiState(5, 0, "Pompes").fraction, 0f)
        assertEquals("20 pompes sur 50", RingUiState(20, 50, "Pompes").description)
    }
}
