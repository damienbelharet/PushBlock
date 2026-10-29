package com.pushblock.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsDataTest {
    private val today = 20_000L

    @Test fun records_per_day_and_changes_day() {
        val s = StatsData()
            .addUsage(today, 60_000).addUsage(today, 30_000)
            .addChallenge(today, 10).addEmergency(today)
            .addUsage(today + 1, 5_000).addChallenge(today + 1, 12)
        assertEquals(DayStats(90_000, 1, 10, 1), s.days[today])
        assertEquals(DayStats(5_000, 1, 12, 0), s.days[today + 1])
    }

    @Test fun aggregates_7_and_30_days_with_empty_days() {
        var s = StatsData()
        for (i in 0 until 40) s = s.addUsage(today - i, 60_000).addChallenge(today - i, 10)
        val week = s.lastDays(today, 7)
        assertEquals(7, week.size)
        assertEquals(today - 6, week.first().first)
        assertEquals(today, week.last().first)
        assertEquals(DayStats(7 * 60_000L, 7, 70, 0), s.totals(today, 7))
        assertEquals(DayStats(30 * 60_000L, 30, 300, 0), s.totals(today, 30))
        // Jours sans données : zéros, pas de trou.
        val sparse = StatsData().addUsage(today - 3, 1_000)
        assertEquals(7, sparse.lastDays(today, 7).size)
        assertEquals(1_000L, sparse.totals(today, 7).usageMs)
        assertEquals(DayStats(), sparse.today(today))
    }

    @Test fun purges_beyond_90_days() {
        var s = StatsData()
        for (i in 0 until 95) s = s.addUsage(today - 94 + i, 1_000) // ajouts du plus ancien au plus récent
        assertEquals(90, s.days.size)
        assertFalse((today - 90) in s.days)
        assertTrue((today - 89) in s.days)
        assertEquals(setOf(today - 89, today), setOf(s.days.keys.min(), s.days.keys.max()))
        // purge explicite au changement de jour
        assertEquals(1, StatsData(mapOf(today - 200 to DayStats(1, 0, 0, 0), today to DayStats(2, 0, 0, 0))).purge(today).days.size)
    }

    @Test fun encode_decode_roundtrip_ignores_garbage() {
        val s = StatsData().addUsage(today, 1234).addChallenge(today, 10).addEmergency(today - 1)
        assertEquals(s, StatsData.decode(s.encode()))
        assertEquals(s, StatsData.decode(s.encode() + "\nabc;1\n;;;;"))
        assertEquals(StatsData(), StatsData.decode(""))
    }
}
