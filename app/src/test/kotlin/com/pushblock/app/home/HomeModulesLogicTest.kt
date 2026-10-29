package com.pushblock.app.home

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tuiles de l'Accueil : choix de l'appli la plus proche de sa limite, textes, niveaux, meilleure série. */
class HomeModulesLogicTest {
    private val min = 60_000L
    private fun row(pkg: String, used: Long, thr: Long = 15 * min, blocked: Boolean = false, jokerLeft: Long = 0L) =
        AppRow(pkg, pkg.uppercase(), used, thr, blocked, jokerLeftMs = jokerLeft, jokerTotalMs = 5 * min)

    // --- tuile b : appli la plus proche de sa limite ---

    @Test fun closestAppIsTheHighestShareOfItsOwnLimit() {
        val apps = listOf(row("a", 6 * min, 15 * min), row("b", 14 * min, 30 * min), row("c", 10 * min, 15 * min))
        assertEquals("c", HomeLogic.closestApp(apps)?.pkg) // 67 % contre 40 % et 47 %
    }

    @Test fun closestAppNullWithoutApps() = assertNull(HomeLogic.closestApp(emptyList()))

    @Test fun blockedAppWinsOverAnAppNearItsLimit() {
        val apps = listOf(row("a", 14 * min), row("b", 15 * min, blocked = true))
        assertEquals("b", HomeLogic.closestApp(apps)?.pkg)
    }

    @Test fun tieBetweenBlockedAndJokerPrefersTheOneWithoutJoker() {
        val apps = listOf(row("a", 15 * min, blocked = true, jokerLeft = 3 * min), row("b", 15 * min, blocked = true))
        assertEquals("b", HomeLogic.closestApp(apps)?.pkg)
    }

    @Test fun tieKeepsListOrder() {
        val apps = listOf(row("a", 5 * min), row("b", 5 * min))
        assertEquals("a", HomeLogic.closestApp(apps)?.pkg)
    }

    @Test fun appTileTexts() {
        val t = HomeLogic.appTile(row("ig", 9 * min))
        assertEquals("IG", t.label); assertEquals("6 min", t.value); assertEquals(0.4f, t.gauge, 0.001f)
        val b = HomeLogic.appTile(row("ig", 15 * min, blocked = true))
        assertEquals("Bloquée", b.value); assertEquals(0f, b.gauge, 0f)
        val j = HomeLogic.appTile(row("ig", 15 * min, blocked = true, jokerLeft = 150_000L))
        assertEquals("Joker 2:30", j.value); assertEquals(0.5f, j.gauge, 0.001f)
    }

    // --- textes ---

    @Test fun durationLabels() {
        assertEquals("0 min", HomeLogic.durationLabel(0))
        assertEquals("45 min", HomeLogic.durationLabel(45 * min + 59_000))
        assertEquals("1 h", HomeLogic.durationLabel(60 * min))
        assertEquals("1 h 12", HomeLogic.durationLabel(72 * min))
        assertEquals("2 h 05", HomeLogic.durationLabel(125 * min))
    }

    @Test fun jokersLabels() {
        assertEquals("2 restants", HomeLogic.jokersLabel(2))
        assertEquals("1 restant", HomeLogic.jokersLabel(1))
        assertEquals("0 restant", HomeLogic.jokersLabel(0))
    }

    // --- niveaux ---

    @Test fun levelThresholds() {
        assertEquals(listOf(0, 50, 100, 250, 500, 1000, 1750, 2500), (0..7).map { JourneyLevels.threshold(it) })
    }

    @Test fun levelProgress() {
        val p0 = JourneyLevels.progress(0)
        assertEquals(1, p0.level); assertEquals(0, p0.from); assertEquals(50, p0.to)
        val p = JourneyLevels.progress(370)
        assertEquals(4, p.level); assertEquals(250, p.from); assertEquals(500, p.to); assertEquals(130, p.remaining)
        assertEquals(0.48f, p.fraction, 0.001f)
        assertEquals(2, JourneyLevels.progress(50).level) // le seuil exact atteint passe au niveau suivant
        assertEquals(7, JourneyLevels.progress(1750).level)
    }

    // --- meilleure série ---

    private val ig = "com.instagram.android"
    private val limits = mapOf(ig to 15 * min)
    private fun stats(vararg d: Pair<Long, DayStats>) = StatsData(mapOf(*d))

    @Test fun bestStreakIsTheLongestRun() {
        val s = stats(1L to DayStats(), 4L to DayStats(challenges = 1), 9L to DayStats(emergencies = 1))
        // jours 1-3 (3), 4 raté, 5-8 (4), 9 raté, 10-11 (2)
        assertEquals(4, HomeLogic.bestStreak(s, 11, limits, false))
    }

    @Test fun bestStreakWithoutStatsAndBlocked() {
        assertEquals(1, HomeLogic.bestStreak(StatsData(), 5, limits, false))
        assertEquals(0, HomeLogic.bestStreak(StatsData(), 5, limits, true))
        val s = stats(1L to DayStats())
        assertEquals(2, HomeLogic.bestStreak(s, 3, limits, true)) // 1-2 réussis, aujourd'hui bloqué
    }
}
