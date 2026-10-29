package com.pushblock.app.pushup

import com.pushblock.app.recording.SessionRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringWriter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

/** Mode FACE sur signaux simulés (aucune caméra) : géométrie vue de face, 25 FPS. */
class FrontCounterTest {
    private val frameMs = 40L

    companion object {
        /**
         * Frame de face. [s] = 1 en haut (bras tendus), 0 en bas. Poignets fixes (y=500) ; les épaules
         * descendent vers eux. Largeur d'épaules 80 px. [noisePx] bruit sur y des épaules.
         */
        fun frontFrame(
            t: Long, s: Double, noisePx: Double = 0.0, rnd: Random = Random(0),
            wristsAbove: Boolean = false, shoulderTiltDeg: Double = 0.0, dx: Double = 0.0,
            conf: Float = 0.9f, withNose: Boolean = true,
        ): PoseFrame {
            val shoulderY = 440.0 - 100.0 * s + if (noisePx > 0) rnd.nextDouble(-noisePx, noisePx) else 0.0
            val tilt = Math.toRadians(shoulderTiltDeg)
            val cx = 240.0 + dx
            val lsx = cx - 40 * cos(tilt); val lsy = shoulderY - 40 * Math.sin(tilt)
            val rsx = cx + 40 * cos(tilt); val rsy = shoulderY + 40 * Math.sin(tilt)
            val wristY = if (wristsAbove) shoulderY - 30 else 500.0
            val bend = (1 - s) * 50          // coudes qui s'écartent quand on descend
            val m = HashMap<LandmarkType, Landmark>()
            fun put(type: LandmarkType, x: Double, y: Double, z: Double = 0.0) {
                m[type] = Landmark(x.toFloat(), y.toFloat(), conf, z.toFloat())
            }
            put(LandmarkType.LEFT_SHOULDER, lsx, lsy); put(LandmarkType.RIGHT_SHOULDER, rsx, rsy)
            put(LandmarkType.LEFT_WRIST, cx - 60, wristY); put(LandmarkType.RIGHT_WRIST, cx + 60, wristY)
            put(LandmarkType.LEFT_ELBOW, cx - 60 - bend, (shoulderY + wristY) / 2)
            put(LandmarkType.RIGHT_ELBOW, cx + 60 + bend, (shoulderY + wristY) / 2)
            if (withNose) put(LandmarkType.NOSE, cx, shoulderY - 50)
            return PoseFrame(t, m)
        }

        fun wave(i: Int, perRep: Int) = 0.5 + 0.5 * cos(2 * PI * i / perRep)
    }

    private fun run(
        repMs: Int, reps: Int, signal: FrontSignal = FrontSignal.WRIST_RATIO, noisePx: Double = 3.0,
        dropoutFrames: Int = 0, seed: Int = 1, calibReps: Int = 2,
    ): FrontCounter {
        val c = FrontCounter(FrontConfig(signal = signal))
        val rnd = Random(seed)
        var t = 0L
        repeat(15) { c.process(frontFrame(t, 1.0, noisePx, rnd)); t += frameMs }
        val perRep = repMs / frameMs.toInt()
        repeat(calibReps + reps) {
            for (i in 0 until perRep) {
                val bottomIdx = perRep / 2
                val out = dropoutFrames > 0 && i in (bottomIdx - dropoutFrames / 2) until (bottomIdx - dropoutFrames / 2 + dropoutFrames)
                c.process(frontFrame(t, wave(i, perRep), noisePx, rnd, wristsAbove = out)); t += frameMs
            }
        }
        repeat(10) { c.process(frontFrame(t, 1.0, noisePx, rnd)); t += frameMs }
        return c
    }

    @Test fun calibration_reps_are_counted_and_stage_advances() {
        val c = run(1000, reps = 0)
        assertEquals(FrontStage.COUNTING, c.state.stage)
        assertEquals(2, c.state.count)
        assertNotNull(c.state.topValue); assertNotNull(c.state.bottomValue)
    }

    @Test fun fast_and_slow_series_are_counted_exactly_for_each_signal() {
        // Signaux (a) et (b) et angles : tous suivent la même amplitude simulée.
        for (sig in listOf(FrontSignal.WRIST_RATIO, FrontSignal.NOSE_RATIO, FrontSignal.ELBOW_2D)) {
            for (ms in listOf(800, 1000, 1200, 2400)) for (seed in 1..3) {
                assertEquals("signal=$sig repMs=$ms seed=$seed", 12, run(ms, 10, sig, seed = seed).state.count)
            }
        }
    }

    @Test fun very_slow_series_are_counted() {
        for (seed in 1..3) assertEquals(7, run(4000, 5, seed = seed).state.count)
    }

    @Test fun guard_dropouts_at_the_bottom_do_not_lose_reps() {
        for (ms in listOf(800, 1000, 1200)) for (drop in listOf(2, 4, 6)) {
            assertEquals("repMs=$ms drop=$drop", 12, run(ms, 10, dropoutFrames = drop).state.count)
        }
    }

    @Test fun hysteresis_small_wobble_around_the_middle_is_not_counted() {
        val c = run(1000, reps = 0)
        val before = c.state.count
        var t = 100_000L
        repeat(100) { i ->
            // oscille entre 0.4 et 0.6 de la plage : jamais < 30 % ni > 70 %
            c.process(frontFrame(t, 0.5 + 0.1 * cos(i * 0.5))); t += frameMs
        }
        assertEquals(before, c.state.count)
    }

    @Test fun tiny_amplitude_never_calibrates() {
        val c = FrontCounter()
        var t = 0L
        repeat(10) { c.process(frontFrame(t, 1.0)); t += frameMs }
        repeat(300) { i -> c.process(frontFrame(t, 1.0 - 0.03 * (1 + cos(i * 0.3)))); t += frameMs }
        assertTrue(c.state.stage != FrontStage.COUNTING)
        assertEquals(0, c.state.count)
    }

    @Test fun tilted_shoulders_block_counting_and_warn() {
        val c = FrontCounter()
        var t = 0L
        repeat(30) { c.process(frontFrame(t, 1.0, shoulderTiltDeg = 40.0)); t += frameMs }
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(FrontCounter.MSG_SHOULDERS_LEVEL, c.state.message)
    }

    @Test fun wrists_above_shoulders_block_counting() {
        val c = FrontCounter()
        var t = 0L
        repeat(30) { c.process(frontFrame(t, 1.0, wristsAbove = true)); t += frameMs }
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(FrontCounter.MSG_WRISTS, c.state.message)
    }

    @Test fun lateral_displacement_invalidates_after_tolerance() {
        val c = run(1000, reps = 2)
        assertEquals(4, c.state.count)
        var t = 200_000L
        repeat(30) { c.process(frontFrame(t, 1.0, dx = 200.0)); t += frameMs }   // 2,5 largeurs d'épaules
        assertEquals(PushUpPhase.NOT_IN_POSITION, c.state.phase)
        assertEquals(FrontCounter.MSG_LATERAL, c.state.message)
        assertEquals(4, c.state.count)
    }

    @Test fun missing_shoulders_ask_to_step_back_and_keep_count() {
        val c = run(1000, reps = 2)
        var t = 300_000L
        repeat(30) { c.process(PoseFrame(t, emptyMap())); t += frameMs }
        assertEquals(FrontCounter.MSG_SHOULDERS, c.state.message)
        assertEquals(4, c.state.count)
    }

    @Test fun recalibrate_clears_calibration_but_keeps_count() {
        val c = run(1000, reps = 3)
        assertEquals(5, c.state.count)
        c.recalibrate()
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(5, c.state.count)
    }

    @Test fun signal_helpers_match_geometry() {
        val sig = FrontSignalCalculator.compute(frontFrame(0, 1.0), FrontConfig())!!
        assertEquals(80.0, sig.shoulderWidth, 1e-3)
        assertEquals((500.0 - 340.0) / 80.0, sig.wristRatio!!, 1e-3)   // a)
        assertEquals(290.0 / 80.0, sig.noseRatio!!, 1e-3)               // b)
        assertTrue(sig.shouldersOk && sig.wristsOk)
        assertNotNull(sig.elbow2dDeg)
        assertNull(FrontSignalCalculator.compute(frontFrame(0, 1.0, conf = 0.1f), FrontConfig()))
        assertNull(FrontSignalCalculator.compute(frontFrame(0, 1.0, withNose = false), FrontConfig())!!.noseRatio)
    }

    @Test fun angle3d_uses_z_while_2d_does_not() {
        val s = Landmark(0f, 0f, 1f, 0f)
        val e = Landmark(0f, 100f, 1f, 0f)
        val wFlat = Landmark(100f, 100f, 1f, 0f)
        val wDeep = Landmark(0f, 100f, 1f, -100f)   // poignet vers la caméra, aligné en 2D avec le coude
        assertEquals(90.0, FrontSignalCalculator.angle3d(s, e, wFlat), 1e-6)
        assertEquals(90.0, FrontSignalCalculator.angle3d(s, e, wDeep), 1e-6)
        val calc = PoseAngleCalculator()
        assertEquals(90.0, calc.angle(s, e, wFlat), 1e-6)
        assertEquals(0.0, calc.angle(s, e, wDeep), 1e-6)   // 2D : segments superposés -> angle faux
    }

    @Test fun person_counter_counts_comparable_faces_only() {
        assertEquals(0, PersonCounter.count(emptyList(), 0.35))
        assertEquals(1, PersonCounter.count(listOf(200f), 0.35))
        assertEquals(2, PersonCounter.count(listOf(200f, 120f), 0.35))
        assertEquals(1, PersonCounter.count(listOf(200f, 40f), 0.35))   // visage lointain ignoré
    }

    @Test fun detector_front_mode_exposes_signals_and_person_count() {
        val d = PushUpDetector()
        d.setViewMode(ViewMode.FRONT)
        val snap = d.process(frontFrame(0, 1.0), 0, 480, 640, rotationDegrees = 90, personCount = 2)
        assertEquals(ViewMode.FRONT, snap.viewMode)
        assertNotNull(snap.front)
        assertNotNull(snap.frontSignals)
        assertEquals(2, snap.personCount)
        assertTrue(snap.isPortrait)
        assertNull(snap.measurement)
    }

    @Test fun csv_rows_have_as_many_columns_as_header_in_both_modes() {
        val w = StringWriter()
        val rec = SessionRecorder(w)
        val d = PushUpDetector()
        rec.record(d.process(PoseTestUtils.frame(0, 170.0), 0, 640, 480))
        d.setViewMode(ViewMode.FRONT)
        rec.record(d.process(frontFrame(40, 1.0), 40, 480, 640, 90, 1))
        rec.record(d.process(null, 80, 480, 640))
        val lines = w.toString().trim().lines()
        assertEquals(4, lines.size)
        val n = lines[0].split(",").size
        assertEquals(10 + 6 + 5 + 2 + 11 * 4, n)
        lines.forEach { assertEquals(n, it.split(",").size) }
        assertTrue(lines[0].contains("nose_x") && lines[0].contains("right_ankle_lik"))
        assertTrue(lines[1].contains(",PROFIL,"))
        assertTrue(lines[2].contains(",FACE,") && lines[2].contains(",PORTRAIT,"))
    }

    @Test fun real_count_is_added_to_file_name_and_sanitized() {
        assertEquals("12", SessionRecorder.sanitizeNote(" 12 "))
        assertEquals("12-env", SessionRecorder.sanitizeNote("12 env!"))
        assertEquals("", SessionRecorder.sanitizeNote("  ?? "))
        val dir = File(System.getProperty("java.io.tmpdir"), "pushblock_test_${System.nanoTime()}")
        val f = SessionRecorder.newSessionFile(dir, "FACE")
        f.writeText("x")
        val renamed = SessionRecorder.withRealCount(f, "12")
        assertTrue(renamed.name.endsWith("_FACE_reel12.csv"))
        assertTrue(renamed.exists())
        assertEquals(renamed, SessionRecorder.withRealCount(renamed, ""))
        dir.deleteRecursively()
    }

    // ---- calibration bras tendus, polarité, multi-personnes ----

    /** Frame simulée par angle de coude (degrés) : épaule (240,300), coude sous l'épaule, poignet selon l'angle. */
    private fun elbowFrame(t: Long, deg: Double, shoulderW: Double = 100.0): PoseFrame {
        val m = HashMap<LandmarkType, Landmark>()
        fun put(type: LandmarkType, x: Double, y: Double) { m[type] = Landmark(x.toFloat(), y.toFloat(), 0.9f, 0f) }
        val a = Math.toRadians(deg)
        for ((side, sx) in listOf("LEFT" to 240 - shoulderW / 2, "RIGHT" to 240 + shoulderW / 2)) {
            val dir = if (side == "LEFT") -1 else 1
            put(LandmarkType.valueOf("${side}_SHOULDER"), sx, 300.0)
            put(LandmarkType.valueOf("${side}_ELBOW"), sx, 400.0)
            // avant-bras de 100 px faisant l'angle [deg] avec l'humérus (180 = bras tendu vers le bas)
            put(LandmarkType.valueOf("${side}_WRIST"), sx + dir * 100 * Math.sin(Math.PI - a), 400 - 100 * Math.cos(a))
        }
        put(LandmarkType.NOSE, 240.0, 250.0)
        return PoseFrame(t, m)
    }

    private fun feed(c: FrontCounter, from: Long, degs: List<Double>, persons: Int = 1, width: Int = 480, w: Double = 100.0): Long {
        var t = from
        degs.forEach { c.process(elbowFrame(t, it, w), persons, width); t += frameMs }
        return t
    }

    private fun hold(deg: Double, n: Int) = List(n) { deg }
    private fun pump(top: Double, bottom: Double, n: Int = 25) =
        List(n) { i -> bottom + (top - bottom) * (0.5 + 0.5 * cos(2 * PI * i / n)) }

    @Test fun stable_bent_arms_never_start_calibration() {
        val c = FrontCounter()
        feed(c, 0, hold(80.0, 100))
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(FrontCounter.MSG_EXTEND_TO_START, c.state.message)
    }

    @Test fun calibration_after_bent_arms_has_top_above_bottom_and_counts_the_first_real_rep() {
        val c = FrontCounter()
        var t = feed(c, 0, hold(80.0, 40))
        t = feed(c, t, hold(170.0, 20))
        assertEquals(FrontStage.CALIBRATING, c.state.stage)
        t = feed(c, t, pump(170.0, 60.0) + pump(170.0, 60.0) + hold(170.0, 10))
        assertEquals(FrontStage.COUNTING, c.state.stage)
        assertEquals(2, c.state.count)
        assertTrue(c.state.topValue!! > c.state.bottomValue!!)
        assertEquals(170.0, c.state.topValue!!, 3.0)
        assertEquals(60.0, c.state.bottomValue!!, 3.0)
        feed(c, t, pump(170.0, 60.0) + hold(170.0, 5))
        assertEquals(3, c.state.count)
    }

    @Test fun count_happens_on_the_way_up_not_at_the_start_of_the_descent() {
        val c = FrontCounter()
        var t = feed(c, 0, hold(170.0, 20) + pump(170.0, 60.0) + pump(170.0, 60.0) + hold(170.0, 10))
        val before = c.state.count
        val oneRep = pump(170.0, 60.0)
        t = feed(c, t, oneRep.take(oneRep.size / 2 + 1))   // descente seule, jusqu'en bas
        assertEquals(before, c.state.count)
        feed(c, t, oneRep.drop(oneRep.size / 2 + 1) + hold(170.0, 5))
        assertEquals(before + 1, c.state.count)
    }

    @Test fun insufficient_calibration_range_restarts_and_says_so() {
        val c = FrontCounter()
        feed(c, 0, hold(170.0, 20) + pump(170.0, 125.0) + pump(170.0, 125.0))
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(0, c.state.count)
        assertEquals(FrontCounter.MSG_AMPLITUDE, c.state.message)
    }

    @Test fun multi_person_by_face_count_pauses_then_resumes_without_resetting_count() {
        val c = FrontCounter()
        var t = feed(c, 0, hold(170.0, 20) + pump(170.0, 60.0) + pump(170.0, 60.0) + hold(170.0, 10))
        assertEquals(2, c.state.count)
        t = feed(c, t, hold(170.0, 10), persons = 2)           // 0,4 s : encore sous le délai d'entrée
        assertEquals(FrontStage.COUNTING, c.state.stage)
        t = feed(c, t, hold(170.0, 20), persons = 2)
        assertEquals(FrontStage.PAUSE_MULTI_PERSON, c.state.stage)
        assertEquals(FrontCounter.MSG_MULTI_PERSON, c.state.message)
        // pendant la pause : aucune pompe comptée
        t = feed(c, t, pump(170.0, 60.0) + pump(170.0, 60.0), persons = 2)
        assertEquals(2, c.state.count)
        // retour à une personne, stable : reprise sans remise à zéro
        t = feed(c, t, hold(170.0, 25))
        assertEquals(FrontStage.COUNTING, c.state.stage)
        assertEquals(2, c.state.count)
        feed(c, t, pump(170.0, 60.0) + hold(170.0, 5))
        assertEquals(3, c.state.count)
    }

    @Test fun rep_in_progress_when_pausing_is_cancelled_and_needs_extended_arms_to_resume() {
        val c = FrontCounter()
        var t = feed(c, 0, hold(170.0, 20) + pump(170.0, 60.0) + pump(170.0, 60.0) + hold(170.0, 10))
        t = feed(c, t, pump(170.0, 60.0).take(14), persons = 2)  // en bas de la pompe quand la pause survient
        t = feed(c, t, hold(60.0, 20), persons = 2)
        assertEquals(FrontStage.PAUSE_MULTI_PERSON, c.state.stage)
        t = feed(c, t, hold(60.0, 25))                           // une seule personne, mais bras pliés
        assertEquals(FrontStage.COUNTING, c.state.stage)
        t = feed(c, t, pump(60.0, 60.0, 5) + List(10) { 60.0 + 11.0 * it })   // remonte sans repasser par le haut calibré
        assertEquals(2, c.state.count)
        t = feed(c, t, hold(170.0, 10) + pump(170.0, 60.0) + hold(170.0, 5))
        assertEquals(3, c.state.count)
    }

    @Test fun narrow_shoulders_pause_the_counter_even_with_one_face() {
        val c = FrontCounter()
        // 55 px sur une image de 480 px = 11 % < 15 %
        feed(c, 0, hold(170.0, 60), width = 480, w = 55.0)
        assertEquals(FrontStage.PAUSE_MULTI_PERSON, c.state.stage)
        assertEquals(0, c.state.count)
    }

    @Test fun pause_during_calibration_restarts_calibration() {
        val c = FrontCounter()
        var t = feed(c, 0, hold(170.0, 20) + pump(170.0, 60.0))
        assertEquals(FrontStage.CALIBRATING, c.state.stage)
        t = feed(c, t, hold(170.0, 30), persons = 2)
        assertEquals(FrontStage.PAUSE_MULTI_PERSON, c.state.stage)
        t = feed(c, t, hold(170.0, 14))
        assertEquals(FrontStage.WAITING_START, c.state.stage)
        assertEquals(0, c.state.count)
        feed(c, t, hold(170.0, 20))
        assertEquals(FrontStage.CALIBRATING, c.state.stage)
        assertEquals(0, c.state.calibrationRepsDone)
    }
}
