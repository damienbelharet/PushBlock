package com.pushblock.app.xp

import com.pushblock.app.home.LevelProgress
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Journal simulé : ce que ferait le stockage (une clé n'entre qu'une fois). */
private class Sim(val startDay: Long = 100) {
    var entries: List<XpEntry> = emptyList()
    val view get() = XpLedgerView(entries)
    val total get() = entries.sumOf { it.amount }

    fun apply(es: List<XpEntry>) { entries = entries + es.filter { e -> entries.none { it.key == e.key } } }

    fun ctx(today: Long, stats: StatsData = StatsData(), goal: Int = 50, goalStart: Int? = null, blocked: Boolean = false) =
        XpContext(stats, today, emptyMap(), blocked, goal, goalStart, startDay)

    fun challenge(free: Boolean, reps: Int, atMs: Long, ctx: XpContext): XpGain? {
        val r = XpEngine.afterChallenge(view, free, reps, atMs, ctx)
        apply(r.entries)
        return r.gain
    }

    fun evaluate(ctx: XpContext, atMs: Long = 0L): List<XpEntry> = XpEngine.evaluate(view, ctx, atMs).also { apply(it) }

    fun xp(source: String) = entries.filter { it.source == source }.sumOf { it.amount }
    fun keys() = entries.map { it.key }.toSet()
}

private fun valid(vararg days: Long, emergencies: Int = 0) =
    StatsData(days.associateWith { DayStats(frozen = FrozenDay(0, emptyMap(), 50, true), emergencies = emergencies) })

private fun failed(day: Long) = day to DayStats(challenges = 1, frozen = FrozenDay(0, emptyMap(), 50, false))

class XpEngineTest {
    private val day = 120L

    // --- pompes : blocage et libre ---

    @Test fun blockPushUpsAreTwoXpEachAndNeverCapped() {
        val s = Sim()
        val gain = s.challenge(false, 10, 1_000, s.ctx(day))
        assertEquals(XpGain(20), gain)
        s.challenge(false, 500, 2_000, s.ctx(day))
        assertEquals(20 + 1_000, s.xp(XpSource.PUSHUPS_BLOCK))
    }

    @Test fun freeCumulativeValues() {
        // 1–50 à 2 XP, 51–100 à 1 XP, au-delà 0,5 XP, plafond 200
        val expected = mapOf(0 to 0, 1 to 2, 30 to 60, 50 to 100, 60 to 110, 100 to 150, 101 to 150, 102 to 151, 150 to 175, 200 to 200, 250 to 200, 300 to 200)
        expected.forEach { (n, xp) -> assertEquals("$n pompes", xp, XpEngine.freeCumulativeXp(n)) }
    }

    @Test fun capIsReachedAt200FreePushUps() {
        assertEquals(200, (0..400).first { XpEngine.freeCumulativeXp(it) >= 200 })
    }

    @Test fun freeChallengeSplitsCorrectlyAcrossATier() {
        val s = Sim()
        assertEquals(XpGain(80), s.challenge(true, 40, 1_000, s.ctx(day)))
        // 70 pompes en tout : 100 + 20 = 120 -> ce défi vaut 40 (10 à 2 XP + 20 à 1 XP), réduit par le palier
        assertEquals(XpGain(40, XpReduction.TIER), s.challenge(true, 30, 2_000, s.ctx(day)))
        assertEquals(120, s.xp(XpSource.PUSHUPS_FREE))
    }

    @Test fun capIsReachedInTheMiddleOfAChallenge() {
        val s = Sim()
        assertEquals(190, s.challenge(true, 180, 1_000, s.ctx(day))!!.xp)
        // 220 pompes : cumul plafonné à 200 -> +10 seulement, réduit par le plafond
        assertEquals(XpGain(10, XpReduction.CAP), s.challenge(true, 40, 2_000, s.ctx(day)))
        // plafond atteint : 0 XP mais les pompes sont comptées
        assertEquals(XpGain(0, XpReduction.CAP), s.challenge(true, 10, 3_000, s.ctx(day)))
        assertEquals(200, s.xp(XpSource.PUSHUPS_FREE))
        assertEquals(230, s.entries.filter { it.source == XpSource.PUSHUPS_FREE }.sumOf { it.reps })
    }

    @Test fun roundingFloorsTheDailyCumulativeNotEachChallenge() {
        val s = Sim()
        // 4 défis de 26 pompes = 104 : cumul de demi-XP 4×50... le total ne dépend pas du découpage
        repeat(4) { s.challenge(true, 26, 1_000L + it, s.ctx(day)) }
        assertEquals(XpEngine.freeCumulativeXp(104), s.xp(XpSource.PUSHUPS_FREE))
        val single = Sim()
        single.challenge(true, 104, 1_000, single.ctx(day))
        assertEquals(single.xp(XpSource.PUSHUPS_FREE), s.xp(XpSource.PUSHUPS_FREE))
    }

    @Test fun freeLimitsResetEachDay() {
        val s = Sim()
        s.challenge(true, 200, 1_000, s.ctx(day))
        assertEquals(XpGain(100), s.challenge(true, 50, 2_000, s.ctx(day + 1)))
    }

    @Test fun blockPushUpsDoNotCountInTheFreeProgression() {
        val s = Sim()
        s.challenge(false, 100, 1_000, s.ctx(day))
        assertEquals(XpGain(100), s.challenge(true, 50, 2_000, s.ctx(day)))
    }

    @Test fun xpNeverDecreases() {
        val s = Sim()
        var last = 0
        val stats = StatsData(mapOf(failed(119), 118L to DayStats(emergencies = 2)))
        for (i in 0 until 30) {
            s.challenge(i % 2 == 0, 5 + i, 1_000L + i, s.ctx(day + i / 10, stats))
            assertTrue(s.entries.all { it.amount >= 0 })
            assertTrue(s.total >= last)
            last = s.total
        }
    }

    // --- idempotence ---

    @Test fun replayingTheSameChallengeCreditsNothingMore() {
        val s = Sim()
        s.challenge(true, 30, 5_000, s.ctx(day))
        val before = s.entries
        assertNull(s.challenge(true, 30, 5_000, s.ctx(day)))
        assertEquals(before, s.entries)
    }

    @Test fun recomputingManyTimesNeverCreditsTwice() {
        val s = Sim()
        val stats = valid(100, 101, 102, 103, 104, 105, 106, 107, 108, 109)
        s.challenge(true, 60, 5_000, s.ctx(110, stats))
        val total = s.total
        repeat(3) { s.evaluate(s.ctx(110, stats)) }
        assertEquals(total, s.total)
        assertEquals(s.entries.map { it.key }.size, s.keys().size)
    }

    // --- objectif du jour ---

    @Test fun dayGoalIsCreditedOnceWhenReached() {
        val s = Sim()
        s.challenge(true, 30, 1_000, s.ctx(day, goal = 50, goalStart = 50))
        assertEquals(0, s.xp(XpSource.DAY_GOAL))
        s.challenge(false, 20, 2_000, s.ctx(day, goal = 50, goalStart = 50)) // blocage + libre comptent ensemble : 50
        assertEquals(20, s.xp(XpSource.DAY_GOAL))
        s.challenge(false, 40, 3_000, s.ctx(day, goal = 50, goalStart = 50))
        assertEquals(20, s.xp(XpSource.DAY_GOAL))
        assertTrue(XpEngine.dayGoalKey(day) in s.keys())
    }

    @Test fun loweringTheGoalDuringTheDayDoesNotGiveTheBonus() {
        val s = Sim()
        s.challenge(true, 30, 1_000, s.ctx(day, goal = 30, goalStart = 50))
        assertEquals(0, s.xp(XpSource.DAY_GOAL))
    }

    @Test fun raisingTheGoalDuringTheDayIsTakenIntoAccount() {
        val s = Sim()
        s.challenge(true, 50, 1_000, s.ctx(day, goal = 80, goalStart = 50))
        assertEquals(0, s.xp(XpSource.DAY_GOAL))
        s.challenge(true, 30, 2_000, s.ctx(day, goal = 80, goalStart = 50))
        assertEquals(20, s.xp(XpSource.DAY_GOAL))
    }

    @Test fun noPushUpsNeverReachTheGoal() {
        val s = Sim()
        assertTrue(s.evaluate(s.ctx(day, goal = 0, goalStart = 0)).none { it.source == XpSource.DAY_GOAL })
    }

    @Test fun dayGoalBelongsToItsOwnDay() {
        val s = Sim()
        s.challenge(true, 50, 1_000, s.ctx(day, goalStart = 50))
        s.challenge(true, 50, 2_000, s.ctx(day + 1, goalStart = 50))
        assertEquals(40, s.xp(XpSource.DAY_GOAL))
    }

    // --- rattrapage : jours et semaines clos ---

    @Test fun closedValidatedDaysAreCreditedOnceEvenIfTheAppDidNotRun() {
        val s = Sim(startDay = 100)
        val stats = valid(100, 101, 102, 103, 104)
        // l'appli ne s'est pas ouverte pendant cinq jours : un seul passage rattrape tout
        assertEquals(5, s.evaluate(s.ctx(110, stats)).count { it.source == XpSource.DAY_VALID })
        assertEquals(75, s.xp(XpSource.DAY_VALID))
        assertTrue(s.evaluate(s.ctx(111, stats)).none { it.source == XpSource.DAY_VALID })
        assertTrue(XpEngine.dayValidKey(102) in s.keys())
    }

    @Test fun failedUnfrozenTodayAndEarlierDaysEarnNoValidBonus() {
        val s = Sim(startDay = 100)
        val stats = StatsData(
            mapOf(
                failed(100),
                101L to DayStats(), // pas figé : pas encore clos
                99L to DayStats(frozen = FrozenDay(0, emptyMap(), 50, true)), // avant le départ
                110L to DayStats(frozen = FrozenDay(0, emptyMap(), 50, true)), // aujourd'hui : jamais avant minuit
            ),
        )
        assertTrue(s.evaluate(s.ctx(110, stats)).none { it.source == XpSource.DAY_VALID })
    }

    @Test fun aDayWithoutStatsRowEarnsNothing() {
        val s = Sim(startDay = 100)
        val stats = valid(100, 102) // 101 sans ligne
        s.evaluate(s.ctx(110, stats))
        assertFalse(XpEngine.dayValidKey(101) in s.keys())
        assertEquals(30, s.xp(XpSource.DAY_VALID))
    }

    @Test fun aClosedWeekWithSevenValidDaysEarnsTheWeekObjectiveOnce() {
        // Le 1er janvier 1970 (jour 0) était un jeudi : les lundis sont les jours 4 + 7k. 144 = lundi.
        val monday = 144L
        val s = Sim(startDay = monday)
        val stats = valid(*(monday..monday + 6).toList().toLongArray())
        s.evaluate(s.ctx(monday + 7, stats))
        assertEquals(75, s.xp(XpSource.WEEK_UNDER_LIMITS))
        s.evaluate(s.ctx(monday + 9, stats))
        assertEquals(75, s.xp(XpSource.WEEK_UNDER_LIMITS))
        assertTrue(XpEngine.weekKey(monday) in s.keys())
    }

    @Test fun theCurrentWeekIsNeverCreditedBeforeItIsClosed() {
        val monday = 144L
        val s = Sim(startDay = monday)
        val stats = valid(*(monday..monday + 6).toList().toLongArray())
        s.evaluate(s.ctx(monday + 6, stats)) // dimanche : la semaine n'est pas close
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    @Test fun aWeekWithAFailedDayEarnsNoWeekObjective() {
        val monday = 144L
        val s = Sim(startDay = monday)
        val days = (monday..monday + 6).associateWith { DayStats(frozen = FrozenDay(0, emptyMap(), 50, true)) } + failed(monday + 3)
        s.evaluate(s.ctx(monday + 8, StatsData(days)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    @Test fun aWeekStartedBeforeTheMigrationIsNotCredited() {
        val monday = 144L
        val s = Sim(startDay = monday + 2) // migration en milieu de semaine : départ propre
        val stats = valid(*(monday..monday + 6).toList().toLongArray())
        s.evaluate(s.ctx(monday + 8, stats))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    // --- badges ---

    @Test fun firstFreeChallengeBadgeIsCreditedOnceWithItsXp() {
        val s = Sim()
        s.challenge(true, 10, 1_000, s.ctx(day))
        assertEquals(25, s.xp(XpSource.BADGE))
        s.challenge(true, 10, 2_000, s.ctx(day))
        assertEquals(25, s.xp(XpSource.BADGE))
        assertEquals(1, s.entries.count { it.key == XpBadge.FIRST_FREE.key })
    }

    @Test fun blockChallengesDoNotGiveTheFirstFreeBadge() {
        val s = Sim()
        s.challenge(false, 10, 1_000, s.ctx(day))
        assertTrue(XpBadge.FIRST_FREE.key !in s.keys())
    }

    @Test fun pushUpBadgesFollowTheLifetimeTotalOfTheLedger() {
        val s = Sim()
        s.challenge(false, 99, 1_000, s.ctx(day))
        assertTrue(XpBadge.PUSHUPS_100.key !in s.keys())
        s.challenge(false, 1, 2_000, s.ctx(day))
        assertTrue(XpBadge.PUSHUPS_100.key in s.keys())
        s.challenge(false, 400, 3_000, s.ctx(day))
        assertTrue(XpBadge.PUSHUPS_500.key in s.keys() && XpBadge.PUSHUPS_1000.key !in s.keys())
        s.challenge(false, 500, 4_000, s.ctx(day))
        assertTrue(XpBadge.PUSHUPS_1000.key in s.keys())
        assertEquals(25 + 75 + 150, s.xp(XpSource.BADGE))
    }

    @Test fun badgeXpIsOneEntryPerBadgeAndNeverRepeated() {
        val s = Sim()
        repeat(5) { s.challenge(false, 250, 1_000L + it, s.ctx(day)) }
        val badgeKeys = s.entries.filter { it.source == XpSource.BADGE }.map { it.key }
        assertEquals(badgeKeys.size, badgeKeys.toSet().size)
    }

    @Test fun streakBadgesCountOnlyDaysFromTheMigrationDay() {
        val stats = valid(*(100L..109L).toList().toLongArray())
        // départ propre : 105..110 = 6 jours (aujourd'hui compte s'il est « bon ») : pas de Série de 7 jours
        val clean = Sim(startDay = 105)
        clean.evaluate(clean.ctx(110, stats))
        assertTrue(XpBadge.STREAK_7.key !in clean.keys())
        // départ au 103 : 103..110 = 8 jours
        val earlier = Sim(startDay = 103)
        earlier.evaluate(earlier.ctx(110, stats))
        assertTrue(XpBadge.STREAK_7.key in earlier.keys())
        assertEquals(50, earlier.entries.first { it.key == XpBadge.STREAK_7.key }.amount)
    }

    @Test fun weekWithoutJokerBadgeNeedsSevenDaysAndIgnoresDaysBeforeTheMigration() {
        val days = (100L..109L).associateWith { DayStats(frozen = FrozenDay(0, emptyMap(), 50, true), emergencies = if (it == 104L) 1 else 0) }
        val stats = StatsData(days)
        val after = Sim(startDay = 105)
        after.evaluate(after.ctx(110, stats)) // 105..110 : 6 jours sans joker
        assertTrue(XpBadge.WEEK_NO_JOKER.key !in after.keys())
        val long = Sim(startDay = 105)
        long.evaluate(long.ctx(111, stats)) // 105..111 : 7 jours
        assertTrue(XpBadge.WEEK_NO_JOKER.key in long.keys())
        val withJoker = Sim(startDay = 100)
        withJoker.evaluate(withJoker.ctx(110, stats)) // joker le 104 : 105..110 = 6 jours
        assertTrue(XpBadge.WEEK_NO_JOKER.key !in withJoker.keys())
    }

    @Test fun streakBadgeIsLostOnlyForTheStreakNotForTheXp() {
        val s = Sim(startDay = 100)
        val stats = valid(*(100L..108L).toList().toLongArray())
        s.evaluate(s.ctx(109, stats))
        val total = s.total
        // une appli bloquée aujourd'hui remet la série à 0, jamais l'XP
        s.evaluate(s.ctx(109, stats, blocked = true))
        assertTrue(s.total >= total)
        assertTrue(XpBadge.STREAK_7.key in s.keys())
    }

    // --- état dérivé ---

    @Test fun stateIsDerivedFromTheLedger() {
        val t = 1_730_000_000_000L
        val entries = listOf(
            XpEntry("pushups:$t", 120, t, XpSource.PUSHUPS_BLOCK, 20, "POMPE", 10),
            XpEntry("pushups:${t + 1}", 120, t + 1, XpSource.PUSHUPS_FREE, 100, "POMPE", 50),
            XpEntry(XpBadge.FIRST_FREE.key, 120, t + 2, XpSource.BADGE, 25),
        )
        val s = XpState.from(entries)
        assertEquals(145, s.totalXp)
        assertEquals(60, s.pushUps)
        assertEquals(3, s.level)
        assertEquals(setOf(XpBadge.FIRST_FREE), s.badgeDays.keys)
        assertEquals(120L, s.badgeDays[XpBadge.FIRST_FREE])
        assertEquals(setOf(2, 3), s.levelDays.keys)
    }

    @Test fun crossingSeveralLevelsAtOnceDatesEachOfThem() {
        val t = 1_730_000_000_000L
        val s = XpState.from(listOf(XpEntry("debug:1", 120, t, "debug", 400)))
        assertEquals(6, s.level)
        assertEquals((2..6).toSet(), s.levelDays.keys)
        assertEquals(1, s.levelDays.values.toSet().size)
    }

    @Test fun emptyJournalIsLevelOneWithNoXp() {
        val s = XpState.from(emptyList())
        assertTrue(s.ready)
        assertEquals(LevelProgress(1, 0, 0, 25), s.progress)
        assertTrue(s.levelDays.isEmpty())
    }

    // --- récompenses ---

    @Test fun rewardsAreAtLevels5To50ByFiveAndAllMysteryForNow() {
        assertEquals((5..50 step 5).toList(), LevelRewards.all.map { it.level })
        assertTrue(LevelRewards.all.none { it.implemented })
        assertNull(LevelRewards.forLevel(7))
        assertNotNull(LevelRewards.forLevel(10))
        assertEquals(10, LevelRewards.nextRewardLevel(5))
        assertNull(LevelRewards.nextRewardLevel(50))
        assertTrue(LevelRewards.toGrant(50, emptySet()).isEmpty())
    }

    @Test fun anImplementedRewardIsGrantedRetroactivelyOnceToThoseWhoPassedItsLevel() {
        val rewards = listOf(Reward("level_10", 10, implemented = true), Reward("level_15", 15, implemented = false), Reward("level_5", 5, implemented = true))
        assertEquals(listOf("level_10", "level_5"), LevelRewards.toGrant(12, emptySet(), rewards).map { it.id })
        assertEquals(listOf("level_5"), LevelRewards.toGrant(12, setOf("level_10"), rewards).map { it.id })
        assertTrue(LevelRewards.toGrant(12, setOf("level_10", "level_5"), rewards).isEmpty())
        assertTrue(LevelRewards.toGrant(4, emptySet(), rewards).isEmpty())
    }

    @Test fun expressiveBadgeKeysRoundTrip() {
        XpBadge.entries.forEach { assertEquals(it, XpBadge.fromKey(it.key)) }
        assertNull(XpBadge.fromKey("badge:unknown"))
    }
}
