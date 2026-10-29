package com.pushblock.app.pushup

import org.junit.Assert.assertEquals
import org.junit.Test

/** Rejoue les colonnes brutes d'une vraie session FACE (10 pompes réelles, ~1 s chacune, sans pause en haut). */
class FrontRealSessionTest {
    private val csv = "/pushblock_20261029_132130_FACE_reel10.csv"

    private fun frames(): List<PoseFrame> {
        val lines = javaClass.getResourceAsStream(csv)!!.bufferedReader().readLines()
        val header = lines[0].split(",")
        val idx = header.withIndex().associate { it.value to it.index }
        return lines.drop(1).map { line ->
            val c = line.split(",")
            val m = HashMap<LandmarkType, Landmark>()
            for (type in LandmarkType.entries) {
                val n = type.name.lowercase()
                val lik = c.getOrNull(idx.getValue("${n}_lik"))?.toFloatOrNull() ?: continue
                val x = c.getOrNull(idx.getValue("${n}_x"))?.toFloatOrNull() ?: continue
                val y = c.getOrNull(idx.getValue("${n}_y"))?.toFloatOrNull() ?: continue
                val z = c.getOrNull(idx.getValue("${n}_z"))?.toFloatOrNull() ?: 0f
                m[type] = Landmark(x, y, lik, z)
            }
            PoseFrame(c[idx.getValue("timestamp_ms")].toLong(), m)
        }
    }

    private fun replay(config: FrontConfig): Int {
        val counter = FrontCounter(config)
        frames().forEach { counter.process(it) }
        return counter.state.count
    }

    /** Avec les anciens réglages (poignets, seuils fixes 0,70 / 0,30, plage statique) ce replay donnait 9 : la 7e était manquée. */
    /** 10 vraies pompes + 2 pompes de calibration comptées dans le total. */
    @Test fun new_defaults_count_exactly_12_on_the_real_session() {
        assertEquals(12, replay(FrontConfig()))
    }

    @Test fun defaults_use_elbow_2d_relative_detection_and_adaptive_range() {
        val c = FrontConfig()
        assertEquals(FrontSignal.ELBOW_2D, c.signal)
        assertEquals(RepDetectionMode.RELATIVE, c.detectionMode)
        assertEquals(0.5, c.repAmplitudeFraction, 1e-9)
        assertEquals(0.7, c.smoothingAlpha, 1e-9)
        assertEquals(0.55, c.upFraction, 1e-9)
        assertEquals(0.40, c.downFraction, 1e-9)
    }
}
