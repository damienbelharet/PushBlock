package com.pushblock.app.pushup

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/** Signal candidat pouvant piloter le compteur provisoire du mode FACE. */
enum class FrontSignal(val label: String, val isAngle: Boolean) {
    /** (a) distance verticale milieu épaules -> milieu poignets / largeur des épaules. */
    WRIST_RATIO("a) poignets/épaules", false),
    /** (b) position verticale du nez / largeur des épaules. */
    NOSE_RATIO("b) nez/épaules", false),
    /** (c) angle de coude 3D (avec z de ML Kit). */
    ELBOW_3D("c) coude 3D", true),
    /** (d) angle de coude 2D. */
    ELBOW_2D("d) coude 2D", true),
}

/** Réglages du mode FACE (valeurs provisoires, à affiner avec tes enregistrements). */
data class FrontConfig(
    val signal: FrontSignal = FrontSignal.ELBOW_2D,
    /** RELATIVE : amplitude relative seule ; ABSOLUTE : seuils fixes seuls ; EITHER : le premier qui se déclenche. */
    val detectionMode: RepDetectionMode = RepDetectionMode.RELATIVE,
    /** Position normalisée (0 = bas calibré, 1 = haut calibré) au-dessus de laquelle on est "en haut" (seuils fixes). */
    val upFraction: Double = 0.55,
    /** Position normalisée en dessous de laquelle on est "en bas" (seuils fixes). */
    val downFraction: Double = 0.40,
    /** Amplitude relative : fraction de la plage calibrée à descendre puis à remonter pour une rep. */
    val repAmplitudeFraction: Double = 0.5,
    /** Après la calibration, haut/bas = médiane des sommets/creux des [adaptReps] dernières reps. */
    val adaptRange: Boolean = true,
    val adaptReps: Int = 3,
    val smoothingAlpha: Double = 0.7,
    val minRepDurationMs: Long = 350,
    val positionToleranceMs: Long = 400,
    val minInFrameLikelihood: Float = 0.5f,
    /** Inclinaison max de la ligne des épaules par rapport à l'horizontale. */
    val maxShoulderTiltDeg: Double = 25.0,
    /** Déplacement latéral max du milieu des épaules, en largeurs d'épaules, depuis la référence. */
    val maxLateralShiftWidths: Double = 1.0,
    /** Amplitude minimale du signal (haut - bas) pour accepter la calibration : signaux sans unité... */
    val minAmplitudeRatio: Double = 0.15,
    /** ... et signaux en degrés. */
    val minAmplitudeDeg: Double = 20.0,
    val calibrationReps: Int = 2,
    /** Une personne est "dans le cadre" si son visage mesure au moins ce ratio du plus grand visage. */
    val otherPersonFaceRatio: Double = 0.35,
) {
    init {
        require(downFraction < upFraction) { "downFraction doit être < upFraction" }
        require(smoothingAlpha > 0.0 && smoothingAlpha <= 1.0)
        require(repAmplitudeFraction > 0.0 && repAmplitudeFraction < 1.0)
        require(adaptReps >= 1)
    }

    fun minAmplitude(signal: FrontSignal) = if (signal.isAngle) minAmplitudeDeg else minAmplitudeRatio
}

/** Tous les signaux d'une frame (null si non calculable). */
data class FrontSignals(
    val shoulderWidth: Double,
    val shoulderTiltDeg: Double,
    val shoulderMidX: Double,
    val wristRatio: Double?,
    val noseRatio: Double?,
    val elbow3dDeg: Double?,
    val elbow2dDeg: Double?,
    /** Épaules visibles et à peu près horizontales. */
    val shouldersOk: Boolean,
    /** Poignets visibles et sous les épaules. */
    val wristsOk: Boolean,
) {
    fun value(s: FrontSignal): Double? = when (s) {
        FrontSignal.WRIST_RATIO -> wristRatio
        FrontSignal.NOSE_RATIO -> noseRatio
        FrontSignal.ELBOW_3D -> elbow3dDeg
        FrontSignal.ELBOW_2D -> elbow2dDeg
    }
}

object FrontSignalCalculator {
    private fun lm(f: PoseFrame, t: LandmarkType, min: Float) = f.landmarks[t]?.takeIf { it.inFrameLikelihood >= min }

    /** Angle au sommet [b] entre b->a et b->c en 3D (0..180). */
    fun angle3d(a: Landmark, b: Landmark, c: Landmark): Double {
        val v1 = doubleArrayOf((a.x - b.x).toDouble(), (a.y - b.y).toDouble(), (a.z - b.z).toDouble())
        val v2 = doubleArrayOf((c.x - b.x).toDouble(), (c.y - b.y).toDouble(), (c.z - b.z).toDouble())
        val dot = v1[0] * v2[0] + v1[1] * v2[1] + v1[2] * v2[2]
        val n1 = sqrt(v1[0] * v1[0] + v1[1] * v1[1] + v1[2] * v1[2])
        val n2 = sqrt(v2[0] * v2[0] + v2[1] * v2[1] + v2[2] * v2[2])
        if (n1 == 0.0 || n2 == 0.0) return 0.0
        return Math.toDegrees(Math.acos((dot / (n1 * n2)).coerceIn(-1.0, 1.0)))
    }

    /** Null si les deux épaules ne sont pas visibles (rien ne peut être normalisé). */
    fun compute(frame: PoseFrame, config: FrontConfig): FrontSignals? {
        val min = config.minInFrameLikelihood
        val ls = lm(frame, LandmarkType.LEFT_SHOULDER, min) ?: return null
        val rs = lm(frame, LandmarkType.RIGHT_SHOULDER, min) ?: return null
        val dx = (rs.x - ls.x).toDouble()
        val dy = (rs.y - ls.y).toDouble()
        val width = hypot(dx, dy)
        if (width < 1e-3) return null
        var tilt = Math.toDegrees(atan2(abs(dy), abs(dx)))
        val midX = (ls.x + rs.x) / 2.0
        val midY = (ls.y + rs.y) / 2.0
        val shouldersOk = tilt <= config.maxShoulderTiltDeg

        val lw = lm(frame, LandmarkType.LEFT_WRIST, min)
        val rw = lm(frame, LandmarkType.RIGHT_WRIST, min)
        var wristRatio: Double? = null
        var wristsOk = false
        if (lw != null && rw != null) {
            val wy = (lw.y + rw.y) / 2.0
            wristRatio = (wy - midY) / width
            wristsOk = wy > midY
        }
        val nose = lm(frame, LandmarkType.NOSE, min)
        val noseRatio = nose?.let { it.y / width }

        fun elbow(shoulder: Landmark, el: LandmarkType, wr: LandmarkType): Pair<Double, Double>? {
            val e = lm(frame, el, min) ?: return null
            val w = lm(frame, wr, min) ?: return null
            return PoseAngleCalculator().angle(shoulder, e, w) to angle3d(shoulder, e, w)
        }
        val l = elbow(ls, LandmarkType.LEFT_ELBOW, LandmarkType.LEFT_WRIST)
        val r = elbow(rs, LandmarkType.RIGHT_ELBOW, LandmarkType.RIGHT_WRIST)
        val pairs = listOfNotNull(l, r)
        val e2 = if (pairs.isEmpty()) null else pairs.map { it.first }.average()
        val e3 = if (pairs.isEmpty()) null else pairs.map { it.second }.average()
        return FrontSignals(width, tilt, midX, wristRatio, noseRatio, e3, e2, shouldersOk, wristsOk)
    }
}

/** Médian sur 3 frames puis moyenne exponentielle (même filtre que le mode PROFIL). */
class SignalFilter {
    private val recent = ArrayDeque<Double>()
    private var ema: Double? = null

    fun update(raw: Double, alpha: Double): Double {
        recent.addLast(raw)
        while (recent.size > 3) recent.removeFirst()
        val med = when (recent.size) {
            3 -> recent.sorted()[1]
            2 -> recent.average()
            else -> raw
        }
        val prev = ema
        val out = if (prev == null) med else alpha * med + (1 - alpha) * prev
        ema = out
        return out
    }

    fun reset() { recent.clear(); ema = null }
}

enum class FrontStage { WAITING_START, CALIBRATING, COUNTING }

data class FrontState(
    val stage: FrontStage = FrontStage.WAITING_START,
    val count: Int = 0,
    val phase: PushUpPhase = PushUpPhase.NOT_IN_POSITION,
    val calibrationRepsDone: Int = 0,
    /** Signal choisi, filtré. */
    val filtered: Double? = null,
    /** Position normalisée dans la plage calibrée (1 = haut, 0 = bas) ; null avant calibration. */
    val position: Double? = null,
    val topValue: Double? = null,
    val bottomValue: Double? = null,
    val message: String? = FrontCounter.MSG_FACE_CAMERA,
)

/**
 * Compteur provisoire du mode FACE : calibration sur [FrontConfig.calibrationReps] pompes (haut/bas appris),
 * puis détection par amplitude relative (X % de la plage) et/ou seuils fixes avec hystérésis, plage adaptée au rythme. Garde-fou : épaules visibles et horizontales,
 * poignets sous les épaules, pas de déplacement latéral, amplitude minimale. Pur Kotlin.
 */
class FrontCounter(config: FrontConfig = FrontConfig()) {
    var config: FrontConfig = config
        private set
    var state = FrontState()
        private set
    var lastSignals: FrontSignals? = null
        private set

    private val filter = SignalFilter()
    private val startSamples = ArrayList<Double>()
    private var start = 0.0
    private var topSum = 0.0
    private var bottomSum = 0.0
    private var calibReps = 0
    private var excursionExtreme = 0.0 // plus grand écart signé par rapport à start dans l'excursion en cours
    private var inExcursion = false
    /** Une nouvelle excursion ne peut démarrer qu'après un retour près du haut (évite de compter 2 fois). */
    private var armed = false
    private var lateralRefX: Double? = null
    private var invalidSinceMs: Long? = null
    private var top = 0.0
    private var bottom = 0.0
    private var upSinceMs = 0L
    private var calibAmplitude = 0.0
    /** Extrêmes du signal filtré depuis le début de la calibration / de la dernière rep de calibration. */
    private var winMax = 0.0
    private var winMin = 0.0
    // Amplitude relative : sommet / creux courants (en position normalisée) et valeurs brutes filtrées associées
    private var peakPos = 0.0
    private var troughPos = 0.0
    private var peakValue = 0.0
    private var troughValue = 0.0
    private var peakTimeMs = 0L
    private val recentTops = ArrayDeque<Double>()
    private val recentBottoms = ArrayDeque<Double>()

    fun updateConfig(c: FrontConfig) {
        val signalChanged = c.signal != config.signal
        config = c
        if (signalChanged) recalibrate()
    }

    /** Efface la calibration (le compteur est conservé). */
    fun recalibrate() {
        filter.reset(); startSamples.clear(); armed = false
        topSum = 0.0; bottomSum = 0.0; calibReps = 0
        recentTops.clear(); recentBottoms.clear()
        inExcursion = false; excursionExtreme = 0.0; lateralRefX = null; invalidSinceMs = null
        state = FrontState(count = state.count)
    }

    fun reset() {
        recalibrate()
        lastSignals = null
        state = FrontState()
    }

    fun process(frame: PoseFrame): FrontState {
        val t = frame.timestampMs
        val sig = FrontSignalCalculator.compute(frame, config)
        lastSignals = sig
        if (sig == null) return invalid(t, MSG_SHOULDERS)
        if (!sig.shouldersOk) return invalid(t, MSG_SHOULDERS_LEVEL)
        if (!sig.wristsOk) return invalid(t, MSG_WRISTS)
        val raw = sig.value(config.signal) ?: return invalid(t, MSG_SIGNAL)
        val ref = lateralRefX ?: sig.shoulderMidX.also { lateralRefX = it }
        if (abs(sig.shoulderMidX - ref) / sig.shoulderWidth > config.maxLateralShiftWidths) {
            return invalid(t, MSG_LATERAL)
        }
        invalidSinceMs = null
        val v = filter.update(raw, config.alpha())
        return when (state.stage) {
            FrontStage.WAITING_START -> waitingStart(v)
            FrontStage.CALIBRATING -> calibrating(v)
            FrontStage.COUNTING -> counting(v, t)
        }
    }

    private fun FrontConfig.alpha() = smoothingAlpha

    private fun waitingStart(v: Double): FrontState {
        startSamples.add(v)
        // niveau de départ = fenêtre stable : on ne calibre pas pendant que le signal bouge encore
        while (startSamples.size > START_SAMPLES) startSamples.removeAt(0)
        if (startSamples.size < START_SAMPLES ||
            startSamples.max() - startSamples.min() > START_STABILITY * config.minAmplitude(config.signal)) {
            state = state.copy(filtered = v, message = MSG_HOLD_TOP)
            return state
        }
        start = startSamples.sorted()[startSamples.size / 2]
        winMax = startSamples.max(); winMin = startSamples.min()
        armed = true
        state = state.copy(stage = FrontStage.CALIBRATING, filtered = v,
            message = calibMessage(0))
        return state
    }

    private fun calibrating(v: Double): FrontState {
        val minAmp = config.minAmplitude(config.signal)
        val dev = v - start
        winMax = maxOf(winMax, v); winMin = minOf(winMin, v)
        if (!inExcursion) {
            if (abs(dev) < minAmp) armed = true
            else if (armed) { inExcursion = true; excursionExtreme = dev }
        } else {
            if (abs(dev) > abs(excursionExtreme)) excursionExtreme = dev
            // retour au haut : écart redescendu sous 40 % de l'excursion
            if (abs(dev) <= 0.4 * abs(excursionExtreme)) {
                calibReps++
                // haut = extrême du côté opposé à l'excursion (le niveau initial peut être pris en pleine montée)
                val down = excursionExtreme < 0
                topSum += if (down) winMax else winMin
                bottomSum += if (down) winMin else winMax
                winMax = v; winMin = v
                inExcursion = false; excursionExtreme = 0.0; armed = false
                if (calibReps >= config.calibrationReps) return finishCalibration(v)
            }
        }
        state = state.copy(filtered = v, calibrationRepsDone = calibReps, message = calibMessage(calibReps))
        return state
    }

    private fun finishCalibration(v: Double): FrontState {
        top = topSum / calibReps
        bottom = bottomSum / calibReps
        if (abs(top - bottom) < config.minAmplitude(config.signal)) {
            recalibrate()
            state = state.copy(message = MSG_AMPLITUDE)
            return state
        }
        upSinceMs = 0L
        calibAmplitude = abs(top - bottom)
        peakPos = position(v); troughPos = peakPos; peakValue = v; troughValue = v; peakTimeMs = 0L
        state = state.copy(
            // la fin de la calibration tombe en pleine remontée : on attend d'être revenu en haut avant de compter
            stage = FrontStage.COUNTING, phase = PushUpPhase.NOT_IN_POSITION, filtered = v,
            calibrationRepsDone = calibReps, topValue = top, bottomValue = bottom,
            position = position(v), message = MSG_EXTEND,
        )
        return state
    }

    /** 1 = haut calibré, 0 = bas calibré (fonctionne que le signal monte ou descende en bas de pompe). */
    private fun position(v: Double) = (v - bottom) / (top - bottom)

    private fun counting(v: Double, t: Long): FrontState {
        val pos = position(v)
        var phase = state.phase
        var count = state.count
        val c = config
        val useAbs = c.detectionMode != RepDetectionMode.RELATIVE
        val useRel = c.detectionMode != RepDetectionMode.ABSOLUTE
        val x = c.repAmplitudeFraction
        when (phase) {
            PushUpPhase.NOT_IN_POSITION -> if (pos >= c.upFraction || (useRel && pos >= 1 - x)) {
                phase = PushUpPhase.UP; upSinceMs = t; startPeak(pos, v, t)
            }
            PushUpPhase.UP -> {
                if (pos > c.upFraction) upSinceMs = t   // dernier instant "en haut"
                if (pos >= peakPos) startPeak(pos, v, t)
                if ((useAbs && pos <= c.downFraction) || (useRel && peakPos - pos >= x)) {
                    phase = PushUpPhase.DOWN; troughPos = pos; troughValue = v
                }
            }
            PushUpPhase.DOWN -> {
                if (pos <= troughPos) { troughPos = pos; troughValue = v }
                if ((useAbs && pos >= c.upFraction) || (useRel && pos - troughPos >= x)) {
                    phase = PushUpPhase.UP
                    val sinceUp = if (useRel) t - peakTimeMs else t - upSinceMs
                    if (sinceUp >= c.minRepDurationMs) {
                        count++
                        adaptRange(peakValue, troughValue)
                    }
                    upSinceMs = t; startPeak(pos, v, t)
                }
            }
        }
        state = state.copy(count = count, phase = phase, filtered = v, position = position(v),
            topValue = top, bottomValue = bottom,
            message = if (phase == PushUpPhase.NOT_IN_POSITION) MSG_EXTEND else null)
        return state
    }

    private fun startPeak(pos: Double, v: Double, t: Long) {
        peakPos = pos; peakValue = v; peakTimeMs = t
    }

    /** Haut/bas = médiane des sommets/creux des dernières reps (rythme réel, pas le niveau statique). */
    private fun adaptRange(topV: Double, bottomV: Double) {
        if (!config.adaptRange) return
        recentTops.addLast(topV); recentBottoms.addLast(bottomV)
        while (recentTops.size > config.adaptReps) { recentTops.removeFirst(); recentBottoms.removeFirst() }
        val newTop = recentTops.sorted()[recentTops.size / 2]
        val newBottom = recentBottoms.sorted()[recentBottoms.size / 2]
        // garde-fou : une série de demi-pompes ne doit pas faire fondre la plage
        if (abs(newTop - newBottom) < MIN_ADAPT_RATIO * calibAmplitude) return
        top = newTop; bottom = newBottom
    }

    private fun invalid(t: Long, message: String): FrontState {
        val since = invalidSinceMs ?: t.also { invalidSinceMs = it }
        if (t - since < config.positionToleranceMs && state.stage != FrontStage.WAITING_START) {
            return state   // frame ignorée : filtre, phase et calibration conservés
        }
        // Série invalidée : on garde la calibration acquise, mais il faut se remettre en position.
        filter.reset()
        if (state.stage == FrontStage.COUNTING) {
            state = state.copy(phase = PushUpPhase.NOT_IN_POSITION, filtered = null, position = null, message = message)
        } else {
            startSamples.clear(); inExcursion = false
            state = state.copy(stage = FrontStage.WAITING_START, filtered = null, message = message)
        }
        return state
    }

    private fun calibMessage(done: Int) = "Calibration : fais ${config.calibrationReps} pompes ($done/${config.calibrationReps})"

    companion object {
        const val START_SAMPLES = 8
        /** Étendue max de la fenêtre de départ, en fraction de l'amplitude minimale. */
        const val START_STABILITY = 0.5
        /** La plage adaptée ne peut pas descendre sous cette part de l'amplitude calibrée. */
        const val MIN_ADAPT_RATIO = 0.6
        const val MSG_FACE_CAMERA = "Mets-toi face à la caméra, bras tendus"
        const val MSG_HOLD_TOP = "Bras tendus, reste immobile…"
        const val MSG_SHOULDERS = "Épaules non visibles : recule un peu"
        const val MSG_SHOULDERS_LEVEL = "Garde les épaules à l'horizontale"
        const val MSG_WRISTS = "Poignets non visibles sous les épaules"
        const val MSG_SIGNAL = "Signal indisponible (coudes/nez non visibles)"
        const val MSG_LATERAL = "Reste face à la caméra, ne te décale pas"
        const val MSG_AMPLITUDE = "Amplitude trop faible : recommence la calibration"
        const val MSG_EXTEND = "Tends les bras pour reprendre"
    }
}

/** Compte les personnes à partir des largeurs de visages détectés (pure, testable). */
object PersonCounter {
    fun count(faceWidths: List<Float>, ratio: Double): Int {
        val max = faceWidths.maxOrNull() ?: return 0
        return faceWidths.count { it >= max * ratio }
    }
}
