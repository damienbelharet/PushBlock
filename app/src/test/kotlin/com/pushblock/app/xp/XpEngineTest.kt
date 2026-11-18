package com.pushblock.app.xp

import com.pushblock.app.home.LevelProgress
import com.pushblock.app.journey.Exercise
import com.pushblock.app.progress.WeekObjectives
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

    fun ctx(today: Long, stats: StatsData = StatsData(), goal: Int = 50, goalStart: Int? = null, blocked: Boolean = false, eligible: Boolean = true) =
        XpContext(stats, today, emptyMap(), blocked, goal, goalStart, startDay, eligible)

    fun challenge(free: Boolean, reps: Int, atMs: Long, ctx: XpContext, exercise: Exercise = Exercise.POMPE): XpGain? {
        val r = XpEngine.afterChallenge(view, free, reps, atMs, ctx, exercise)
        apply(r.entries)
        return r.gain
    }

    fun evaluate(ctx: XpContext, atMs: Long = 0L): List<XpEntry> = XpEngine.evaluate(view, ctx, atMs).also { apply(it) }

    fun xp(source: String) = entries.filter { it.source == source }.sumOf { it.amount }
    fun keys() = entries.map { it.key }.toSet()
}

private val IG = setOf("com.instagram.android")

/** Clé du journal du palier [n] de la famille [family]. */
private fun tierKey(family: String, n: Int) = BadgeFamilies.byId(family)!!.key(n)

private fun frozenDay(validated: Boolean = true, eligible: Set<String>? = IG, emergencies: Int = 0, challenges: Int = 0) =
    DayStats(frozen = FrozenDay(0, emptyMap(), 50, validated, eligible), emergencies = emergencies, challenges = challenges)

private fun valid(days: Iterable<Long>, eligible: Set<String>? = IG, emergencies: Int = 0) =
    StatsData(days.associateWith { frozenDay(true, eligible, emergencies) })

class XpEngineTest {
    private val day = 120L

    // --- barème : dégressif et plafond GLOBAUX sur la journée ---

    @Test fun netCumulativeValues() {
        // En XP brute (pompe = 2) : 2 XP jusqu'à 50 pompes, 1 XP jusqu'à 100, 0,5 XP au-delà, plafond 250 (atteint à 300 pompes)
        val expected = mapOf(
            0 to 0, 1 to 2, 30 to 60, 50 to 100, 60 to 110, 100 to 150, 101 to 150, 102 to 151, 150 to 175, 200 to 200, 250 to 225, 300 to 250, 400 to 250,
        )
        expected.forEach { (pompes, xp) -> assertEquals("$pompes pompes", xp, XpEngine.netCumulativeXp(pompes * 2)) }
    }

    @Test fun capIsReachedAt300PushUps() {
        assertEquals(300, (0..600).first { XpEngine.netCumulativeXp(it * 2) >= 250 })
    }

    @Test fun degressiveIsGlobalAcrossBlockAndFreeChallenges() {
        val s = Sim()
        assertEquals(XpGain(150, XpReduction.TIER), s.challenge(false, 100, 1_000, s.ctx(day))) // blocage : 100 pompes = 150 XP (plus de 2 XP la pompe)
        // le libre qui suit continue la progression de la journée : 150 pompes en tout = 175
        assertEquals(XpGain(25, XpReduction.TIER), s.challenge(true, 50, 2_000, s.ctx(day)))
    }

    @Test fun blockChallengesAreNoLongerExempt() {
        val s = Sim()
        assertEquals(XpGain(20), s.challenge(false, 10, 1_000, s.ctx(day)))
        // 500 pompes de blocage dans la journée : plafonné à 250 XP
        s.challenge(false, 490, 2_000, s.ctx(day))
        assertEquals(250, s.xp(XpSource.PUSHUPS_BLOCK))
    }

    @Test fun challengeSplitsCorrectlyAcrossATier() {
        val s = Sim()
        assertEquals(XpGain(80), s.challenge(true, 40, 1_000, s.ctx(day)))
        // 70 pompes en tout : 100 + 20 = 120 -> ce défi vaut 40, réduit par le palier
        assertEquals(XpGain(40, XpReduction.TIER), s.challenge(false, 30, 2_000, s.ctx(day)))
        assertEquals(120, s.xp(XpSource.PUSHUPS_FREE) + s.xp(XpSource.PUSHUPS_BLOCK))
    }

    @Test fun capIsReachedInTheMiddleOfAChallenge() {
        val s = Sim()
        assertEquals(240, s.challenge(true, 280, 1_000, s.ctx(day))!!.xp)
        assertEquals(XpGain(10, XpReduction.CAP), s.challenge(true, 40, 2_000, s.ctx(day)))
        // plafond atteint : 0 XP mais les pompes sont comptées
        assertEquals(XpGain(0, XpReduction.CAP), s.challenge(false, 10, 3_000, s.ctx(day)))
        assertEquals(250, s.entries.filter { XpSource.isReps(it.source) }.sumOf { it.amount })
        assertEquals(330, s.entries.filter { XpSource.isReps(it.source) }.sumOf { it.reps })
    }

    @Test fun roundingFloorsTheDailyCumulativeNotEachChallenge() {
        val s = Sim()
        repeat(4) { s.challenge(it % 2 == 0, 26, 1_000L + it, s.ctx(day)) }
        val single = Sim()
        single.challenge(true, 104, 1_000, single.ctx(day))
        assertEquals(XpEngine.netCumulativeXp(104 * 2), s.entries.filter { XpSource.isReps(it.source) }.sumOf { it.amount })
        assertEquals(single.entries.filter { XpSource.isReps(it.source) }.sumOf { it.amount }, s.entries.filter { XpSource.isReps(it.source) }.sumOf { it.amount })
    }

    @Test fun limitsResetEachDay() {
        val s = Sim()
        s.challenge(true, 200, 1_000, s.ctx(day))
        assertEquals(XpGain(100), s.challenge(true, 50, 2_000, s.ctx(day + 1)))
    }

    @Test fun otherExercisesCountForTheRawDailyXpWithTheirOwnRate() {
        // 30 pompes (60 brut) + 60 squats (60 brut) = 120 brut = 110 XP
        val s = Sim()
        assertEquals(60, s.challenge(true, 30, 1_000, s.ctx(day))!!.xp)
        assertEquals(50, s.challenge(true, 60, 2_000, s.ctx(day), Exercise.SQUAT)!!.xp)
        assertEquals(XpRules.SQUAT_XP, XpRules.repXp("SQUAT"))
        assertEquals(XpRules.KNEE_PUSHUP_XP, XpRules.repXp("KNEE_PUSHUP"))
        assertEquals(XpRules.PUSHUP_XP, XpRules.repXp("POMPE"))
        // seules les pompes comptent pour l'objectif de pompes et les badges de pompes
        assertEquals(30, s.view.pushUpsOfDay(day))
    }

    @Test fun xpNeverDecreases() {
        val s = Sim()
        var last = 0
        val stats = StatsData(mapOf(119L to frozenDay(false, challenges = 1), 118L to DayStats(emergencies = 2)))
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
        val stats = valid(100L..109L)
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
        assertEquals("un seul day_goal, clé day_goal:<jour>@<instant>", 1, s.keys().count { it.startsWith("day_goal:${XpEngine.iso(day)}@") })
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

    @Test fun aGoalBelowTenPushUpsNeverGivesTheBonus() {
        val s = Sim()
        s.challenge(true, 100, 1_000, s.ctx(day, goal = 5, goalStart = 5))
        assertEquals(0, s.xp(XpSource.DAY_GOAL))
        // seuil retenu = le plus haut des deux : 5 au début, 12 maintenant -> 12 >= 10, bonus possible
        val t = Sim()
        t.challenge(true, 11, 1_000, t.ctx(day, goal = 12, goalStart = 5))
        assertEquals(0, t.xp(XpSource.DAY_GOAL))
        t.challenge(true, 1, 2_000, t.ctx(day, goal = 12, goalStart = 5))
        assertEquals(20, t.xp(XpSource.DAY_GOAL))
        // exactement 10 : le bonus existe
        val u = Sim()
        u.challenge(true, 10, 1_000, u.ctx(day, goal = 10, goalStart = 10))
        assertEquals(20, u.xp(XpSource.DAY_GOAL))
    }

    @Test fun noPushUpsNeverReachTheGoal() {
        val s = Sim()
        assertTrue(s.evaluate(s.ctx(day, goal = 10, goalStart = 10)).none { it.source == XpSource.DAY_GOAL })
    }

    @Test fun dayGoalBelongsToItsOwnDay() {
        val s = Sim()
        s.challenge(true, 50, 1_000, s.ctx(day, goalStart = 50))
        s.challenge(true, 50, 2_000, s.ctx(day + 1, goalStart = 50))
        assertEquals(40, s.xp(XpSource.DAY_GOAL))
    }

    // --- rattrapage : jours clos, journée complète ---

    @Test fun closedValidatedDaysEarn30EachOnceEvenIfTheAppDidNotRun() {
        val s = Sim(startDay = 100)
        val stats = valid(100L..104L)
        assertEquals(5, s.evaluate(s.ctx(110, stats)).count { it.source == XpSource.DAY_VALID })
        assertEquals(150, s.xp(XpSource.DAY_VALID))
        assertTrue(s.evaluate(s.ctx(111, stats)).none { it.source == XpSource.DAY_VALID })
        assertTrue(XpEngine.dayValidKey(102) in s.keys())
    }

    @Test fun failedUnfrozenTodayAndEarlierDaysEarnNoValidBonus() {
        val s = Sim(startDay = 100)
        val stats = StatsData(
            mapOf(
                100L to frozenDay(false, challenges = 1),
                101L to DayStats(), // pas figé : pas encore clos
                99L to frozenDay(), // avant le départ
                110L to frozenDay(), // aujourd'hui : jamais avant minuit
            ),
        )
        assertTrue(s.evaluate(s.ctx(110, stats)).none { it.source == XpSource.DAY_VALID })
    }

    @Test fun aDayWithoutStatsRowEarnsNothing() {
        val s = Sim(startDay = 100)
        s.evaluate(s.ctx(110, valid(listOf(100L, 102L)))) // 101 sans ligne
        assertFalse(XpEngine.dayValidKey(101) in s.keys())
        assertEquals(60, s.xp(XpSource.DAY_VALID))
    }

    @Test fun completeDayNeedsTheValidDayAndTheGoalOfThatSameDay() {
        val s = Sim(startDay = 100)
        // jour 100 : objectif atteint en direct ; jour 101 : validé sans objectif ; jour 102 : objectif atteint mais jour raté
        s.challenge(true, 50, 1_000, s.ctx(100, goalStart = 50))
        s.challenge(true, 50, 2_000, s.ctx(102, goalStart = 50))
        val stats = StatsData(mapOf(100L to frozenDay(), 101L to frozenDay(), 102L to frozenDay(validated = false, challenges = 1)))
        s.evaluate(s.ctx(110, stats))
        assertEquals(setOf(XpEngine.dayCompleteKey(100)), s.keys().filter { it.startsWith("day_complete:") }.toSet())
        assertEquals(20, s.xp(XpSource.DAY_COMPLETE))
        // une 2e évaluation ne recrédite rien
        s.evaluate(s.ctx(111, stats))
        assertEquals(20, s.xp(XpSource.DAY_COMPLETE))
        assertEquals(60, s.xp(XpSource.DAY_VALID)) // jours 100 et 101
    }

    @Test fun completeDayHasItsOwnIdempotenceKey() {
        assertTrue(XpEngine.dayCompleteKey(day) != XpEngine.dayValidKey(day))
        assertTrue(!XpEngine.dayGoalKey(day, 1L).startsWith(XpEngine.dayCompleteKey(day)))
    }

    // --- anti-triche : applis éligibles ---

    @Test fun aDayWithoutAnEligibleAppEarnsNoLimitReward() {
        val s = Sim(startDay = 100)
        s.challenge(true, 50, 1_000, s.ctx(100, goalStart = 50))
        val none = StatsData(mapOf(100L to frozenDay(eligible = emptySet()), 101L to frozenDay(eligible = null)))
        s.evaluate(s.ctx(110, none))
        assertEquals(0, s.xp(XpSource.DAY_VALID))
        assertEquals(0, s.xp(XpSource.DAY_COMPLETE))
        assertEquals(20, s.xp(XpSource.DAY_GOAL)) // l'objectif de pompes ne dépend pas des limites
    }

    @Test fun categoriesDecideEligibility() {
        listOf(
            AppEligibility.CATEGORY_SOCIAL, AppEligibility.CATEGORY_VIDEO, AppEligibility.CATEGORY_GAME,
            AppEligibility.CATEGORY_NEWS, AppEligibility.CATEGORY_IMAGE,
        ).forEach { assertTrue("catégorie $it", AppEligibility.isEligibleCategory(it)) }
        // audio (1), cartes (6), productivité (7), indéfinie (-1), inconnue
        listOf(1, 6, 7, AppEligibility.CATEGORY_UNDEFINED, 99).forEach { assertFalse("catégorie $it", AppEligibility.isEligibleCategory(it)) }
    }

    @Test fun eligibleAppsAreFilteredFromTheMonitoredOnes() {
        val old = AppEligibility.categoryOf
        try {
            AppEligibility.categoryOf = mapOf("a.social" to 4, "b.maps" to 6, "c.game" to 0)::getValue
            assertEquals(setOf("a.social", "c.game"), AppEligibility.eligibleAmong(listOf("a.social", "b.maps", "c.game")))
            assertTrue(AppEligibility.eligibleAmong(listOf("b.maps")).isEmpty())
        } finally {
            AppEligibility.categoryOf = old
        }
    }

    @Test fun limitLinkedFamiliesNeedAnEligibleAppToday() {
        val stats = valid(100L..108L)
        val ineligible = Sim(startDay = 100)
        ineligible.evaluate(ineligible.ctx(109, stats, eligible = false))
        assertTrue(tierKey("serie", 1) !in ineligible.keys())
        val eligible = Sim(startDay = 100)
        eligible.evaluate(eligible.ctx(109, stats, eligible = true))
        assertTrue(tierKey("serie", 1) in eligible.keys())
    }

    @Test fun pushUpAndFreeChallengeFamiliesDoNotNeedAnEligibleApp() {
        val s = Sim()
        s.challenge(true, 100, 1_000, s.ctx(day, eligible = false))
        assertTrue(tierKey("defis_libres", 1) in s.keys() && tierKey("pompes", 1) in s.keys())
    }

    // --- objectif 7 jours (journal : fonction unique avec l'Accueil) ---

    // Le 1er janvier 1970 (jour 0) était un jeudi : les lundis sont les jours 4 + 7k. 144 = lundi.
    private val monday = 144L

    @Test fun aClosedWeekWithFiveValidEligibleDaysEarnsTheWeekObjectiveOnce() {
        val s = Sim(startDay = monday)
        val stats = valid(listOf(monday, monday + 1, monday + 2, monday + 3, monday + 4)) // samedi et dimanche sans ligne
        s.evaluate(s.ctx(monday + 7, stats))
        assertEquals(75, s.xp(XpSource.WEEK_UNDER_LIMITS))
        s.evaluate(s.ctx(monday + 9, stats))
        assertEquals(75, s.xp(XpSource.WEEK_UNDER_LIMITS))
        assertTrue(XpEngine.weekKey(monday) in s.keys())
    }

    @Test fun fourDaysAreNotEnough() {
        val s = Sim(startDay = monday)
        s.evaluate(s.ctx(monday + 8, valid(monday..monday + 3)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    @Test fun theWeekRuleIsTheSameAsTheHomeOne() {
        val stats = valid(monday..monday + 4)
        val o = WeekObjectives.build(stats, monday, monday + 7, emptyMap(), false)
        assertEquals(com.pushblock.app.progress.ObjectiveStatus.REACHED, o.status)
        assertEquals(XpRules.MIN_WEEK_DATA_DAYS, WeekObjectives.MIN_DATA_DAYS)
    }

    @Test fun onlyEligibleDaysCountTowardsTheFiveDays() {
        val s = Sim(startDay = monday)
        val days = (monday..monday + 4).associateWith { frozenDay(true, if (it == monday + 4) null else IG) }
        s.evaluate(s.ctx(monday + 8, StatsData(days)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS)) // 4 jours éligibles seulement
    }

    @Test fun theCurrentWeekIsNeverCreditedBeforeItIsClosed() {
        val s = Sim(startDay = monday)
        s.evaluate(s.ctx(monday + 6, valid(monday..monday + 5)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    @Test fun aWeekWithAFailedDayEarnsNoWeekObjective() {
        val s = Sim(startDay = monday)
        val days = (monday..monday + 6).associateWith { frozenDay() } + (monday + 3 to frozenDay(validated = false, challenges = 1))
        s.evaluate(s.ctx(monday + 8, StatsData(days)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    @Test fun aWeekStartedBeforeTheMigrationIsNotCredited() {
        val s = Sim(startDay = monday + 2) // migration en milieu de semaine : départ propre
        s.evaluate(s.ctx(monday + 8, valid(monday..monday + 6)))
        assertEquals(0, s.xp(XpSource.WEEK_UNDER_LIMITS))
    }

    // --- badges à paliers ---

    @Test fun firstFreeChallengeTierIsCreditedOnceWithItsXp() {
        val s = Sim()
        s.challenge(true, 10, 1_000, s.ctx(day))
        assertEquals(25, s.xp(XpSource.BADGE))
        s.challenge(true, 10, 2_000, s.ctx(day))
        assertEquals(25, s.xp(XpSource.BADGE))
        assertEquals(1, s.entries.count { it.key == tierKey("defis_libres", 1) })
    }

    @Test fun freeChallengeTiersCountChallengesNotRepetitions() {
        val s = Sim()
        repeat(9) { s.challenge(true, 10, 1_000L + it, s.ctx(day)) }
        assertTrue(tierKey("defis_libres", 2) !in s.keys())
        s.challenge(true, 10, 5_000, s.ctx(day))
        assertTrue(tierKey("defis_libres", 2) in s.keys())
        assertEquals(25 + 50, s.entries.filter { it.key.startsWith("badge:defis_libres") }.sumOf { it.amount })
    }

    @Test fun blockChallengesDoNotCountAsFreeChallenges() {
        val s = Sim()
        s.challenge(false, 10, 1_000, s.ctx(day))
        assertTrue(tierKey("defis_libres", 1) !in s.keys())
    }

    @Test fun pushUpTiersFollowTheLifetimeTotalOfTheLedger() {
        val s = Sim()
        s.challenge(false, 99, 1_000, s.ctx(day))
        assertTrue(tierKey("pompes", 1) !in s.keys())
        s.challenge(false, 1, 2_000, s.ctx(day))
        assertTrue(tierKey("pompes", 1) in s.keys())
        s.challenge(false, 400, 3_000, s.ctx(day))
        assertTrue(tierKey("pompes", 2) in s.keys() && tierKey("pompes", 3) !in s.keys())
        s.challenge(false, 500, 4_000, s.ctx(day))
        assertTrue(tierKey("pompes", 3) in s.keys())
        assertEquals(25 + 75 + 150, s.entries.filter { it.key.startsWith("badge:pompes") }.sumOf { it.amount })
    }

    @Test fun squatsDoNotCountForPushUpTiers() {
        val s = Sim()
        s.challenge(true, 150, 1_000, s.ctx(day), Exercise.SQUAT)
        assertTrue(tierKey("pompes", 1) !in s.keys())
    }

    @Test fun tierXpIsOneEntryPerTierAndNeverRepeated() {
        val s = Sim()
        repeat(5) { s.challenge(false, 250, 1_000L + it, s.ctx(day)) }
        val keys = s.entries.filter { it.source == XpSource.BADGE }.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        // rejouer l'évaluation ne recrédite rien
        val before = s.entries.size
        s.evaluate(s.ctx(day))
        assertEquals(before, s.entries.size)
    }

    @Test fun streakTiersCountOnlyDaysFromTheMigrationDay() {
        val stats = valid(100L..109L)
        // Phase 4b (Q7) : la série des badges ne compte que les jours CLOS (aujourd'hui jamais) ; attendus inchangés.
        // départ propre : 105..109 = 5 jours clos (avant la 4b : 105..110 = 6) : pas de Série de 7 jours
        val clean = Sim(startDay = 105)
        clean.evaluate(clean.ctx(110, stats))
        assertTrue(tierKey("serie", 1) !in clean.keys())
        // départ au 103 : 103..109 = 7 jours clos (avant la 4b : 103..110 = 8)
        val earlier = Sim(startDay = 103)
        earlier.evaluate(earlier.ctx(110, stats))
        assertTrue(tierKey("serie", 1) in earlier.keys())
        assertEquals(50, earlier.entries.first { it.key == tierKey("serie", 1) }.amount)
    }

    private val wk = java.time.LocalDate.of(2026, 10, 5).toEpochDay() // un lundi

    @Test fun aClosedWeekWithoutJokerGetsAMarkerWithoutXp() {
        val s = Sim(startDay = wk)
        val stats = valid(wk..wk + 6)
        s.evaluate(s.ctx(wk + 7, stats))
        val marker = s.entries.single { it.key == XpEngine.weekNoJokerKey(wk) }
        assertEquals(XpSource.WEEK_NO_JOKER, marker.source)
        assertEquals(0, marker.amount)
        // palier I de « Sans joker » : 1 semaine, 75 XP ; la même semaine ne se compte qu'une fois
        assertEquals(75, s.entries.single { it.key == tierKey("sans_joker", 1) }.amount)
        s.evaluate(s.ctx(wk + 8, stats))
        assertEquals(1, s.entries.count { it.source == XpSource.WEEK_NO_JOKER })
    }

    @Test fun anOpenWeekOrAJokerOrTooFewDaysGiveNoWeekWithoutJokerMarker() {
        val open = Sim(startDay = wk)
        open.evaluate(open.ctx(wk + 6, valid(wk..wk + 5)))
        assertEquals(0, open.entries.count { it.source == XpSource.WEEK_NO_JOKER }) // la semaine n'est pas close
        val withJoker = Sim(startDay = wk)
        withJoker.evaluate(withJoker.ctx(wk + 7, StatsData((wk..wk + 6).associateWith { frozenDay(emergencies = if (it == wk + 3) 1 else 0) })))
        assertEquals(0, withJoker.entries.count { it.source == XpSource.WEEK_NO_JOKER })
        val fewDays = Sim(startDay = wk)
        fewDays.evaluate(fewDays.ctx(wk + 7, valid(wk..wk + 3)))
        assertEquals(0, fewDays.entries.count { it.source == XpSource.WEEK_NO_JOKER })
        val ineligibleApps = Sim(startDay = wk)
        ineligibleApps.evaluate(ineligibleApps.ctx(wk + 7, valid(wk..wk + 6, eligible = emptySet())))
        assertEquals(0, ineligibleApps.entries.count { it.source == XpSource.WEEK_NO_JOKER })
    }

    @Test fun weeksBeforeTheMigrationDayGiveNoMarker() {
        val s = Sim(startDay = wk + 3)
        s.evaluate(s.ctx(wk + 14, valid(wk..wk + 13)))
        assertEquals(listOf(wk + 7), s.entries.filter { it.source == XpSource.WEEK_NO_JOKER }.map { it.day - 6 })
    }

    @Test fun weeksReachedAndCompleteDaysTiersCountTheirLedgerEntries() {
        val s = Sim(startDay = wk)
        s.apply(listOf(XpEntry("week_under_limits:2026-10-05", wk + 6, 1, XpSource.WEEK_UNDER_LIMITS, 75)))
        s.evaluate(s.ctx(wk + 20))
        assertTrue(tierKey("semaines", 1) in s.keys())
        assertTrue(tierKey("semaines", 2) !in s.keys())
        s.apply((0 until 7).map { XpEntry("day_complete:2026-11-0${it + 1}", wk + it, 2L + it, XpSource.DAY_COMPLETE, 20) })
        s.evaluate(s.ctx(wk + 20))
        assertTrue(tierKey("journees", 1) in s.keys())
    }

    @Test fun oldBadgeKeysAreIgnoredButStillCountInTheTotal() {
        val t = 1_730_000_000_000L
        val st = XpState.from(listOf(XpEntry("badge:first_free", 120, t, XpSource.BADGE, 25), XpEntry("badge:pompes:2", 120, t + 1, XpSource.BADGE, 75)))
        assertEquals(100, st.totalXp)
        assertEquals(setOf(TierId("pompes", 2)), st.tierDays.keys)
        assertEquals(1, st.tiersObtained)
    }

    @Test fun lostStreakNeverRemovesXp() {
        val s = Sim(startDay = 100)
        val stats = valid(100L..108L)
        s.evaluate(s.ctx(109, stats))
        val total = s.total
        s.evaluate(s.ctx(109, stats, blocked = true)) // une appli bloquée aujourd'hui remet la série à 0, jamais l'XP
        assertTrue(s.total >= total)
        assertTrue(tierKey("serie", 1) in s.keys())
    }

    // --- état dérivé ---

    @Test fun stateIsDerivedFromTheLedger() {
        val t = 1_730_000_000_000L
        val entries = listOf(
            XpEntry("pushups:$t", 120, t, XpSource.PUSHUPS_BLOCK, 20, "POMPE", 10),
            XpEntry("pushups:${t + 1}", 120, t + 1, XpSource.PUSHUPS_FREE, 100, "POMPE", 50),
            XpEntry(tierKey("defis_libres", 1), 120, t + 2, XpSource.BADGE, 25),
        )
        val s = XpState.from(entries)
        assertEquals(145, s.totalXp)
        assertEquals(60, s.pushUps)
        assertEquals(3, s.level)
        assertEquals(setOf(TierId("defis_libres", 1)), s.tierDays.keys)
        assertEquals(120L, s.tierDays[TierId("defis_libres", 1)])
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

    @Test fun tierKeysRoundTripAndThereAre23Tiers() {
        BadgeFamilies.all.forEach { f -> f.tiers.indices.forEach { assertEquals(TierId(f.id, it + 1), BadgeFamilies.parse(f.key(it + 1))) } }
        assertNull(BadgeFamilies.parse("badge:unknown"))
        assertNull(BadgeFamilies.parse("badge:pompes:9"))
        assertNull(BadgeFamilies.parse("badge:first_free"))
        assertEquals(23, BadgeFamilies.totalTiers)
        assertEquals(listOf(5, 4, 4, 3, 3, 4), BadgeFamilies.all.map { it.tiers.size })
        assertEquals(BadgeFamilies.all.map { it.tiers.map { t -> t.threshold } }.size, 6)
        assertEquals("Pompes II", BadgeFamilies.label(TierId("pompes", 2)))
    }

    @Test fun rewardRatesMatchThePlan() {
        assertEquals(30, XpRules.DAY_VALID_XP)
        assertEquals(20, XpRules.DAY_COMPLETE_XP)
        assertEquals(20, XpRules.DAY_GOAL_XP)
        assertEquals(75, XpRules.WEEK_UNDER_LIMITS_XP)
        assertEquals(10, XpRules.MIN_GOAL_FOR_BONUS)
    }
}
