package com.pushblock.app.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class UsageTimerTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val ig = "com.instagram.android"
    private val t0 = LocalDateTime.of(2026, 10, 29, 12, 0, 0).atZone(zone).toInstant().toEpochMilli()
    private var emitted = 0

    private fun timer(ime: Set<String> = setOf("com.google.android.inputmethod.latin")) =
        TimerHarness(zone, isIgnoredPackage = { it in ime }, onBlockRequired = { emitted++ })

    private fun sec(n: Long) = n * 1000

    private fun snap(used: Long, day: Long, threshold: Long) =
        UsageSnapshot(mapOf(ig to used), day, mapOf(ig to threshold), mapOf(ig to 0L))

    @Test fun simple_accumulation() {
        val t = timer()
        t.onForegroundChanged(ig, t0)
        t.onTick(t0 + sec(30))
        assertEquals(sec(30), t.state().usedMs(ig))
        assertTrue(t.state().counting)
    }

    @Test fun switching_app_stops_counting() {
        val t = timer()
        t.onForegroundChanged(ig, t0)
        t.onForegroundChanged("com.android.launcher", t0 + sec(10))
        t.onTick(t0 + sec(60))
        assertEquals(sec(10), t.state().usedMs(ig))
        assertFalse(t.state().counting)
        t.onForegroundChanged(ig, t0 + sec(70))
        t.onTick(t0 + sec(75))
        assertEquals(sec(15), t.state().usedMs(ig))
    }

    @Test fun screen_off_pauses_and_screen_on_resumes() {
        val t = timer()
        t.onForegroundChanged(ig, t0)
        t.onScreenChanged(false, t0 + sec(10))
        t.onTick(t0 + sec(100))
        assertEquals(sec(10), t.state().usedMs(ig))
        t.onScreenChanged(true, t0 + sec(100))
        t.onTick(t0 + sec(105))
        assertEquals(sec(15), t.state().usedMs(ig))
    }

    @Test fun systemui_and_ime_events_do_not_change_foreground() {
        val t = timer()
        t.onForegroundChanged(ig, t0)
        t.onForegroundChanged("com.android.systemui", t0 + sec(5))
        t.onForegroundChanged("com.google.android.inputmethod.latin", t0 + sec(8))
        t.onTick(t0 + sec(20))
        assertEquals(ig, t.state().foregroundPackage)
        assertEquals(sec(20), t.state().usedMs(ig))
        assertTrue(t.state().counting)
    }

    @Test fun midnight_resets_and_only_counts_time_after_midnight() {
        val t = timer()
        val beforeMidnight = LocalDateTime.of(2026, 10, 29, 23, 59, 50).atZone(zone).toInstant().toEpochMilli()
        t.onForegroundChanged(ig, beforeMidnight)
        t.onTick(beforeMidnight + sec(5))
        assertEquals(sec(5), t.state().usedMs(ig))
        t.onTick(beforeMidnight + sec(25)) // 00:00:15 le lendemain
        assertEquals(sec(15), t.state().usedMs(ig))
    }

    @Test fun midnight_clears_block_required() {
        val t = timer()
        t.setThreshold(ig, sec(10), t0)
        t.onForegroundChanged(ig, t0)
        t.onTick(t0 + sec(10))
        assertTrue(t.state().isBlocked(ig))
        t.simulateMidnight(t0 + sec(11))
        assertEquals(0L, t.state().usedMs(ig))
        assertFalse(t.state().isBlocked(ig))
    }

    @Test fun grace_period_suspends_counting() {
        val t = timer()
        t.onForegroundChanged(ig, t0)
        t.setGraceUntil(ig, t0 + sec(60), t0)
        t.onTick(t0 + sec(30))
        assertEquals(0L, t.state().usedMs(ig))
        t.onTick(t0 + sec(70)) // 10 s après la fin de la grâce
        assertEquals(sec(10), t.state().usedMs(ig))
    }

    @Test fun block_required_emitted_once() {
        val t = timer()
        t.setThreshold(ig, sec(10), t0)
        t.onForegroundChanged(ig, t0)
        t.onTick(t0 + sec(9))
        assertFalse(t.state().isBlocked(ig))
        t.onTick(t0 + sec(10))
        t.onTick(t0 + sec(11))
        t.onTick(t0 + sec(50))
        assertTrue(t.state().isBlocked(ig))
        assertEquals(1, emitted)
    }

    @Test fun challenge_success_then_grace_then_cumul_restarts_from_zero() {
        val t = timer()
        t.setThreshold(ig, sec(10), t0)
        t.onForegroundChanged(ig, t0)
        t.onTick(t0 + sec(12))
        assertTrue(t.state().isBlocked(ig))
        // Succès du défi : reset + grâce de 60 s dans le même instant.
        t.resetAfterChallenge(ig, t0 + sec(20))
        t.setGraceUntil(ig, t0 + sec(20) + sec(60), t0 + sec(20))
        t.onTick(t0 + sec(70))
        assertEquals(0L, t.state().usedMs(ig))
        assertFalse(t.state().isBlocked(ig))
        t.onTick(t0 + sec(85)) // 5 s après la fin de la grâce
        assertEquals(sec(5), t.state().usedMs(ig))
    }

    @Test fun force_block_sets_cumul_to_threshold_and_emits_once() {
        val t = timer()
        t.setThreshold(ig, sec(30), t0)
        t.forceBlock(ig, t0)
        assertEquals(sec(30), t.state().usedMs(ig))
        assertTrue(t.state().isBlocked(ig))
        t.forceBlock(ig, t0 + sec(1))
        assertEquals(1, emitted)
    }

    @Test fun reset_after_challenge_clears_and_rearms() {
        val t = timer()
        t.setThreshold(ig, sec(10), t0)
        t.onForegroundChanged(ig, t0)
        t.onTick(t0 + sec(12))
        assertEquals(1, emitted)
        t.resetAfterChallenge(ig, t0 + sec(13))
        assertEquals(0L, t.state().usedMs(ig))
        assertFalse(t.state().isBlocked(ig))
        t.onTick(t0 + sec(23))
        assertTrue(t.state().isBlocked(ig))
        assertEquals(2, emitted)
    }

    @Test fun restore_keeps_usage_same_day_without_reemitting_and_resets_other_day() {
        val t = timer()
        val dayEpoch = LocalDateTime.of(2026, 10, 29, 0, 0).toLocalDate().toEpochDay()
        t.restore(snap(sec(20), dayEpoch, sec(15)), t0)
        assertEquals(sec(20), t.state().usedMs(ig))
        assertTrue(t.state().isBlocked(ig))
        assertEquals(0, emitted)

        val t2 = timer()
        t2.restore(snap(sec(20), dayEpoch - 1, sec(15)), t0)
        assertEquals(0L, t2.state().usedMs(ig))
        assertFalse(t2.state().isBlocked(ig))
    }

    // --- Règle de premier plan, vérification active, keyguard ---

    private val launcher = "com.google.android.apps.nexuslauncher"
    private val launchable = setOf(ig, launcher, "com.android.chrome")
    private var activeWindow: String? = null

    private fun strictTimer() = TimerHarness(
        zone,
        isForegroundCandidate = { it in launchable },
        activeWindowPackage = { activeWindow },
        onBlockRequired = { emitted++ },
    )

    @Test fun non_launchable_overlay_does_not_stop_counting() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        for (p in listOf("com.google.android.as", "com.google.android.gms", "android")) {
            val v = t.onForegroundChanged(p, t0 + sec(5))
            assertFalse(v.accepted)
        }
        t.onTick(t0 + sec(20))
        assertEquals(ig, t.state().foregroundPackage)
        assertEquals(sec(20), t.state().usedMs(ig))
        assertTrue(t.state().counting)
    }

    @Test fun switch_to_other_launchable_app_stops_counting() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        assertTrue(t.onForegroundChanged("com.android.chrome", t0 + sec(10)).accepted)
        t.onTick(t0 + sec(60))
        assertEquals(sec(10), t.state().usedMs(ig))
        assertFalse(t.state().counting)
    }

    @Test fun return_to_launcher_stops_counting() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        assertTrue(t.onForegroundChanged(launcher, t0 + sec(10)).accepted)
        t.onTick(t0 + sec(60))
        assertEquals(sec(10), t.state().usedMs(ig))
        assertFalse(t.state().counting)
    }

    @Test fun active_check_keeps_counting_despite_spurious_event() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        activeWindow = ig
        // Événement parasite d'une appli lançable alors qu'Instagram est toujours la fenêtre active.
        val v = t.onForegroundChanged("com.android.chrome", t0 + sec(5))
        assertFalse(v.accepted)
        t.onTick(t0 + sec(30))
        assertEquals(sec(30), t.state().usedMs(ig))
        assertTrue(t.state().counting)
        activeWindow = null
    }

    @Test fun active_check_on_tick_corrects_foreground() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        activeWindow = launcher
        val v = t.onTick(t0 + sec(10))
        assertTrue(v?.accepted == true)
        assertFalse(t.state().counting)
        assertEquals(sec(10), t.state().usedMs(ig))
        activeWindow = null
    }

    @Test fun locked_screen_suspends_counting() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        t.onKeyguardChanged(true, t0 + sec(10))
        t.onTick(t0 + sec(100))
        assertEquals(sec(10), t.state().usedMs(ig))
        assertFalse(t.state().counting)
        t.onKeyguardChanged(false, t0 + sec(100))
        t.onTick(t0 + sec(105))
        assertEquals(sec(15), t.state().usedMs(ig))
        assertTrue(t.state().counting)
    }

    @Test fun unlock_without_user_present_resumes_on_instagram_event() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        t.onKeyguardChanged(true, t0 + sec(10))
        // Déverrouillage sans USER_PRESENT : le prochain événement d'accessibilité relit l'état réel.
        t.onSystemState(interactive = true, locked = false, now = t0 + sec(100))
        t.onForegroundChanged(ig, t0 + sec(100))
        assertTrue(t.state().counting)
        t.onTick(t0 + sec(105))
        assertEquals(sec(15), t.state().usedMs(ig))
    }

    @Test fun system_state_reread_locks_and_unlocks() {
        val t = strictTimer()
        t.onForegroundChanged(ig, t0)
        t.onSystemState(true, true, t0 + sec(10))
        assertFalse(t.state().counting)
        t.onSystemState(false, true, t0 + sec(20))
        assertFalse(t.state().screenOn)
        t.onSystemState(true, false, t0 + sec(30))
        t.onTick(t0 + sec(32))
        assertEquals(sec(12), t.state().usedMs(ig))
    }

    @Test fun event_log_keeps_last_30_most_recent_first() {
        val log = EventLog()
        for (i in 1..40) log.add(EventLogEntry(i.toLong(), "p$i", null, true, "ok"))
        val snap = log.snapshot()
        assertEquals(30, snap.size)
        assertEquals(40L, snap.first().timeMs)
        assertEquals(11L, snap.last().timeMs)
    }
}
