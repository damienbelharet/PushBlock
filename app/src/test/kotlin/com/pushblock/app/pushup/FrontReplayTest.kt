package com.pushblock.app.pushup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Rejoue les vrais CSV de src/test/resources/sessions/ à travers la logique pure (réglages par défaut). */
class FrontReplayTest {
    private class Row(val frame: PoseFrame, val personCount: Int, val imageW: Int, val imageH: Int, val rotation: Int)

    private fun rows(name: String): List<Row> {
        val lines = javaClass.getResourceAsStream("/sessions/$name")!!.bufferedReader().readLines()
        val idx = lines[0].split(",").withIndex().associate { it.value to it.index }
        return lines.drop(1).map { line ->
            val c = line.split(",")
            fun f(col: String) = c.getOrNull(idx.getValue(col))?.toFloatOrNull()
            val m = HashMap<LandmarkType, Landmark>()
            for (type in LandmarkType.entries) {
                val n = type.name.lowercase()
                val lik = f("${n}_lik") ?: continue
                val x = f("${n}_x") ?: continue
                val y = f("${n}_y") ?: continue
                m[type] = Landmark(x, y, lik, f("${n}_z") ?: 0f)
            }
            Row(
                PoseFrame(c[idx.getValue("timestamp_ms")].toLong(), m),
                c[idx.getValue("person_count")].toInt(), c[idx.getValue("image_w")].toInt(),
                c[idx.getValue("image_h")].toInt(), c[idx.getValue("rotation_deg")].toInt(),
            )
        }
    }

    private fun csvName(prefix: String) =
        File(javaClass.getResource("/sessions")!!.toURI()).list()!!.single { it.startsWith(prefix) }

    private class FaceResult(val count: Int, val stages: Set<FrontStage>, val finalStage: FrontStage)

    private fun replayFace(prefix: String, trace: Boolean = false): FaceResult {
        val counter = FrontCounter(FrontConfig())
        val stages = HashSet<FrontStage>()
        var last = counter.state
        rows(csvName(prefix)).forEach {
            val s = counter.process(it.frame, it.personCount, it.imageW)
            stages += s.stage
            if (trace && (s.stage != last.stage || s.count != last.count)) {
                println("TRACE $prefix t=${it.frame.timestampMs} ${s.stage} count=${s.count} top=${s.topValue} bottom=${s.bottomValue} msg=${s.message}")
            }
            last = s
        }
        return FaceResult(counter.state.count, stages, counter.state.stage)
    }

    @Test fun face_lente_counts_12_with_calibration() = assertEquals(12, replayFace("face_lente").count)

    @Test fun face_normale_counts_10_with_calibration() = assertEquals(10, replayFace("face_normale").count)

    @Test fun face_rapide_counts_10_with_calibration() = assertEquals(10, replayFace("face_rapide_").count)

    @Test fun face_tete_baissee_counts_10_with_calibration() = assertEquals(10, replayFace("face_tete-baissee").count)

    @Test fun face_miseenplace_counts_10_with_calibration() = assertEquals(10, replayFace("face_miseenplace").count)

    @Test fun face_rapide2_counts_10_with_calibration() = assertEquals(10, replayFace("face_rapide2").count)

    @Test fun face_balancement_counts_6_with_calibration() = assertEquals(6, replayFace("face_balancement").count)

    @Test fun face_intrusion_counts_8_and_pauses() {
        val r = replayFace("face_intrusion")
        assertEquals(8, r.count)
        assertTrue(FrontStage.PAUSE_MULTI_PERSON in r.stages)
    }

    @Test fun face_personne_derriere_pauses_and_counts_nothing() {
        val r = replayFace("face_personne-derriere")
        assertEquals(0, r.count)
        assertTrue(FrontStage.PAUSE_MULTI_PERSON in r.stages)
        assertTrue(FrontStage.COUNTING !in r.stages)
    }

    @Test fun profil_still_counts_10() {
        val d = PushUpDetector()
        var count = 0
        rows(csvName("profil")).forEach {
            count = d.process(it.frame, it.frame.timestampMs, it.imageW, it.imageH, it.rotation, it.personCount).state.count
        }
        assertEquals(10, count)
    }
}
