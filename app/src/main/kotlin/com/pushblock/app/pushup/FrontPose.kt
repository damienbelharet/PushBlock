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
    /**
     * Déplacement latéral max du milieu des épaules, en largeurs d'épaules, depuis la référence. Les vraies pompes
     * restent sous 0,2 ; l'utilisateur qui se relève dépasse 0,5 (replays des CSV réels).
     */
    val maxLateralShiftWidths: Double = 0.5,
    /** Amplitude minimale du signal (haut - bas) pour accepter la calibration : signaux sans unité... */
    val minAmplitudeRatio: Double = 0.15,
    /** ... et signaux en degrés. */
    val minAmplitudeDeg: Double = 20.0,
    val calibrationReps: Int = 2,
    /** Une personne est "dans le cadre" si son visage mesure au moins ce ratio du plus grand visage. */
    val otherPersonFaceRatio: Double = 0.35,
    /** La calibration ne démarre que bras tendus : coude 2D filtré >= ce seuil (degrés). */
    val armsExtendedMinDeg: Double = 150.0,
    /** Plage minimale (haut - bas) du coude pour accepter la calibration (degrés). */
    val minCalibrationRangeDeg: Double = 60.0,
    /** Pause "plusieurs personnes" si la largeur d'épaules du squelette est sous cette part de la largeur de l'image. */
    val minShoulderWidthFraction: Double = 0.15,
    /** Durée pendant laquelle la condition multi-personnes doit durer avant la pause (évite un faux positif isolé). */
    val multiPersonEnterMs: Long = 500,
    /** Durée de retour à une seule personne avant de reprendre. */
    val multiPersonClearMs: Long = 500,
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

enum class FrontStage { WAITING_START, CALIBRATING, COUNTING, PAUSE_MULTI_PERSON }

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
) {
    /** Total affiché : pendant la calibration, les pompes déjà faites comptent (elles sont ajoutées au total à la fin). */
    val displayCount: Int get() = if (stage == FrontStage.CALIBRATING) count + calibrationRepsDone else count
}

/**
 * Compteur du mode FACE. Calibration : démarre sur une position stable BRAS TENDUS (coude 2D filtré >=
 * [FrontConfig.armsExtendedMinDeg]), puis [FrontConfig.calibrationReps] pompes COMPLÈTES (descente puis retour en haut).
 * Haut = médiane des frames stables bras tendus, bas = moyenne des minima des pompes ; le haut est toujours l'angle
 * le plus grand. Les pompes de calibration sont ajoutées au compteur à la fin. Ensuite, une pompe est comptée à la
 * REMONTÉE (amplitude relative et/ou seuils fixes avec hystérésis), plage adaptée au rythme. Garde-fou : épaules
 * visibles et horizontales, poignets sous les épaules, pas de déplacement latéral, une seule personne. Pur Kotlin.
 */
class FrontCounter(config: FrontConfig = FrontConfig()) {
    var config: FrontConfig = config
        private set
    var state = FrontState()
        private set
    var lastSignals: FrontSignals? = null
        private set

    private val filter = SignalFilter()
    /** Coude 2D filtré : sert à démarrer / piloter la calibration quel que soit le signal pilote. */
    private val elbowFilter = SignalFilter()
    private val startSamples = ArrayList<Double>()     // fenêtre glissante du signal pilote (stabilité)
    private val startElbows = ArrayList<Double>()      // fenêtre glissante du coude (bras tendus ?)
    private val topPilot = ArrayList<Double>()         // signal pilote sur les frames stables bras tendus
    private val topElbow = ArrayList<Double>()         // coude sur ces mêmes frames
    private val bottomsPilot = ArrayList<Double>()
    private val bottomsElbow = ArrayList<Double>()
    private var prevElbow: Double? = null
    private var calibDescending = false
    private var troughElbow = 0.0
    private var troughPilot = 0.0
    private var calibNotice: String? = null
    private var lateralRefX: Double? = null
    private var invalidSinceMs: Long? = null
    private var top = 0.0
    private var bottom = 0.0
    private var upSinceMs = 0L
    private var calibAmplitude = 0.0
    // Amplitude relative : sommet / creux courants (en position normalisée) et valeurs brutes filtrées associées
    private var peakPos = 0.0
    private var troughPos = 0.0
    private var peakValue = 0.0
    private var troughValue = 0.0
    private var peakTimeMs = 0L
    private val recentTops = ArrayDeque<Double>()
    private val recentBottoms = ArrayDeque<Double>()
    // Multi-personnes
    private var multiSinceMs: Long? = null
    private var singleSinceMs: Long? = null
    private var pausedWhileCounting = false
    /** Après une pause, la pompe suivante n'est comptée qu'après un retour bras tendus. */
    private var needExtended = false

    fun updateConfig(c: FrontConfig) {
        val signalChanged = c.signal != config.signal
        config = c
        if (signalChanged) recalibrate()
    }

    /** Efface la calibration (le compteur est conservé). */
    fun recalibrate() {
        resetCalibration()
        lateralRefX = null; invalidSinceMs = null
        multiSinceMs = null; singleSinceMs = null; needExtended = false
        state = FrontState(count = state.count)
    }

    private fun resetCalibration() {
        filter.reset(); elbowFilter.reset()
        startSamples.clear(); startElbows.clear()
        topPilot.clear(); topElbow.clear(); bottomsPilot.clear(); bottomsElbow.clear()
        prevElbow = null; calibDescending = false; calibNotice = null
        recentTops.clear(); recentBottoms.clear()
    }

    fun reset() {
        recalibrate()
        lastSignals = null
        state = FrontState()
    }

    /** [personCount] = visages détectés, [imageWidth] = largeur de l'image redressée (0 = inconnue). */
    fun process(frame: PoseFrame, personCount: Int = 1, imageWidth: Int = 0): FrontState {
        val t = frame.timestampMs
        val sig = FrontSignalCalculator.compute(frame, config)
        lastSignals = sig
        val multi = multiVerdict(sig, personCount, imageWidth)
        updateMulti(multi, t)
        if (state.stage == FrontStage.PAUSE_MULTI_PERSON) return state
        if (sig == null) return invalid(t, MSG_SHOULDERS)
        if (!sig.shouldersOk) return invalid(t, MSG_SHOULDERS_LEVEL)
        if (!sig.wristsOk) return invalid(t, MSG_WRISTS)
        val raw = sig.value(config.signal) ?: return invalid(t, MSG_SIGNAL)
        val rawElbow = sig.elbow2dDeg ?: return invalid(t, MSG_SIGNAL)
        // la référence latérale suit l'utilisateur tant qu'il se met en place ; elle est figée au début de la calibration
        if (state.stage == FrontStage.WAITING_START) lateralRefX = sig.shoulderMidX
        val ref = lateralRefX ?: sig.shoulderMidX.also { lateralRefX = it }
        if (abs(sig.shoulderMidX - ref) / sig.shoulderWidth > config.maxLateralShiftWidths) {
            // l'utilisateur se déplace : la pompe en cours est annulée tout de suite (pas de tolérance)
            if (state.stage == FrontStage.COUNTING && state.phase != PushUpPhase.NOT_IN_POSITION) {
                needExtended = true
                state = state.copy(phase = PushUpPhase.NOT_IN_POSITION, message = MSG_LATERAL)
            }
            return invalid(t, MSG_LATERAL)
        }
        invalidSinceMs = null
        val v = filter.update(raw, config.smoothingAlpha)
        val e = elbowFilter.update(rawElbow, config.smoothingAlpha)
        return when (state.stage) {
            FrontStage.WAITING_START -> waitingStart(v, e)
            FrontStage.CALIBRATING -> calibrating(v, e)
            FrontStage.COUNTING -> counting(v, e, t)
            FrontStage.PAUSE_MULTI_PERSON -> state
        }
    }

    /** true = plusieurs personnes, false = une seule, null = indéterminé (squelette absent). */
    private fun multiVerdict(sig: FrontSignals?, personCount: Int, imageWidth: Int): Boolean? {
        if (personCount > 1) return true
        if (sig == null || imageWidth <= 0) return if (sig == null) null else false
        return sig.shoulderWidth < config.minShoulderWidthFraction * imageWidth
    }

    private fun updateMulti(multi: Boolean?, t: Long) {
        if (multi == null) return
        if (state.stage != FrontStage.PAUSE_MULTI_PERSON) {
            singleSinceMs = null
            if (!multi) { multiSinceMs = null; return }
            val since = multiSinceMs ?: t.also { multiSinceMs = it }
            if (t - since >= config.multiPersonEnterMs) enterPause()
        } else {
            multiSinceMs = null
            if (multi) { singleSinceMs = null; return }
            val since = singleSinceMs ?: t.also { singleSinceMs = it }
            if (t - since >= config.multiPersonClearMs) leavePause()
        }
    }

    private fun enterPause() {
        pausedWhileCounting = state.stage == FrontStage.COUNTING
        filter.reset(); elbowFilter.reset(); invalidSinceMs = null; lateralRefX = null
        startSamples.clear(); startElbows.clear(); calibDescending = false
        // une pompe en cours est annulée ; la calibration en cours est abandonnée
        state = state.copy(stage = FrontStage.PAUSE_MULTI_PERSON, phase = PushUpPhase.NOT_IN_POSITION,
            filtered = null, position = null, calibrationRepsDone = 0, message = MSG_MULTI_PERSON)
    }

    private fun leavePause() {
        singleSinceMs = null
        if (pausedWhileCounting) {
            needExtended = true
            state = state.copy(stage = FrontStage.COUNTING, phase = PushUpPhase.NOT_IN_POSITION, message = MSG_EXTEND)
        } else {
            resetCalibration()
            state = FrontState(count = state.count)
        }
    }

    private fun waitingStart(v: Double, e: Double): FrontState {
        startSamples.add(v); startElbows.add(e)
        // niveau de départ = fenêtre stable : on ne calibre pas pendant que le signal bouge encore
        while (startSamples.size > START_SAMPLES) { startSamples.removeAt(0); startElbows.removeAt(0) }
        val msg = calibNotice ?: MSG_HOLD_TOP
        val minAmp = config.minAmplitude(config.signal)
        if (startSamples.size < START_SAMPLES ||
            startSamples.max() - startSamples.min() > START_STABILITY * minAmp ||
            startElbows.max() - startElbows.min() > START_STABILITY * config.minAmplitudeDeg) {
            state = state.copy(filtered = v, message = msg)
            return state
        }
        // jamais de calibration sur des bras pliés : le haut est forcément l'angle de coude le plus grand
        if (startElbows.min() < config.armsExtendedMinDeg) {
            state = state.copy(filtered = v, message = MSG_EXTEND_TO_START)
            return state
        }
        topPilot.clear(); topElbow.clear()
        topPilot.addAll(startSamples); topElbow.addAll(startElbows)
        bottomsPilot.clear(); bottomsElbow.clear()
        prevElbow = e; calibDescending = false; calibNotice = null
        state = state.copy(stage = FrontStage.CALIBRATING, filtered = v, calibrationRepsDone = 0,
            message = calibMessage(0))
        return state
    }

    private fun calibrating(v: Double, e: Double): FrontState {
        val prev = prevElbow ?: e
        prevElbow = e
        val topE = topElbow.sorted()[topElbow.size / 2]
        if (!calibDescending) {
            val stable = abs(e - prev) <= STABLE_STEP_DEG
            if (stable && e >= config.armsExtendedMinDeg) { topPilot.add(v); topElbow.add(e) }
            else if (e <= topE - config.minCalibrationRangeDeg / 2) {
                calibDescending = true; troughElbow = e; troughPilot = v
            }
        } else {
            if (e < troughElbow) { troughElbow = e; troughPilot = v }
            // retour en haut : revenu à moins de 25 % de la plage depuis le creux
            if (e >= troughElbow + CALIB_RETURN_FRACTION * (topE - troughElbow)) {
                bottomsPilot.add(troughPilot); bottomsElbow.add(troughElbow)
                calibDescending = false
                if (bottomsElbow.size >= config.calibrationReps) return finishCalibration(v, e)
            }
        }
        state = state.copy(filtered = v, calibrationRepsDone = bottomsElbow.size, message = calibMessage(bottomsElbow.size))
        return state
    }

    private fun median(l: List<Double>) = l.sorted()[l.size / 2]

    private fun finishCalibration(v: Double, e: Double): FrontState {
        val topE = median(topElbow)
        val bottomE = bottomsElbow.average()
        val newTop = median(topPilot)
        val newBottom = bottomsPilot.average()
        // polarité : le haut est l'angle le plus grand, jamais l'inverse
        if (!(topE > bottomE) || topE - bottomE < config.minCalibrationRangeDeg ||
            abs(newTop - newBottom) < config.minAmplitude(config.signal)) {
            resetCalibration()
            state = state.copy(stage = FrontStage.WAITING_START, filtered = v, calibrationRepsDone = 0,
                message = MSG_AMPLITUDE)
            calibNotice = MSG_AMPLITUDE
            return state
        }
        top = newTop; bottom = newBottom
        upSinceMs = 0L
        calibAmplitude = abs(top - bottom)
        peakPos = position(v); troughPos = peakPos; peakValue = v; troughValue = v; peakTimeMs = 0L
        needExtended = false
        state = state.copy(
            // les pompes de calibration comptent dans le total ; on est de retour en haut : on attend la remontée suivante
            stage = FrontStage.COUNTING, count = state.count + config.calibrationReps,
            phase = if (position(v) >= config.upFraction) PushUpPhase.UP else PushUpPhase.NOT_IN_POSITION,
            filtered = v, calibrationRepsDone = config.calibrationReps, topValue = top, bottomValue = bottom,
            position = position(v), message = null,
        )
        return state
    }

    /** 1 = haut calibré, 0 = bas calibré (fonctionne que le signal monte ou descende en bas de pompe). */
    private fun position(v: Double) = (v - bottom) / (top - bottom)

    private fun counting(v: Double, e: Double, t: Long): FrontState {
        val pos = position(v)
        var phase = state.phase
        var count = state.count
        val c = config
        val useAbs = c.detectionMode != RepDetectionMode.RELATIVE
        val useRel = c.detectionMode != RepDetectionMode.ABSOLUTE
        val x = c.repAmplitudeFraction
        when (phase) {
            PushUpPhase.NOT_IN_POSITION -> {
                if (needExtended && e >= c.armsExtendedMinDeg) needExtended = false
                if (!needExtended && (pos >= c.upFraction || (useRel && pos >= 1 - x))) {
                    phase = PushUpPhase.UP; upSinceMs = t; startPeak(pos, v, t)
                }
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
        filter.reset(); elbowFilter.reset(); prevElbow = null
        if (state.stage == FrontStage.COUNTING) {
            state = state.copy(phase = PushUpPhase.NOT_IN_POSITION, filtered = null, position = null, message = message)
        } else {
            startSamples.clear(); startElbows.clear(); calibDescending = false
            state = state.copy(stage = FrontStage.WAITING_START, calibrationRepsDone = 0, filtered = null, message = message)
        }
        return state
    }

    private fun calibMessage(done: Int) = "Calibration : fais ${com.pushblock.app.text.pompesCount(config.calibrationReps)} ($done/${config.calibrationReps})"

    companion object {
        const val START_SAMPLES = 8
        /** Étendue max de la fenêtre de départ, en fraction de l'amplitude minimale. */
        const val START_STABILITY = 0.5
        /** Variation max du coude d'une frame à l'autre pour une frame "stable" (degrés). */
        const val STABLE_STEP_DEG = 2.0
        /** Pompe de calibration terminée quand le signal a regagné cette part de la plage depuis le creux. */
        const val CALIB_RETURN_FRACTION = 0.75
        /** La plage adaptée ne peut pas descendre sous cette part de l'amplitude calibrée. */
        const val MIN_ADAPT_RATIO = 0.6
        const val MSG_FACE_CAMERA = "Mets-toi face à la caméra, bras tendus"
        const val MSG_HOLD_TOP = "Bras tendus, reste immobile…"
        const val MSG_EXTEND_TO_START = "Tends les bras pour démarrer"
        const val MSG_SHOULDERS = "Épaules non visibles : recule un peu"
        const val MSG_SHOULDERS_LEVEL = "Garde les épaules à l'horizontale"
        const val MSG_WRISTS = "Poignets non visibles sous les épaules"
        const val MSG_SIGNAL = "Signal indisponible (coudes/nez non visibles)"
        const val MSG_LATERAL = "Reste face à la caméra, ne te décale pas"
        const val MSG_AMPLITUDE = "Amplitude insuffisante : recommence"
        const val MSG_EXTEND = "Tends les bras pour reprendre"
        const val MSG_MULTI_PERSON = "Une seule personne dans le champ"
    }
}

/** Compte les personnes à partir des largeurs de visages détectés (pure, testable). */
object PersonCounter {
    fun count(faceWidths: List<Float>, ratio: Double): Int {
        val max = faceWidths.maxOrNull() ?: return 0
        return faceWidths.count { it >= max * ratio }
    }
}
