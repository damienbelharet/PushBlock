package com.pushblock.app.home

import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.StatsData
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class HomeLogicTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val tt = "tiktok"
    private val limits = mapOf(ig to 15 * min, tt to 20 * min)

    private fun row(pkg: String, label: String, used: Long, thr: Long, blocked: Boolean = false) =
        AppRow(pkg, label, used, thr, blocked)

    // --- couleur d'usage ---

    @Test fun usageLevelBoundaries() {
        val thr = 100 * min
        assertEquals(UsageLevel.GREEN, HomeLogic.usageLevel(0, thr))
        assertEquals(UsageLevel.GREEN, HomeLogic.usageLevel(69 * min, thr))
        assertEquals(UsageLevel.YELLOW, HomeLogic.usageLevel(70 * min, thr))
        assertEquals(UsageLevel.YELLOW, HomeLogic.usageLevel(89 * min, thr))
        assertEquals(UsageLevel.ORANGE, HomeLogic.usageLevel(90 * min, thr))
        assertEquals(UsageLevel.ORANGE, HomeLogic.usageLevel(99 * min, thr))
        assertEquals(UsageLevel.RED, HomeLogic.usageLevel(100 * min, thr))
        assertEquals(UsageLevel.RED, HomeLogic.usageLevel(130 * min, thr))
    }

    @Test fun blockedRowIsAlwaysRedEvenIfUsageWasReset() {
        assertEquals(UsageLevel.RED, row(ig, "Instagram", 0, 15 * min, blocked = true).level)
        assertEquals(UsageLevel.RED, HomeLogic.usageLevel(0, 0))
    }

    // --- série ---

    private fun stats(vararg d: Pair<Long, DayStats>) = StatsData(mapOf(*d))

    @Test fun streakCountsDaysSinceFirstStatWithoutFailures() {
        val s = stats(
            10L to DayStats(usageMs = 5 * min, perApp = mapOf(ig to 5 * min)),
            12L to DayStats(usageMs = 9 * min, perApp = mapOf(ig to 9 * min)),
        )
        // jours 10, 12, 13 : le jour 9 est avant la première statistique. Phase 4b (§16.3, Q35) : 11, sans ligne ni calendrier
        // (trou d'historique), est SAUTÉ : ni compté ni cassant. Avant : 4 (11 compté comme validé).
        assertEquals(3, HomeLogic.streak(s, 13, limits, blockedNow = false))
    }

    @Test fun streakStopsAtDayWithChallengeOrJoker() {
        val s = stats(
            1L to DayStats(),
            5L to DayStats(challenges = 1, pushUps = 10),
            7L to DayStats(emergencies = 1),
        )
        assertEquals(1, HomeLogic.streak(s, 9, limits, false)) // 9 ; 8 sans ligne = sauté (phase 4b, avant : 2) ; 7 casse
        assertEquals(1, HomeLogic.streak(s, 6, limits, false)) // 6 ; 5 casse
    }

    @Test fun streakStopsWhenAppReachedItsLimit() {
        val s = stats(
            3L to DayStats(usageMs = 15 * min, perApp = mapOf(ig to 15 * min)),
            4L to DayStats(usageMs = 14 * min, perApp = mapOf(ig to 14 * min)),
        )
        assertEquals(2, HomeLogic.streak(s, 5, limits, false)) // 5 et 4 ; 3 a atteint la limite
    }

    @Test fun streakIgnoresAppsNoLongerMonitored() {
        val s = stats(1L to DayStats(usageMs = 90 * min, perApp = mapOf("autre" to 90 * min)))
        assertEquals(2, HomeLogic.streak(s, 3, limits, false)) // 3 et 1 ; 2 sans ligne = sauté (phase 4b, avant : 3)
    }

    @Test fun streakLegacyDayWithoutDetailComparesTotalToSmallestLimit() {
        val s = stats(1L to DayStats(usageMs = 16 * min), 2L to DayStats(usageMs = 14 * min))
        assertEquals(1, HomeLogic.streak(s, 2, limits, false))
    }

    @Test fun streakIsZeroWhileAnAppIsBlocked() {
        assertEquals(0, HomeLogic.streak(StatsData(), 3, limits, blockedNow = true))
    }

    @Test fun streakWithNoStatsIsOneDay() {
        assertEquals(1, HomeLogic.streak(StatsData(), 100, limits, false))
    }

    @Test fun streakLines() {
        assertEquals("4 jours d'affilée sous tes limites.", HomeLogic.streakLine(4))
        assertEquals("1 jour d'affilée sous tes limites.", HomeLogic.streakLine(1))
        assertEquals("Reste sous tes limites pour lancer ta série.", HomeLogic.streakLine(0))
    }

    // --- phrase-résumé ---

    @Test fun summaryClosestAppToItsLimit() {
        val apps = listOf(row(ig, "Instagram", 9 * min, 15 * min), row(tt, "TikTok", 13 * min, 20 * min))
        // Instagram 60 % (vert), TikTok 65 % (vert) : tout est sous contrôle
        assertEquals("Tout est sous contrôle", HomeLogic.summary(apps, 4).title)
        val close = listOf(row(ig, "Instagram", 9 * min, 15 * min), row(tt, "TikTok", 14 * min, 20 * min))
        // TikTok 70 % (jaune) devient l'appli la plus proche
        assertEquals("Plus que 6 min sur TikTok aujourd'hui", HomeLogic.summary(close, 4).title)
    }

    @Test fun summaryRoundsRemainingMinutesUp() {
        val apps = listOf(row(ig, "Instagram", 14 * min + 10_000L, 15 * min))
        assertEquals("Plus que 1 min sur Instagram aujourd'hui", HomeLogic.summary(apps, 0).title)
    }

    @Test fun summaryBlockedApp() {
        val apps = listOf(row(ig, "Instagram", 15 * min, 15 * min, blocked = true), row(tt, "TikTok", 19 * min, 20 * min))
        assertEquals("Instagram bloquée", HomeLogic.summary(apps, 0).title)
        val two = apps + row("yt", "YouTube", 5 * min, 5 * min, blocked = true)
        assertEquals("2 applis bloquées", HomeLogic.summary(two, 0).title)
    }

    @Test fun summaryNoApps() {
        assertEquals("Aucune appli surveillée", HomeLogic.summary(emptyList(), 2).title)
    }

    @Test fun summarySubtitleIsTheStreakLine() {
        assertEquals("4 jours d'affilée sous tes limites.", HomeLogic.summary(listOf(row(ig, "Instagram", 0, 15 * min)), 4).subtitle)
    }

    // --- joker actif ---

    private fun jokerRow(left: Long, total: Long = 5 * min) = AppRow(ig, "Instagram", 15 * min, 15 * min, blocked = true, jokerLeftMs = left, jokerTotalMs = total)

    @Test fun jokerRowIsActiveOnlyWhileBlockedWithTimeLeft() {
        assertTrue(jokerRow(90_000L).jokerActive)
        assertFalse(jokerRow(0L).jokerActive) // joker terminé : retour à « Bloquée »
        assertFalse(AppRow(ig, "Instagram", 0, 15 * min, blocked = false, jokerLeftMs = 5_000L).jokerActive)
        assertFalse(row(ig, "Instagram", 15 * min, 15 * min, blocked = true).jokerActive)
    }

    @Test fun jokerBarEmptiesOverTime() {
        assertEquals(1f, jokerRow(5 * min).jokerFraction, 0.001f)
        assertEquals(0.5f, jokerRow(150_000L).jokerFraction, 0.001f)
        assertEquals(0f, jokerRow(0L).jokerFraction, 0.001f)
        assertEquals(0f, jokerRow(1_000L, total = 0L).jokerFraction, 0.001f)
    }

    @Test fun clockShowsMinutesAndSecondsRoundedUp() {
        assertEquals("5:00", HomeLogic.clock(5 * min))
        assertEquals("1:30", HomeLogic.clock(90_000L))
        assertEquals("0:01", HomeLogic.clock(1L))
        assertEquals("0:00", HomeLogic.clock(0L))
        assertEquals("0:00", HomeLogic.clock(-5L))
    }

    @Test fun summaryDuringJokerThenBlockedAgain() {
        val during = listOf(jokerRow(272_000L), row(tt, "TikTok", 3 * min, 20 * min))
        assertEquals("Joker actif sur Instagram · 4:32", HomeLogic.summary(during, 0).title)
        val ended = listOf(jokerRow(0L), row(tt, "TikTok", 3 * min, 20 * min))
        assertEquals("Instagram bloquée", HomeLogic.summary(ended, 0).title)
    }

    @Test fun summaryPrefersAnotherBlockedAppOverAJoker() {
        val apps = listOf(jokerRow(60_000L), row(tt, "TikTok", 20 * min, 20 * min, blocked = true))
        assertEquals("TikTok bloquée", HomeLogic.summary(apps, 0).title)
    }

    @Test fun streakChipDescriptionAgreesInNumber() {
        assertEquals("Série : 0 jour. Voir le détail", HomeLogic.streakChipDescription(0))
        assertEquals("Série : 1 jour. Voir le détail", HomeLogic.streakChipDescription(1))
        assertEquals("Série : 12 jours. Voir le détail", HomeLogic.streakChipDescription(12))
    }
}
