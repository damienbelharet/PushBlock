package com.pushblock.app.pushup

import com.pushblock.app.pushup.PoseTestUtils.frame
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/** Séries rapides (profil) : 25 FPS, bruit gaussien-ish et frames hors position en bas de la pompe. */
class FastPushUpSeriesTest {
    private val frameMs = 40L  // 25 FPS

    /** Retourne le compteur final. [dropout] = frames "debout" (hors position) autour du creux de chaque rep. */
    private fun runSeries(
        repMs: Int, reps: Int = 10, noiseDeg: Double = 4.0, dropoutFrames: Int = 0,
        config: PushUpConfig = PushUpConfig(), seed: Int = 1,
    ): PushUpCounter {
        val c = PushUpCounter(config)
        val rnd = Random(seed)
        var t = 0L
        repeat(15) { c.process(frame(t, 170.0 + rnd.nextDouble(-noiseDeg, noiseDeg))); t += frameMs }
        val perRep = repMs / frameMs.toInt()
        repeat(reps) {
            for (i in 0 until perRep) {
                // sinusoïde 170° (haut) -> 60° (bas) -> 170°
                val angle = 115.0 + 55.0 * cos(2 * PI * i / perRep)
                val bottomIdx = perRep / 2
                val out = dropoutFrames > 0 && i in (bottomIdx - dropoutFrames / 2) until (bottomIdx - dropoutFrames / 2 + dropoutFrames)
                c.process(frame(t, angle + rnd.nextDouble(-noiseDeg, noiseDeg), standing = out)); t += frameMs
            }
        }
        repeat(10) { c.process(frame(t, 170.0 + rnd.nextDouble(-noiseDeg, noiseDeg))); t += frameMs }
        return c
    }

    @Test fun ten_reps_at_each_speed_with_noise() {
        for (ms in listOf(800, 1000, 1200)) for (seed in 1..5) {
            assertEquals("repMs=$ms seed=$seed", 10, runSeries(ms, seed = seed).state.count)
        }
    }

    @Test fun ten_reps_with_frames_out_of_position_at_bottom() {
        for (ms in listOf(800, 1000, 1200)) for (drop in listOf(2, 4, 6)) for (seed in 1..3) {
            val c = runSeries(ms, dropoutFrames = drop, seed = seed)
            assertEquals("repMs=$ms drop=$drop seed=$seed", 10, c.state.count)
        }
    }

    @Test fun absolute_mode_also_counts_fast_series() {
        val cfg = PushUpConfig(detectionMode = RepDetectionMode.ABSOLUTE)
        for (ms in listOf(1000, 1200)) assertEquals(10, runSeries(ms, config = cfg).state.count)
    }

    @Test fun out_of_position_longer_than_tolerance_invalidates_the_rep() {
        // 12 frames (480 ms) debout au creux > 400 ms : la phase DOWN est perdue, rien n'est compté.
        val c = runSeries(1200, reps = 3, dropoutFrames = 12)
        assertEquals(0, c.state.count)
    }

    @Test fun tolerance_is_adjustable() {
        val cfg = PushUpConfig(positionToleranceMs = 1000)
        assertEquals(3, runSeries(1200, reps = 3, dropoutFrames = 12, config = cfg).state.count)
    }

    @Test fun short_alignment_dip_does_not_lose_down_phase() {
        val c = PushUpCounter()
        var t = 0L
        repeat(10) { c.process(frame(t, 170.0)); t += frameMs }
        repeat(8) { c.process(frame(t, 60.0)); t += frameMs }
        assertEquals(PushUpPhase.DOWN, c.state.phase)
        repeat(5) { c.process(frame(t, 60.0, standing = true)); t += frameMs }  // 200 ms hors position
        assertEquals(PushUpPhase.DOWN, c.state.phase)
        repeat(12) { c.process(frame(t, 170.0)); t += frameMs }
        assertEquals(1, c.state.count)
    }

    @Test fun side_stays_locked_when_other_side_becomes_more_confident() {
        val c = PushUpCounter()
        var t = 0L
        // gauche verrouillé (0.9 > 0.8). Puis la droite devient "meilleure" mais son angle est faux (100°).
        repeat(10) { c.process(frame(t, 170.0, leftLikelihood = 0.9f, rightLikelihood = 0.8f)); t += frameMs }
        assertEquals(BodySide.LEFT, c.state.side)
        repeat(3) {
            for (a in PoseTestUtils.repAngles(down = 12, bottomHold = 3, up = 12, topHold = 3)) {
                c.process(frame(t, a, leftLikelihood = 0.85f, rightLikelihood = 0.95f, rightElbowAngle = 100.0))
                t += frameMs
            }
        }
        assertEquals(BodySide.LEFT, c.state.side)
        assertEquals(3, c.state.count)
    }

    @Test fun side_switches_after_lock_delay_when_current_side_lost() {
        val c = PushUpCounter()
        var t = 0L
        repeat(10) { c.process(frame(t, 170.0, leftLikelihood = 0.9f, rightLikelihood = 0.8f)); t += frameMs }
        assertEquals(BodySide.LEFT, c.state.side)
        // gauche perdu 300 ms : on reste sur la gauche (frames ignorées)
        repeat(7) { c.process(frame(t, 170.0, leftLikelihood = 0.1f, rightLikelihood = 0.9f)); t += frameMs }
        assertEquals(BodySide.LEFT, c.state.side)
        // au-delà de 500 ms : bascule sur la droite
        repeat(10) { c.process(frame(t, 170.0, leftLikelihood = 0.1f, rightLikelihood = 0.9f)); t += frameMs }
        assertEquals(BodySide.RIGHT, c.state.side)
    }

    @Test fun relative_amplitude_counts_reps_that_never_reach_fixed_thresholds() {
        // 150° -> 90° -> 150° (jamais 155° ni < 90° net) : refusé en ABSOLUTE, accepté en RELATIVE (60° > 50°).
        fun run(mode: RepDetectionMode): Int {
            val c = PushUpCounter(PushUpConfig(detectionMode = mode, upAngleDeg = 140.0))
            var t = 0L
            repeat(8) { c.process(frame(t, 150.0)); t += frameMs }
            repeat(3) {
                for (a in PoseTestUtils.repAngles(top = 150.0, bottom = 98.0, down = 12, bottomHold = 3, up = 12, topHold = 3)) {
                    c.process(frame(t, a)); t += frameMs
                }
            }
            return c.state.count
        }
        assertEquals(3, run(RepDetectionMode.RELATIVE))
        assertEquals(0, run(RepDetectionMode.ABSOLUTE))
    }
}
