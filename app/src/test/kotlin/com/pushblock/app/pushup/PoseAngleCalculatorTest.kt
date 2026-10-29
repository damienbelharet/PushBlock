package com.pushblock.app.pushup

import com.pushblock.app.pushup.PoseTestUtils.frame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseAngleCalculatorTest {
    private val calc = PoseAngleCalculator()

    private fun lm(x: Float, y: Float) = Landmark(x, y, 1f)

    @Test fun angle_straight_is_180() =
        assertEquals(180.0, calc.angle(lm(0f, 0f), lm(1f, 0f), lm(2f, 0f)), 1e-6)

    @Test fun angle_right_is_90() =
        assertEquals(90.0, calc.angle(lm(0f, 1f), lm(0f, 0f), lm(1f, 0f)), 1e-6)

    @Test fun angle_is_symmetric_and_in_range() {
        val a = calc.angle(lm(0f, 1f), lm(0f, 0f), lm(1f, 0f))
        val b = calc.angle(lm(1f, 0f), lm(0f, 0f), lm(0f, 1f))
        assertEquals(a, b, 1e-9)
    }

    @Test fun measure_returns_elbow_angle_in_pushup_position() {
        val m = calc.measure(frame(0, 120.0))
        assertNotNull(m)
        assertEquals(120.0, m!!.elbowAngleDeg, 0.5)
        assertTrue(m.isInPushUpPosition)
    }

    @Test fun picks_side_with_best_likelihood() {
        val f = frame(0, 90.0, leftLikelihood = 0.95f, rightLikelihood = 0.7f, rightElbowAngle = 170.0)
        val m = calc.measure(f)!!
        assertEquals(BodySide.LEFT, m.side)
        assertEquals(90.0, m.elbowAngleDeg, 0.5)

        val f2 = frame(0, 90.0, leftLikelihood = 0.7f, rightLikelihood = 0.95f, rightElbowAngle = 170.0)
        val m2 = calc.measure(f2)!!
        assertEquals(BodySide.RIGHT, m2.side)
        assertEquals(170.0, m2.elbowAngleDeg, 0.5)
    }

    @Test fun returns_null_when_no_side_reaches_threshold() {
        assertNull(calc.measure(frame(0, 90.0, leftLikelihood = 0.5f, rightLikelihood = 0.55f)))
    }

    @Test fun threshold_is_configurable() {
        val lenient = PoseAngleCalculator(PushUpConfig(minInFrameLikelihood = 0.4f))
        assertNotNull(lenient.measure(frame(0, 90.0, leftLikelihood = 0.5f, rightLikelihood = 0.45f)))
    }

    @Test fun missing_landmark_makes_side_unusable() {
        val f = frame(0, 90.0)
        val partial = f.copy(landmarks = f.landmarks - LandmarkType.LEFT_ANKLE - LandmarkType.RIGHT_ANKLE)
        assertNull(calc.measure(partial))
    }

    @Test fun standing_is_not_pushup_position() {
        val m = calc.measure(frame(0, 170.0, standing = true))!!
        assertFalse(m.isInPushUpPosition)
        assertEquals(90.0, m.bodyTiltDeg, 0.5)
    }
}
