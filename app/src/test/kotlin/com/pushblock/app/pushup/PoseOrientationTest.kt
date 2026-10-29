package com.pushblock.app.pushup

import com.pushblock.app.pushup.PoseTestUtils.FRAME_MS
import com.pushblock.app.pushup.PoseTestUtils.repAngles
import org.junit.Assert.assertEquals
import org.junit.Test

class PoseOrientationTest {
    @Test fun upright_size_swaps_for_90_and_270() {
        assertEquals(480 to 640, PoseOrientation.uprightSize(640, 480, 90))
        assertEquals(480 to 640, PoseOrientation.uprightSize(640, 480, 270))
        assertEquals(640 to 480, PoseOrientation.uprightSize(640, 480, 0))
        assertEquals(640 to 480, PoseOrientation.uprightSize(640, 480, 180))
        assertEquals(480 to 640, PoseOrientation.uprightSize(640, 480, -90))
    }

    @Test fun mirror_flips_x_only() {
        val l = PoseOrientation.toDisplaySpace(100f, 50f, 0.8f, 480, mirror = true)
        assertEquals(380f, l.x, 1e-6f)
        assertEquals(50f, l.y, 1e-6f)
        assertEquals(0.8f, l.inFrameLikelihood, 1e-6f)
        assertEquals(100f, PoseOrientation.toDisplaySpace(100f, 50f, 0.8f, 480, mirror = false).x, 1e-6f)
    }

    private fun mirrored(f: PoseFrame) = f.copy(landmarks = f.landmarks.mapValues { (_, l) ->
        PoseOrientation.toDisplaySpace(l.x, l.y, l.inFrameLikelihood, 500, mirror = true)
    })

    @Test fun mirrored_frames_give_same_measurement() {
        val calc = PoseAngleCalculator()
        val f = PoseTestUtils.frame(0, 123.0)
        val a = calc.measure(f)!!
        val b = calc.measure(mirrored(f))!!
        assertEquals(a.elbowAngleDeg, b.elbowAngleDeg, 1e-3)
        assertEquals(a.bodyTiltDeg, b.bodyTiltDeg, 1e-3)
        assertEquals(a.bodyAlignmentDeg, b.bodyAlignmentDeg, 1e-3)
    }

    @Test fun mirrored_pushups_are_counted_and_standing_is_rejected() {
        val c = PushUpCounter()
        var t = 0L
        for (a in List(10) { 170.0 } + repAngles() + repAngles()) {
            c.process(mirrored(PoseTestUtils.frame(t, a))); t += FRAME_MS
        }
        assertEquals(2, c.state.count)

        val c2 = PushUpCounter()
        t = 0
        for (a in List(10) { 170.0 } + repAngles()) {
            c2.process(mirrored(PoseTestUtils.frame(t, a, standing = true))); t += FRAME_MS
        }
        assertEquals(0, c2.state.count)
    }
}
