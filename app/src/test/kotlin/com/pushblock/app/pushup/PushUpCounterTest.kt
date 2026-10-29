package com.pushblock.app.pushup

import com.pushblock.app.pushup.PoseTestUtils.FRAME_MS
import com.pushblock.app.pushup.PoseTestUtils.feed
import com.pushblock.app.pushup.PoseTestUtils.frame
import com.pushblock.app.pushup.PoseTestUtils.repAngles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PushUpCounterTest {

    private fun absolute() = PushUpCounter(PushUpConfig(detectionMode = RepDetectionMode.ABSOLUTE))

    private fun warmUp(c: PushUpCounter): Long = feed(c, List(10) { 170.0 })

    @Test fun valid_pushups_are_counted() {
        val c = PushUpCounter()
        var t = warmUp(c)
        repeat(3) { t = feed(c, repAngles(), t) }
        assertEquals(3, c.state.count)
        assertEquals(PushUpPhase.UP, c.state.phase)
    }

    @Test fun half_pushup_is_not_counted() {
        val c = absolute()
        var t = warmUp(c)
        // descend seulement à 110° (> 90°) : demi-pompe
        repeat(3) { t = feed(c, repAngles(bottom = 110.0), t) }
        assertEquals(0, c.state.count)
    }

    @Test fun going_down_but_not_all_the_way_up_is_not_counted() {
        val c = absolute()
        var t = warmUp(c)
        t = feed(c, repAngles(top = 130.0, bottom = 60.0), t)  // remonte à 130° seulement
        assertEquals(0, c.state.count)
    }

    @Test fun noise_around_extended_arms_does_not_count() {
        val c = PushUpCounter()
        val rnd = Random(42)
        var t = 0L
        repeat(300) {
            c.process(frame(t, 170.0 + rnd.nextDouble(-10.0, 10.0)))
            t += FRAME_MS
        }
        assertEquals(0, c.state.count)
    }

    @Test fun isolated_outlier_frames_are_smoothed_away() {
        val c = PushUpCounter()
        var t = warmUp(c)
        repeat(20) { i ->
            val angle = if (i % 5 == 0) 40.0 else 170.0  // un frame aberrant sur 5
            c.process(frame(t, angle)); t += FRAME_MS
        }
        assertEquals(0, c.state.count)
    }

    @Test fun noise_during_a_real_pushup_still_counts_once() {
        val c = PushUpCounter()
        val rnd = Random(7)
        var t = warmUp(c)
        for (a in repAngles(down = 20, up = 20)) {
            c.process(frame(t, a + rnd.nextDouble(-6.0, 6.0))); t += FRAME_MS
        }
        assertEquals(1, c.state.count)
    }

    @Test fun standing_cheat_is_never_counted_and_shows_message() {
        val c = PushUpCounter()
        var t = feed(c, List(10) { 170.0 }, standing = true)
        repeat(5) { t = feed(c, repAngles(), t, standing = true) }
        assertEquals(0, c.state.count)
        assertEquals(PushUpPhase.NOT_IN_POSITION, c.state.phase)
        assertEquals("Mets-toi en position de pompe", c.state.message)
    }

    @Test fun leaving_position_mid_rep_does_not_count_when_returning() {
        val c = PushUpCounter()
        var t = warmUp(c)
        t = feed(c, List(15) { 60.0 }, t)               // en bas, en position
        t = feed(c, List(20) { 170.0 }, t, standing = true) // se lève (> tolérance) (debout)
        assertEquals(0, c.state.count)
    }

    @Test fun reps_shorter_than_min_duration_are_not_counted() {
        val rep = repAngles(down = 10, bottomHold = 3, up = 10, topHold = 3)  // ~860 ms
        val strict = PushUpCounter(PushUpConfig(minRepDurationMs = 1500))
        var t = warmUp(strict)
        t = feed(strict, rep, t)
        t = feed(strict, rep, t)
        assertEquals(0, strict.state.count)
        val normal = PushUpCounter()
        t = warmUp(normal)
        feed(normal, rep, t)
        assertEquals(1, normal.state.count)
    }

    @Test fun reps_spaced_over_debounce_are_both_counted() {
        val c = PushUpCounter()
        var t = warmUp(c)
        val rep = repAngles(down = 10, bottomHold = 3, up = 10, topHold = 3)  // ~860 ms
        t = feed(c, rep, t)
        t = feed(c, rep, t)
        assertEquals(2, c.state.count)
    }

    @Test fun hysteresis_between_thresholds_keeps_phase() {
        val c = absolute()
        var t = warmUp(c)
        assertEquals(PushUpPhase.UP, c.state.phase)
        t = feed(c, List(20) { 120.0 }, t)   // zone intermédiaire
        assertEquals(PushUpPhase.UP, c.state.phase)
        t = feed(c, List(10) { 60.0 }, t)
        assertEquals(PushUpPhase.DOWN, c.state.phase)
        t = feed(c, List(20) { 120.0 }, t)   // toujours bas tant que < 155°
        assertEquals(PushUpPhase.DOWN, c.state.phase)
        assertEquals(0, c.state.count)
    }

    @Test fun low_confidence_asks_for_side_view_after_tolerance_and_keeps_count() {
        val c = PushUpCounter()
        var t = warmUp(c)
        t = feed(c, repAngles(), t)
        assertEquals(1, c.state.count)
        // une frame illisible est tolérée : phase conservée
        c.process(frame(t, 170.0, leftLikelihood = 0.2f, rightLikelihood = 0.3f)); t += FRAME_MS
        assertEquals(PushUpPhase.UP, c.state.phase)
        // au-delà de la tolérance (400 ms) : série invalidée, compteur conservé
        repeat(15) { c.process(frame(t, 170.0, leftLikelihood = 0.2f, rightLikelihood = 0.3f)); t += FRAME_MS }
        assertEquals(PushUpPhase.NOT_IN_POSITION, c.state.phase)
        assertEquals(PushUpCounter.MSG_SIDE_VIEW, c.state.message)
        assertEquals(1, c.state.count)
    }

    @Test fun reset_clears_everything() {
        val c = PushUpCounter()
        var t = warmUp(c)
        feed(c, repAngles(), t)
        assertTrue(c.state.count > 0)
        c.reset()
        assertEquals(0, c.state.count)
    }
}
