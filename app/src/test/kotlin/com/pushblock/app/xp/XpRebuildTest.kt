package com.pushblock.app.xp

import com.pushblock.app.stats.ChallengeEntry
import com.pushblock.app.stats.DayStats
import com.pushblock.app.stats.FrozenDay
import com.pushblock.app.stats.StatsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XpRebuildTest {
    private val frozen = FrozenDay(0, emptyMap(), 50, true, setOf("ig"))
    private val empty = XpLedgerView(emptyList())

    private fun ctx(stats: StatsData, today: Long) = XpContext(stats, today, emptyMap(), false, 50, 50, startDay = 0)

    @Test fun classifyWithoutFreeChallengesIsAllBlock() {
        val d = DayStats(challenges = 2, pushUps = 20, challengeLog = listOf(ChallengeEntry(1, 10), ChallengeEntry(2, 10)))
        assertEquals(listOf(false, false), XpRebuild.classify(d))
    }

    @Test fun classifyOnlyFreeChallengesIsAllFree() {
        val d = DayStats(freeChallenges = 2, freePushUps = 30, pushUps = 30, challengeLog = listOf(ChallengeEntry(1, 10), ChallengeEntry(2, 20)))
        assertEquals(listOf(true, true), XpRebuild.classify(d))
    }

    @Test fun classifyMixedFindsTheSubsetMatchingTheFreeTotals() {
        // 3 défis (10, 25, 10) dont 1 libre de 25 pompes
        val d = DayStats(
            challenges = 2, freeChallenges = 1, freePushUps = 25, pushUps = 45,
            challengeLog = listOf(ChallengeEntry(1, 10), ChallengeEntry(2, 25), ChallengeEntry(3, 10)),
        )
        assertEquals(listOf(false, true, false), XpRebuild.classify(d))
    }

    @Test fun classifyFallsBackToBlockWhenNothingMatches() {
        val d = DayStats(challenges = 1, freeChallenges = 1, freePushUps = 99, challengeLog = listOf(ChallengeEntry(1, 10), ChallengeEntry(2, 20)))
        assertEquals(listOf(false, false), XpRebuild.classify(d))
    }

    @Test fun rebuildProducesTheSameKeysAndAmountsAsTheLiveFlow() {
        val t1 = 1_000_000L
        val t2 = 2_000_000L
        // Jours 100 (libre 60 pompes + bloc 10) et 101 (validé) ; aujourd'hui = 103
        val stats = StatsData(
            mapOf(
                100L to DayStats(
                    challenges = 1, freeChallenges = 1, freePushUps = 60, pushUps = 70,
                    challengeLog = listOf(ChallengeEntry(t1, 60), ChallengeEntry(t2, 10)), frozen = frozen,
                ),
                101L to DayStats(frozen = frozen),
            ),
        )
        val rebuilt = XpRebuild.fromHistory(stats, fromDay = 100, ctx = ctx(stats, 103), ledger = empty)

        // même chose en direct, défi par défi, avec les mêmes instants
        var live = XpLedgerView(emptyList())
        val liveCtx = ctx(stats, 100).copy(goalAtDayStart = 50)
        listOf(true to (t1 to 60), false to (t2 to 10)).forEach { (free, p) ->
            val r = XpEngine.afterChallenge(live, free, p.second, p.first, liveCtx)
            live += r.entries.filter { it.source == XpSource.PUSHUPS_BLOCK || it.source == XpSource.PUSHUPS_FREE }
        }
        val rebuiltPushUps = rebuilt.filter { it.source == XpSource.PUSHUPS_BLOCK || it.source == XpSource.PUSHUPS_FREE }
        assertEquals(live.entries.map { it.key to it.amount }.toSet(), rebuiltPushUps.map { it.key to it.amount }.toSet())

        // jours validés : mêmes clés que le rattrapage direct ; objectif du jour 100 (70 pompes >= 50) reconstruit
        assertTrue(XpEngine.dayValidKey(100) in rebuilt.map { it.key })
        assertTrue(XpEngine.dayValidKey(101) in rebuilt.map { it.key })
        assertTrue(rebuilt.any { it.source == XpSource.DAY_GOAL && it.day == 100L && it.key.startsWith("day_goal:${XpEngine.iso(100)}@") })
    }

    @Test fun rebuildInsertedIntoALiveLedgerCreditsNothingTwice() {
        val t1 = 1_000_000L
        val stats = StatsData(
            mapOf(100L to DayStats(freeChallenges = 1, freePushUps = 30, pushUps = 30, challengeLog = listOf(ChallengeEntry(t1, 30)), frozen = frozen)),
        )
        val rebuilt = XpRebuild.fromHistory(stats, 100, ctx(stats, 102), empty)
        val live = XpLedgerView(rebuilt)
        assertTrue(XpEngine.repetitions(live, true, 30, t1, 100) == null) // le défi est déjà là
        assertTrue(XpEngine.catchUp(live, ctx(stats, 102), 0).isEmpty())
    }

    @Test fun rebuildIgnoresDaysBeforeTheStartDay() {
        val stats = StatsData(mapOf(90L to DayStats(frozen = frozen, challengeLog = listOf(ChallengeEntry(5, 10)), pushUps = 10, challenges = 1)))
        assertTrue(XpRebuild.fromHistory(stats, 100, ctx(stats, 120), empty).isEmpty())
    }

    /**
     * P20 : le journal du jour contient déjà un défi A (60 pompes, 110 XP) absent des statistiques (perdu par P4, par exemple).
     * Rattraper B (60 pompes) doit tenir compte de A : 160 XP cumulées sur 120 pompes, donc 50 pour B (et non 110 « comme sur un journal vide »).
     */
    @Test fun p20_rebuildStartsFromTheRealLedgerNotAnEmptyOne() {
        val a = XpEntry(XpEngine.pushUpsKey(1_000), 100, 1_000, XpSource.PUSHUPS_BLOCK, 110, "POMPE", 60)
        val stats = StatsData(mapOf(100L to DayStats(challenges = 1, pushUps = 60, challengeLog = listOf(ChallengeEntry(2_000, 60)))))
        val ledger = XpLedgerView(listOf(a))
        val missing = XpRebuild.missingChallenges(stats, 100, 100, ledger)
        assertEquals(listOf(XpEngine.pushUpsKey(2_000) to 50), missing.map { it.key to it.amount })
        assertEquals(missing, XpRebuild.fromHistory(stats, 100, ctx(stats, 100), ledger).filter { XpSource.isReps(it.source) })
        // Ce qui est déjà au journal n'est jamais reproposé.
        assertTrue(XpRebuild.missingChallenges(stats, 100, 100, ledger + missing).isEmpty())
    }
}
