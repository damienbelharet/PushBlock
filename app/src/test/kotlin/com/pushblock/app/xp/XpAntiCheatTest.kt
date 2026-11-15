package com.pushblock.app.xp

import com.pushblock.app.home.HomeLogic
import com.pushblock.app.progress.ObjectiveStatus
import com.pushblock.app.progress.WeekObjectives
import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import com.pushblock.app.ui.components.PbMessages
import com.pushblock.app.usage.DayLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Limite retenue d'une journée : une seule fonction de vérité, de la série à l'objectif 7 jours. */
class DayLimitsTest {
    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"

    @Test fun effectiveIsTheLowestOfStartAndCurrent() {
        assertEquals(mapOf(ig to 15 * min), DayLimits.effective(mapOf(ig to 15 * min), mapOf(ig to 120 * min))) // relevée en journée : ignorée
        assertEquals(mapOf(ig to 10 * min), DayLimits.effective(mapOf(ig to 15 * min), mapOf(ig to 10 * min))) // abaissée : prise en compte
        assertEquals(mapOf(ig to 15 * min), DayLimits.effective(mapOf(ig to 15 * min), mapOf(ig to 15 * min)))
    }

    @Test fun anAppRemovedDuringTheDayKeepsItsStartLimitAndANewOneItsCurrentLimit() {
        val e = DayLimits.effective(mapOf(ig to 15 * min), mapOf(tt to 40 * min))
        assertEquals(mapOf(ig to 15 * min, tt to 40 * min), e)
    }

    @Test fun encodingRoundTrips() {
        val m = mapOf(ig to 15 * min, tt to 30 * min)
        assertEquals(m, DayLimits.decode(DayLimits.encode(m)))
        assertTrue(DayLimits.decode("").isEmpty())
    }

    // Le trou connu : relever une limite en journée annulait un échec. Mêmes entrées que l'Accueil, la série, l'objectif 7 jours et l'XP.
    private val today = 200L
    private val usedOver = DayStats(usageMs = 20 * min, perApp = mapOf(ig to 20 * min))

    @Test fun raisingALimitMidDayDoesNotCancelTheFailureInTheStreak() {
        val start = mapOf(ig to 15 * min)
        val raised = mapOf(ig to 120 * min)
        val stats = StatsData(mapOf(today to usedOver))
        // avec la limite relevée seule : jour « bon » (le trou) ; avec la limite retenue : jour raté, série à 0
        assertEquals(1, HomeLogic.streak(stats, today, raised, blockedNow = false))
        assertEquals(0, HomeLogic.streak(stats, today, DayLimits.effective(start, raised), blockedNow = false))
    }

    @Test fun raisingALimitMidDayDoesNotCancelTheFailureInTheWeekObjective() {
        val monday = 4L + 7 * 28
        val start = mapOf(ig to 15 * min)
        val raised = mapOf(ig to 120 * min)
        val stats = StatsData(mapOf(monday to usedOver))
        assertEquals(ObjectiveStatus.IN_PROGRESS, WeekObjectives.build(stats, monday, monday + 1, raised, false).status)
        assertEquals(ObjectiveStatus.MISSED, WeekObjectives.build(stats, monday, monday + 1, DayLimits.effective(start, raised), false).status)
    }

    @Test fun theDayValidityRuleUsesTheEffectiveLimit() {
        val start = mapOf(ig to 15 * min)
        val raised = mapOf(ig to 120 * min)
        assertTrue(HomeLogic.dayValid(usedOver, raised))
        assertFalse(HomeLogic.dayValid(usedOver, DayLimits.effective(start, raised)))
    }

    @Test fun closingTheDayWithTheEffectiveLimitKeepsTheFailureInTheFrozenDay() {
        val start = mapOf(ig to 15 * min)
        val raised = mapOf(ig to 120 * min)
        val stats = StatsData(mapOf(today - 1 to usedOver))
        fun frozenWith(limits: Map<String, Long>) =
            stats.freezeBefore(today, 0, limits, 50, setOf(ig), HomeLogic::dayValid).days.getValue(today - 1).frozen!!
        assertTrue(frozenWith(raised).validated) // l'ancien comportement : l'échec disparaissait
        assertFalse(frozenWith(DayLimits.effective(start, raised)).validated)
        assertEquals(mapOf(ig to 15 * min), frozenWith(DayLimits.effective(start, raised)).appLimits)
        assertTrue(frozenWith(DayLimits.effective(start, raised)).hasEligibleApp)
    }

    @Test fun loweringALimitMidDayAppliesImmediately() {
        val s = DayLimits.effective(mapOf(ig to 60 * min), mapOf(ig to 10 * min))
        assertFalse(HomeLogic.dayValid(usedOver, s))
    }
}

class XpClockTest {
    private val tol = XpClock.TOLERANCE_MS

    @Test fun toleranceIsTenMinutes() {
        assertEquals(10 * 60_000L, tol)
    }

    @Test fun aNormalClockIsAllowedAndAdvancesTheHighWater() {
        assertEquals(XpClock.Check(true, 5_000), XpClock.check(5_000, 1_000))
        assertEquals(XpClock.Check(true, 1_000), XpClock.check(1_000, 1_000))
    }

    @Test fun aSmallStepBackIsTolerated() {
        val hw = 100 * 60_000L
        assertEquals(XpClock.Check(true, hw), XpClock.check(hw - tol, hw)) // exactement la tolérance
        assertEquals(XpClock.Check(true, hw), XpClock.check(hw - 60_000L, hw))
    }

    @Test fun aClearStepBackRefusesEveryCredit() {
        val hw = 100 * 60_000L
        assertEquals(XpClock.Check(false, hw), XpClock.check(hw - tol - 1, hw))
        assertEquals(XpClock.Check(false, hw), XpClock.check(hw - 24 * 3_600_000L, hw))
    }

    @Test fun creditsResumeOnceTheClockCatchesUp() {
        val hw = 100 * 60_000L
        assertFalse(XpClock.check(hw - 3_600_000L, hw).allowed)
        assertTrue(XpClock.check(hw - tol + 1, hw).allowed)
    }

    @Test fun futureDataIsRecognised() {
        assertFalse(XpClock.isFuture(1_000, 1_000))
        assertFalse(XpClock.isFuture(1_000 + tol, 1_000))
        assertTrue(XpClock.isFuture(1_000 + tol + 1, 1_000))
    }

    @Test fun rebuildIgnoresFutureChallengesAndFutureDays() {
        val now = 1_000_000_000_000L
        val frozen = FrozenDay(0, emptyMap(), 50, true, setOf("ig"))
        val stats = StatsData(
            mapOf(
                100L to DayStats(challenges = 2, pushUps = 20, frozen = frozen, challengeLog = listOf(ChallengeEntry(now - 1_000, 10), ChallengeEntry(now + 10 * tol, 10))),
                500L to DayStats(challenges = 1, pushUps = 10, challengeLog = listOf(ChallengeEntry(now - 500, 10))), // jour dans le futur
            ),
        )
        val ctx = XpContext(stats, today = 110, thresholdsMs = emptyMap(), blockedNow = false, dailyGoal = 50, goalAtDayStart = 50, startDay = 0)
        val keys = XpRebuild.fromHistory(stats, 0, ctx, XpLedgerView(emptyList()), nowMs = now).map { it.key }
        assertTrue(XpEngine.pushUpsKey(now - 1_000) in keys)
        assertFalse(XpEngine.pushUpsKey(now + 10 * tol) in keys)
        assertFalse(XpEngine.pushUpsKey(now - 500) in keys)
    }

    @Test fun futureStatsDaysAreNeverCreditedByTheCatchUp() {
        val frozen = FrozenDay(0, emptyMap(), 50, true, setOf("ig"))
        val stats = StatsData(mapOf(150L to DayStats(frozen = frozen), 400L to DayStats(frozen = frozen)))
        val ctx = XpContext(stats, today = 160, thresholdsMs = emptyMap(), blockedNow = false, dailyGoal = 50, goalAtDayStart = 50, startDay = 100)
        val keys = XpEngine.catchUp(XpLedgerView(emptyList()), ctx, 0).map { it.key }
        assertEquals(listOf(XpEngine.dayValidKey(150)), keys)
    }
}

class FrozenEligibilityTest {
    @Test fun eligibleAppsSurviveEncodingAndOldLinesReadAsUnknown() {
        val frozen = FrozenDay(3_600_000L, mapOf("a.b" to 60_000L), 50, true, setOf("c.d", "a.b"))
        val stats = StatsData(mapOf(10L to DayStats(frozen = frozen)))
        assertEquals(stats, StatsData.decode(stats.encode()))
        // jour figé avant ce champ : 4 champs seulement -> eligibleApps inconnu (null), donc non éligible
        val old = StatsData.decode("10;0;0;0;0;;;;;;;;3600000|50|1|a.b=60000")
        val f = old.days.getValue(10).frozen!!
        assertNull(f.eligibleApps)
        assertFalse(f.hasEligibleApp)
        assertTrue(frozen.hasEligibleApp)
        assertFalse(FrozenDay(0, emptyMap(), 50, true, emptySet()).hasEligibleApp)
    }

    @Test fun eligibleListEncodedEmptyStaysEmptyNotNull() {
        val frozen = FrozenDay(0, emptyMap(), 50, true, emptySet())
        val back = StatsData.decode(StatsData(mapOf(10L to DayStats(frozen = frozen))).encode()).days.getValue(10).frozen!!
        assertEquals(emptySet<String>(), back.eligibleApps)
    }
}

class BadgeSnackbarTextTest {
    @Test fun messageNamesTheBadgeAndItsXp() {
        assertEquals("Badge Série I · +50 XP", PbMessages.badgeUnlocked(BadgeFamilies.label(TierId("serie", 1)), BadgeFamilies.tier(TierId("serie", 1)).xp))
        assertEquals("Badge Pompes II · +75 XP", PbMessages.badgeUnlocked(BadgeFamilies.label(TierId("pompes", 2)), BadgeFamilies.tier(TierId("pompes", 2)).xp))
    }
}
