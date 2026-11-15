package com.pushblock.app.usage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Compteur de défis réussis du jour : remise au vrai minuit seulement, urgences sans effet. */
class ChallengesTodayTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val min = 60_000L
    private fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 10, d, h, m).atZone(zone).toInstant().toEpochMilli()

    private val ig = "com.instagram.android"
    private var elapsed = 5_000_000L
    private fun timer() = TimerHarness(zone, elapsedNow = { elapsed })

    @Test fun completed_challenges_are_counted() {
        val t = timer()
        t.completeChallenge(ig, at(29, 10, 0))
        t.completeChallenge(ig, at(29, 11, 0))
        assertEquals(2, t.state().challengesToday)
    }

    @Test fun emergency_does_not_count() {
        val t = timer()
        t.forceBlock(ig, at(29, 10, 0))
        t.useEmergency(ig, at(29, 10, 0), 5 * min)
        assertEquals(0, t.state().challengesToday)
        t.completeChallenge(ig, at(29, 10, 1))
        t.forceBlock(ig, at(29, 10, 2))
        t.useEmergency(ig, at(29, 10, 2), 5 * min)
        assertEquals(1, t.state().challengesToday)
    }

    @Test fun reset_at_real_midnight() {
        val t = timer()
        t.completeChallenge(ig, at(29, 23, 50))
        elapsed += 20 * min
        t.refresh(at(30, 0, 10))
        assertEquals(0, t.state().challengesToday)
    }

    @Test fun not_reset_when_clock_is_changed() {
        val t = timer()
        t.completeChallenge(ig, at(29, 23, 50))
        elapsed += 1_000 // 1 s réelle, mais l'heure murale saute au lendemain
        t.refresh(at(30, 5, 0))
        assertEquals(1, t.state().challengesToday)
    }

    @Test fun survives_snapshot_and_resets_if_new_day() {
        val t = timer()
        t.completeChallenge(ig, at(29, 10, 0))
        val snap = t.snapshot()
        val same = timer().also { it.restore(snap, at(29, 12, 0)) }
        assertEquals(1, same.state().challengesToday)
        elapsed = 60_000L // redémarrage : elapsedRealtime repart de zéro
        // Phase 3 : après un redémarrage, le nouveau jour doit être confirmé (ici par l'heure réseau), sinon borne basse.
        val next = timer().also { it.clock.networkMs = at(30, 8, 0); it.restore(snap, at(30, 8, 0)) }
        assertEquals(0, next.state().challengesToday)
    }
}
