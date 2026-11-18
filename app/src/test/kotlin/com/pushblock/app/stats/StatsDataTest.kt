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

    @Test fun purges_beyond_400_days() {
        var s = StatsData()
        for (i in 0 until 405) s = s.addUsage(today - 404 + i, ig, 1_000) // ajouts du plus ancien au plus récent
        assertEquals(400, s.days.size)
        assertFalse((today - 400) in s.days)
        assertTrue((today - 399) in s.days)
        assertEquals(setOf(today - 399, today), setOf(s.days.keys.min(), s.days.keys.max()))
        // purge explicite au changement de jour
        assertEquals(1, StatsData(mapOf(today - 500 to DayStats(1, 0, 0, 0), today to DayStats(2, 0, 0, 0))).purge(today).days.size)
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

    @Test fun free_challenge_counts_pushups_but_is_not_a_blocking_challenge() {
        val s = StatsData().addChallenge(today, 10).addFreeChallenge(today, 20, 12).addFreeChallenge(today, 10, 5)
        val d = s.today(today)
        assertEquals(1, d.challenges)
        assertEquals(40, d.pushUps)
        assertEquals(DayStats(0, 1, 40, 0, freeChallenges = 2, freePushUps = 30, freeMinutes = 17), d)
        assertEquals(s, StatsData.decode(s.encode()))
    }

    @Test fun other_exercises_are_kept_apart_from_pushups() {
        val s = StatsData().addChallenge(today, 10).addChallenge(today, 15, com.pushblock.app.journey.Exercise.SQUAT)
        val d = s.today(today)
        assertEquals(10, d.pushUps)
        assertEquals(15, d.reps(com.pushblock.app.journey.Exercise.SQUAT))
        assertEquals(10, d.reps(com.pushblock.app.journey.Exercise.POMPE))
        assertEquals(s, StatsData.decode(s.encode()))
    }

    @Test fun older_lines_are_still_read_and_new_fields_default_to_zero() {
        val d = StatsData.decode("20000;1000;2;20;1").today(20_000)
        assertEquals(DayStats(1000, 2, 20, 1), d)
        val withScreen = StatsData.decode("20000;1000;2;20;1;$ig=1000;$ig=5000").today(20_000)
        assertEquals(0, withScreen.freeChallenges)
        assertEquals(5000L, withScreen.screenMs)
        // Défi libre sans détail par appli : champs vides conservés pour garder les positions.
        val onlyFree = StatsData().addFreeChallenge(20_000, 10, 5)
        assertEquals("20000;0;0;10;0;;;1,10,5", onlyFree.encode())
        assertEquals(onlyFree, StatsData.decode(onlyFree.encode()))
    }

    private val utc = java.time.ZoneOffset.UTC
    private fun ms(day: Long, h: Int, min: Int = 0) = day * 86_400_000L + h * 3_600_000L + min * 60_000L

    @Test fun usage_is_split_across_hours() {
        // 90 min se terminant à 10 h 30 : 30 min à 9 h, 60 min à 10 h… non : 10 h 30 - 90 min = 9 h 00 → 60 min à 9 h, 30 min à 10 h.
        val s = StatsData().addScreenTime(today, ig, 90 * 60_000L, ms(today, 10, 30), utc)
        assertEquals(mapOf(9 to 3_600_000L, 10 to 1_800_000L), s.today(today).screenHours)
        assertEquals(90 * 60_000L, s.today(today).screenMs)
    }

    @Test fun usage_before_midnight_is_clamped_to_its_day() {
        // 30 min comptés à 00 h 10 du lendemain mais attribués à la veille : seule la partie avant minuit a une heure.
        val s = StatsData().addScreenTime(today, ig, 30 * 60_000L, ms(today + 1, 0, 10), utc)
        assertEquals(mapOf(23 to 1_200_000L), s.today(today).screenHours.mapValues { it.value })
        // la partie [23 h 40, 00 h 00] vaut 20 min
    }

    @Test fun app_hours_and_challenge_log_roundtrip() {
        val s = StatsData().addUsage(today, ig, 600_000L, ms(today, 8, 10), utc).addChallenge(today, 10, atMs = ms(today, 8, 5))
            .addFreeChallenge(today, 20, 5, ms(today, 14))
        assertEquals(mapOf(8 to 600_000L), s.today(today).appHours[ig])
        assertEquals(listOf(ChallengeEntry(ms(today, 8, 5), 10), ChallengeEntry(ms(today, 14), 20)), s.today(today).challengeLog)
        assertEquals(s, StatsData.decode(s.encode()))
    }

    @Test fun freeze_keeps_past_limits_and_skips_today() {
        val s = StatsData().addUsage(today - 1, ig, 40 * 60_000L).addUsage(today, ig, 1_000)
        val limits = mapOf(ig to 30 * 60_000L)
        val frozen = s.freezeBefore(today, 3 * 3_600_000L, limits, 150) { d, l -> d.perApp.none { (p, v) -> l[p]?.let { v >= it } == true } }
        assertEquals(FrozenDay(3 * 3_600_000L, limits, 150, false), frozen.days[today - 1]!!.frozen)
        assertEquals(null, frozen.days[today]!!.frozen)
        // déjà figé : un second passage avec d'autres limites ne change rien
        val again = frozen.freezeBefore(today, 1L, emptyMap(), 1) { _, _ -> true }
        assertEquals(frozen, again)
        assertEquals(frozen, StatsData.decode(frozen.encode()))
    }

    /** P4 : le disque et ce qui a été compté pendant le chargement sont fusionnés jour par jour (rien de perdu, rien de compté deux fois). */
    @Test fun p4_merge_sums_day_by_day_and_keeps_the_frozen_verdict() {
        val f = FrozenDay(1L, mapOf(ig to 900_000L), 50, true, setOf(ig))
        val disk = StatsData()
            .addUsage(today - 10, ig, 420_000).addUsage(today, ig, 60_000).addChallenge(today, 10, atMs = 2_000)
            .let { StatsData(it.days + (today - 10 to it.days.getValue(today - 10).copy(frozen = f))) }
        val mem = StatsData().addScreenTime(today, tt, 1_000).addUsage(today, ig, 5_000).addFreeChallenge(today, 20, 5, atMs = 1_000)
        val merged = disk.mergedWith(mem)
        assertEquals(disk.days[today - 10], merged.days[today - 10])
        val d = merged.days.getValue(today)
        assertEquals(65_000L, d.usageMs)
        assertEquals(mapOf(ig to 65_000L), d.perApp)
        assertEquals(1_000L, d.screenMs)
        assertEquals(30, d.pushUps)
        assertEquals(1, d.challenges)
        assertEquals(1, d.freeChallenges)
        assertEquals(listOf(ChallengeEntry(1_000, 20), ChallengeEntry(2_000, 10)), d.challengeLog)
        assertEquals(merged, StatsData.decode(merged.encode()))
        assertEquals(disk, disk.mergedWith(StatsData()))
        assertEquals(mem, StatsData().mergedWith(mem))
    }

    /**
     * Phase 4b (Q41) : durée sans surveillance en 14ᵉ champ, seulement si non nulle. Une ligne à 13 champs (sans coupure) et une à 14 sont
     * relues, `frozen` vide ou non ; applis éligibles intactes.
     */
    @Test fun q41_ligne_a_13_et_14_champs() {
        val f = FrozenDay(1L, mapOf(ig to 900_000L), 50, true, setOf(ig, tt))
        val thirteen = "${today - 1};60000;0;0;0;$ig=60000;;;;;;;1|50|1|$ig=900000|$ig,$tt"
        assertEquals(13, thirteen.split(';').size)
        val old = StatsData.decode(thirteen).days.getValue(today - 1)
        assertEquals(f, old.frozen)
        assertEquals(0L, old.unmonitoredMs)
        assertEquals("sans coupure : 13 champs, comme avant", thirteen, StatsData(mapOf(today - 1 to old)).encode())
        // 14 champs, `frozen` présent : coupure relue, applis éligibles intactes.
        val cut = StatsData(mapOf(today - 1 to old.copy(unmonitoredMs = 960_000L)))
        val line = cut.encode()
        assertEquals(14, line.split(';').size)
        assertEquals(cut, StatsData.decode(line))
        assertEquals(setOf(ig, tt), StatsData.decode(line).days.getValue(today - 1).frozen!!.eligibleApps)
        // 14 champs, `frozen` vide (jour en cours) : sa place est gardée.
        val open = StatsData().addUsage(today, ig, 5_000).addUnmonitored(today, 20_000L)
        assertEquals("", open.encode().split(';')[12])
        assertEquals(open, StatsData.decode(open.encode()))
        assertEquals(20_000L, StatsData.decode(open.encode()).days.getValue(today).unmonitoredMs)
        // Une ligne vide (Q34, `touch`) est gardée, sans rien d'autre.
        val touched = StatsData().touch(today)
        assertEquals("$today;0;0;0;0", touched.encode())
        assertEquals(touched, StatsData.decode(touched.encode()))
        assertEquals("touch n'écrase jamais une ligne", open, open.touch(today))
    }
}
