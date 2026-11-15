package com.pushblock.app.usage

import com.pushblock.app.block.BlockConfig
import com.pushblock.app.block.BlockController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Anti-contournement de l'horloge et déblocages d'urgence. */
class ClockEmergencyTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val ig = "com.instagram.android"
    private val min = 60_000L
    private fun at(d: Int, h: Int, m: Int, s: Int = 0) =
        LocalDateTime.of(2026, 10, d, h, m, s).atZone(zone).toInstant().toEpochMilli()

    private var elapsed = 5_000_000L
    private val logs = mutableListOf<String>()

    private fun timer() = TimerHarness(zone, elapsedNow = { elapsed }, onLog = { logs += it })

    /** Cumul de 5 min (jour 29, 23:50 -> 23:55), puis l'appli surveillée quitte le premier plan. */
    private fun usedFiveMinutes(t: TimerHarness): Long {
        val start = at(29, 23, 50)
        t.onForegroundChanged(ig, start)
        elapsed += 5 * min
        t.onForegroundChanged("launcher", start + 5 * min)
        assertEquals(5 * min, t.state().usedMs(ig))
        return start + 5 * min
    }

    @Test fun normal_midnight_resets() {
        val t = timer()
        val now = usedFiveMinutes(t)
        t.setThreshold(ig, 5 * min, now) // cumul = seuil : l'appli est bloquée, l'urgence est possible
        t.useEmergency(ig, now, 5 * min)
        elapsed += 10 * min
        t.onTick(at(30, 0, 5)) // 10 min réelles de part et d'autre
        assertEquals(0L, t.state().usedMs(ig))
        assertEquals(2, t.state().emergencyLeft)
        assertTrue(logs.isEmpty())
    }

    @Test fun clock_moved_forward_past_midnight_does_not_reset() {
        val t = timer()
        val now = usedFiveMinutes(t)
        t.setThreshold(ig, 5 * min, now)
        t.useEmergency(ig, now, 0L)
        elapsed += 1_000 // 1 s réelle...
        t.onTick(at(30, 5, 0)) // ...mais l'heure murale saute de ~5 h
        assertEquals(5 * min, t.state().usedMs(ig))
        assertEquals(1, t.state().emergencyLeft)
        assertEquals(1, logs.size)
        assertTrue(logs[0].contains("horloge modifiée"))
        // Le jour a été adopté sans remise : le prochain vrai minuit remet à zéro.
        elapsed += 19 * 60 * min
        t.onTick(at(31, 0, 1))
        assertEquals(0L, t.state().usedMs(ig))
        assertEquals(2, t.state().emergencyLeft)
    }

    @Test fun clock_moved_backward_does_not_reset_either() {
        val t = timer()
        usedFiveMinutes(t)
        elapsed += 1_000
        t.onTick(at(28, 12, 0))
        assertEquals(5 * min, t.state().usedMs(ig))
        assertEquals(1, logs.size)
    }

    /**
     * Phase 3 (§15.7) : redémarrage + heure réseau → remise à zéro. Après un redémarrage, l'heure du téléphone n'est plus crue
     * (borne basse) : c'est l'heure réseau qui confirme le nouveau jour.
     */
    @Test fun reboot_then_new_day_resets() {
        val t = timer()
        val day = at(29, 12, 0)
        val dayEpoch = java.time.Instant.ofEpochMilli(day).atZone(zone).toLocalDate().toEpochDay()
        // Dernière sauvegarde la veille au soir, elapsedRealtime à 9 000 000 ; après le redémarrage il repart de 60 000.
        val snap = UsageSnapshot(mapOf(ig to 5 * min), dayEpoch, mapOf(ig to 15 * min), mapOf(ig to 0L), at(29, 23, 0), 9_000_000L, 0, 2)
        elapsed = 60_000L
        t.clock.networkMs = at(30, 7, 0)
        t.restore(snap, at(30, 7, 0))
        assertEquals(0L, t.state().usedMs(ig))
        assertEquals(2, t.state().emergencyLeft)
        assertTrue(logs.isEmpty())
    }

    /** Phase 3 (§15.7) : même redémarrage sans heure réseau → borne basse (29 à 23 h 01) : minuit n'est pas passé, rien remis. */
    @Test fun reboot_without_network_resets_nothing() {
        val t = timer()
        val dayEpoch = java.time.Instant.ofEpochMilli(at(29, 12, 0)).atZone(zone).toLocalDate().toEpochDay()
        val snap = UsageSnapshot(mapOf(ig to 5 * min), dayEpoch, mapOf(ig to 15 * min), mapOf(ig to 0L), at(29, 23, 0), 9_000_000L, 0, 2)
        elapsed = 60_000L
        t.restore(snap, at(30, 7, 0))
        assertEquals(5 * min, t.state().usedMs(ig))
        assertEquals(0, t.state().emergencyLeft)
        assertEquals(dayEpoch, t.snapshot().dayEpoch)
    }

    @Test fun restore_with_clock_changed_without_reboot_does_not_reset() {
        val t = timer()
        val dayEpoch = java.time.Instant.ofEpochMilli(at(29, 12, 0)).atZone(zone).toLocalDate().toEpochDay()
        val snap = UsageSnapshot(mapOf(ig to 5 * min), dayEpoch, mapOf(ig to 15 * min), mapOf(ig to 0L), at(29, 23, 0), 9_000_000L, 0, 2)
        elapsed = 9_000_000L + 1_000 // pas de redémarrage, 1 s réelle
        t.restore(snap, at(30, 7, 0)) // mais 8 h d'horloge murale
        assertEquals(5 * min, t.state().usedMs(ig))
        assertEquals(0, t.state().emergencyLeft)
        assertEquals(1, logs.size)
    }

    @Test fun emergencies_decrement_floor_at_zero_and_reload_at_midnight() {
        val t = timer()
        val now = at(29, 12, 0)
        t.forceBlock(ig, now)
        assertEquals(2, t.state().emergencyLeft)
        assertTrue(t.useEmergency(ig, now, 5 * min))
        assertTrue(t.useEmergency(ig, now, 5 * min))
        assertFalse(t.useEmergency(ig, now, 5 * min))
        assertEquals(0, t.state().emergencyLeft)
        t.reloadEmergencies(now)
        assertEquals(2, t.state().emergencyLeft)
        t.useEmergency(ig, now, 5 * min)
        elapsed += 13 * 60 * min
        t.onTick(at(30, 1, 0))
        assertEquals(2, t.state().emergencyLeft)
    }

    @Test fun emergency_is_grace_without_reset_then_block_returns() {
        val t = timer()
        t.setThreshold(ig, min, at(29, 12, 0))
        t.onForegroundChanged(ig, at(29, 12, 0))
        elapsed += min
        t.onTick(at(29, 12, 1))
        assertTrue(t.state().isBlocked(ig))

        val now = at(29, 12, 1)
        assertTrue(t.useEmergency(ig, now, 5 * min))
        assertEquals(min, t.state().usedMs(ig)) // cumul conservé
        assertTrue(t.state().isBlocked(ig))
        // Phase 3 : grâce en elapsedRealtime (§15.5), même scénario.
        assertFalse(BlockController.shouldLaunch(ig, t.state().blocked, t.state().graceEndElapsed(ig), elapsed + 2 * min, false))
        elapsed += 2 * min
        t.onTick(at(29, 12, 3))
        assertEquals(min, t.state().usedMs(ig)) // minuteur suspendu pendant la grâce
        // Fin des 5 min : le blocage est de nouveau requis.
        elapsed += 4 * min
        t.onTick(at(29, 12, 7))
        assertTrue(BlockController.shouldLaunch(ig, t.state().blocked, t.state().graceEndElapsed(ig), elapsed, false))
    }

    @Test fun default_grace_is_zero() {
        assertEquals(0L, BlockConfig().graceMs)
        assertEquals(0L, BlockConfig.DEFAULT_GRACE_MS)
        assertEquals(5 * min, BlockConfig().emergencyMs)
    }

    @Test fun default_packages_include_instagram_lite() {
        assertTrue("com.instagram.lite" in TimerHarness().state().packages)
        assertTrue(ig in TimerHarness().state().packages)
    }
}
