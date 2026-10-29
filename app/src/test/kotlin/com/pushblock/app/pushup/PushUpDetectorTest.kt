package com.pushblock.app.pushup

import com.pushblock.app.pushup.PoseTestUtils.FRAME_MS
import com.pushblock.app.pushup.PoseTestUtils.frame
import com.pushblock.app.pushup.PoseTestUtils.repAngles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PushUpDetectorTest {
    private fun run(d: PushUpDetector, angles: List<Double>, start: Long = 0): Pair<Long, DetectorSnapshot> {
        var t = start
        lateinit var last: DetectorSnapshot
        for (a in angles) { last = d.process(frame(t, a), t, 480, 640); t += FRAME_MS }
        return t to last
    }

    @Test fun fps_meter_reports_cadence() {
        val m = FpsMeter()
        var fps = 0.0
        for (i in 0 until 30) fps = m.tick(i * 100L)
        assertEquals(10.0, fps, 0.5)
    }

    @Test fun snapshot_exposes_debug_values() {
        val d = PushUpDetector()
        val (_, s) = run(d, List(10) { 170.0 })
        assertNotNull(s.measurement)
        assertEquals(BodySide.LEFT, s.measurement!!.side)
        assertEquals(0.9f, s.bestLikelihood, 1e-6f)
        assertEquals(PushUpPhase.UP, s.state.phase)
        assertEquals(480, s.imageWidth)
        assertEquals(30.0, s.fps, 2.0)
    }

    @Test fun no_pose_gives_side_view_message() {
        val d = PushUpDetector()
        val s = d.process(null, 0, 480, 640)
        assertNull(s.frame)
        assertEquals(PushUpCounter.MSG_SIDE_VIEW, s.state.message)
        assertEquals(0f, s.bestLikelihood, 0f)
    }

    @Test fun config_update_is_applied_live_and_keeps_count() {
        val abs = PushUpConfig(detectionMode = RepDetectionMode.ABSOLUTE)
        val d = PushUpDetector(abs)
        var (t, _) = run(d, List(10) { 170.0 })
        // demi-pompe à 100° : ignorée avec le défaut (90°)
        var r = run(d, repAngles(bottom = 100.0), t); t = r.first
        assertEquals(0, r.second.state.count)
        d.updateConfig(abs.copy(downAngleDeg = 110.0))
        r = run(d, List(10) { 170.0 } + repAngles(bottom = 100.0), t); t = r.first
        assertEquals(1, r.second.state.count)
        // changer encore la config ne perd pas le compteur
        d.updateConfig(abs.copy(downAngleDeg = 110.0, smoothingAlpha = 0.3))
        r = run(d, List(5) { 170.0 }, t)
        assertEquals(1, r.second.state.count)
    }

    @Test fun reset_zeroes_counter() {
        val abs = PushUpConfig(detectionMode = RepDetectionMode.ABSOLUTE)
        val d = PushUpDetector(abs)
        var (t, _) = run(d, List(10) { 170.0 })
        var r = run(d, repAngles(), t); t = r.first
        assertEquals(1, r.second.state.count)
        d.reset()
        r = run(d, List(3) { 170.0 }, t)
        assertEquals(0, r.second.state.count)
    }
}
