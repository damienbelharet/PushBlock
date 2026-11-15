package com.pushblock.app.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Temps d'écran total : cumul par appli, exclusions, écran/verrouillage, minuit, horloge modifiée. */
class ScreenTimeTrackerTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val min = 60_000L
    private val yt = "com.google.android.youtube"
    private val ig = "com.instagram.android"
    private val launcher = "com.google.android.apps.nexuslauncher"
    private val self = "com.pushblock.app"

    private fun at(d: Int, h: Int, m: Int, s: Int = 0) =
        LocalDateTime.of(2026, 10, d, h, m, s).atZone(zone).toInstant().toEpochMilli()

    private fun day(d: Int) = LocalDateTime.of(2026, 10, d, 12, 0).atZone(zone).toLocalDate().toEpochDay()

    private var elapsed = 9_000_000L
    private val recorded = mutableMapOf<Pair<Long, String>, Long>()
    private val logs = mutableListOf<String>()

    private fun tracker() = ScreenTimeHarness(
        zone, isExcluded = { it == launcher || it == self }, elapsedNow = { elapsed }, onLog = { logs += it },
        onUsage = { d, p, ms -> recorded.merge(d to p, ms, Long::plus) },
    )

    private fun ScreenTimeHarness.at(fg: String?, now: Long, on: Boolean = true, locked: Boolean = false) = sync(fg, on, locked, now)

    /** Fait passer [ms] de temps réel (horloge murale et elapsedRealtime cohérentes). */
    private fun advance(ms: Long) { elapsed += ms }

    @Test fun accumulates_per_app_at_each_change() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        advance(5 * min); t.at(ig, t0 + 5 * min)
        advance(2 * min); t.at(yt, t0 + 7 * min)
        advance(3 * min); t.at(null, t0 + 10 * min)
        assertEquals(mapOf((day(29) to yt) to 8 * min, (day(29) to ig) to 2 * min), recorded)
    }

    @Test fun no_time_is_added_without_an_event() {
        val t = tracker()
        t.at(yt, at(29, 10, 0))
        advance(60 * min) // aucune synchronisation : rien n'est compté, pas de tick permanent
        assertTrue(recorded.isEmpty())
        assertTrue(t.counting)
    }

    @Test fun launcher_and_pushblock_are_excluded() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(launcher, t0)
        advance(10 * min); t.at(self, t0 + 10 * min)
        advance(10 * min); t.at(yt, t0 + 20 * min)
        assertTrue(recorded.isEmpty())
        advance(4 * min); t.at(launcher, t0 + 24 * min)
        assertEquals(mapOf((day(29) to yt) to 4 * min), recorded)
        assertFalse(t.counting)
    }

    @Test fun screen_off_stops_counting_and_resumes_on() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        advance(min); t.at(yt, t0 + min, on = false)
        assertFalse(t.counting)
        advance(30 * min); t.at(yt, t0 + 31 * min, on = true)
        advance(2 * min); t.at(yt, t0 + 33 * min)
        assertEquals(3 * min, recorded.getValue(day(29) to yt))
    }

    @Test fun locked_screen_is_not_counted() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        advance(min); t.at(yt, t0 + min, locked = true)
        advance(20 * min); t.at(yt, t0 + 21 * min, locked = false)
        advance(min); t.at(null, t0 + 22 * min)
        assertEquals(2 * min, recorded.getValue(day(29) to yt))
    }

    @Test fun service_stop_does_not_catch_up() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        advance(min); t.at(null, t0 + min) // service arrêté : premier plan inconnu
        advance(60 * min); t.at(yt, t0 + 61 * min) // reconnexion
        advance(min); t.at(null, t0 + 62 * min)
        assertEquals(2 * min, recorded.getValue(day(29) to yt))
    }

    @Test fun real_midnight_splits_between_the_two_days() {
        val t = tracker()
        val t0 = at(29, 23, 58)
        t.at(yt, t0)
        advance(5 * min); t.at(yt, at(30, 0, 3))
        advance(min); t.at(null, at(30, 0, 4))
        assertEquals(2 * min, recorded.getValue(day(29) to yt))
        assertEquals(4 * min, recorded.getValue(day(30) to yt))
        assertTrue(logs.isEmpty())
    }

    @Test fun midnight_with_screen_off_counts_nothing() {
        val t = tracker()
        t.at(yt, at(29, 23, 58))
        advance(min); t.at(yt, at(29, 23, 59), on = false)
        advance(10 * min); t.at(yt, at(30, 0, 9), on = false)
        assertEquals(mapOf((day(29) to yt) to min), recorded)
    }

    @Test fun clock_moved_forward_does_not_inflate_or_split() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        // L'horloge murale avance d'un jour pendant que 10 s réelles passent : durée = elapsedRealtime, aucun découpage.
        // Phase 3 : le jour n'est plus adopté (heure du téléphone ignorée, R2) : tout reste au jour de confiance, le 29.
        advance(10_000L); t.at(yt, t0 + 24 * 60 * min)
        advance(10_000L); t.at(null, t0 + 24 * 60 * min + 10_000L)
        assertEquals(mapOf((day(29) to yt) to 20_000L), recorded)
        assertEquals(1, logs.size)
    }

    @Test fun clock_moved_back_counts_real_duration_only() {
        val t = tracker()
        val t0 = at(29, 10, 0)
        t.at(yt, t0)
        advance(30_000L); t.at(yt, t0 - 3 * 24 * 60 * min)
        advance(30_000L); t.at(null, t0 - 3 * 24 * 60 * min + 30_000L)
        assertEquals(60_000L, recorded.values.sum())
        assertEquals(1, logs.size)
    }

    /** Phase 3 (§15.7) : le jour adopté est celui de la borne basse (29 à 23 h + 1 s), pas le jour mural. */
    @Test fun elapsed_going_backwards_after_reboot_counts_nothing_but_adopts_the_day() {
        val t = tracker()
        t.at(yt, at(29, 23, 0))
        elapsed = 1_000L // redémarrage
        t.at(yt, at(30, 8, 0))
        advance(min); t.at(null, at(30, 8, 1))
        assertEquals(mapOf((day(29) to yt) to min), recorded)
    }
}
