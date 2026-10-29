package com.pushblock.app.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsDataTest {
    private val today = 20_000L
    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"

    @Test fun records_per_day_and_changes_day() {
        val s = StatsData()
            .addUsage(today, ig, 60_000).addUsage(today, ig, 30_000)
            .addChallenge(today, 10).addEmergency(today)
            .addUsage(today + 1, ig, 5_000).addChallenge(today + 1, 12)
        assertEquals(DayStats(90_000, 1, 10, 1, mapOf(ig to 90_000L)), s.days[today])
        assertEquals(DayStats(5_000, 1, 12, 0, mapOf(ig to 5_000L)), s.days[today + 1])
    }

    @Test fun aggregates_7_and_30_days_with_empty_days() {
        var s = StatsData()
        for (i in 0 until 40) s = s.addUsage(today - i, ig, 60_000).addChallenge(today - i, 10)
        val week = s.lastDays(today, 7)
        assertEquals(7, week.size)
        assertEquals(today - 6, week.first().first)
        assertEquals(today, week.last().first)
        assertEquals(DayStats(7 * 60_000L, 7, 70, 0, mapOf(ig to 7 * 60_000L)), s.totals(today, 7))
        assertEquals(DayStats(30 * 60_000L, 30, 300, 0, mapOf(ig to 30 * 60_000L)), s.totals(today, 30))
        // Jours sans données : zéros, pas de trou.
        val sparse = StatsData().addUsage(today - 3, ig, 1_000)
        assertEquals(7, sparse.lastDays(today, 7).size)
        assertEquals(1_000L, sparse.totals(today, 7).usageMs)
        assertEquals(DayStats(), sparse.today(today))
    }

    @Test fun purges_beyond_90_days() {
        var s = StatsData()
        for (i in 0 until 95) s = s.addUsage(today - 94 + i, ig, 1_000) // ajouts du plus ancien au plus récent
        assertEquals(90, s.days.size)
        assertFalse((today - 90) in s.days)
        assertTrue((today - 89) in s.days)
        assertEquals(setOf(today - 89, today), setOf(s.days.keys.min(), s.days.keys.max()))
        // purge explicite au changement de jour
        assertEquals(1, StatsData(mapOf(today - 200 to DayStats(1, 0, 0, 0), today to DayStats(2, 0, 0, 0))).purge(today).days.size)
    }

    @Test fun encode_decode_roundtrip_ignores_garbage() {
        val s = StatsData().addUsage(today, ig, 1234).addChallenge(today, 10).addEmergency(today - 1)
        assertEquals(s, StatsData.decode(s.encode()))
        assertEquals(s, StatsData.decode(s.encode() + "\nabc;1\n;;;;"))
        assertEquals(StatsData(), StatsData.decode(""))
    }

    @Test fun usage_is_detailed_per_app_and_total_stays_the_sum() {
        val s = StatsData().addUsage(today, ig, 60_000).addUsage(today, tt, 30_000).addUsage(today, ig, 10_000)
        val d = s.today(today)
        assertEquals(100_000L, d.usageMs)
        assertEquals(mapOf(ig to 70_000L, tt to 30_000L), d.perApp)
        assertEquals(StatsData.decode(s.encode()), s)
        // Les totaux sur plusieurs jours fusionnent aussi le détail.
        val two = s.addUsage(today - 1, tt, 5_000)
        assertEquals(mapOf(ig to 70_000L, tt to 35_000L), two.totals(today, 7).perApp)
    }

    @Test fun old_lines_without_per_app_detail_are_still_read_without_losing_totals() {
        val old = StatsData.decode("$today;120000;2;20;1")
        assertEquals(DayStats(120_000L, 2, 20, 1), old.today(today))
        assertTrue(old.today(today).perApp.isEmpty())
    }

    @Test fun screen_time_is_stored_per_app_separately_from_monitored_usage() {
        val s = StatsData().addUsage(today, ig, 60_000).addScreenTime(today, tt, 120_000).addScreenTime(today, tt, 30_000).addScreenTime(today, ig, 10_000)
        val d = s.today(today)
        assertEquals(60_000L, d.usageMs) // le blocage ne voit que les applis surveillées
        assertEquals(mapOf(tt to 150_000L, ig to 10_000L), d.screenPerApp)
        assertEquals(160_000L, d.screenMs)
        assertEquals(320_000L, (d + d).screenMs)
    }

    @Test fun screen_time_roundtrips_and_old_lines_still_load() {
        val s = StatsData().addScreenTime(today, tt, 5_000).addUsage(today - 1, ig, 1_000).addScreenTime(today - 1, ig, 2_000).addUsage(today - 1, tt, 3_000)
        assertEquals(s, StatsData.decode(s.encode()))
        // Jour avec temps d'écran mais sans détail surveillé : le champ vide est conservé.
        assertEquals(5_000L, StatsData.decode(s.encode()).today(today).screenMs)
        assertEquals(emptyMap<String, Long>(), StatsData.decode(s.encode()).today(today).perApp)
        // Anciennes lignes à 5 ou 6 champs : lues, temps d'écran à 0.
        val old = StatsData.decode("$today;120000;2;20;1\n${today - 1};60000;0;0;0;$ig=60000")
        assertEquals(DayStats(120_000L, 2, 20, 1), old.today(today))
        assertEquals(0L, old.today(today - 1).screenMs)
    }
}
