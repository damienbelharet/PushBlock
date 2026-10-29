package com.pushblock.app.pushup

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Fenêtre glissante d'une seconde pour mesurer la cadence d'analyse. */
class FpsMeter(private val windowMs: Long = 1000) {
    private val stamps = ArrayDeque<Long>()

    fun tick(nowMs: Long): Double {
        stamps.addLast(nowMs)
        while (stamps.size > 1 && nowMs - stamps.first() > windowMs) stamps.removeFirst()
        if (stamps.size < 2) return 0.0
        val span = stamps.last() - stamps.first()
        return if (span <= 0) 0.0 else (stamps.size - 1) * 1000.0 / span
    }

    fun reset() = stamps.clear()
}

/** Tout ce que l'écran de test affiche pour une frame analysée. */
data class DetectorSnapshot(
    val timestampMs: Long,
    val state: PushUpState,
    val measurement: PoseMeasurement?,
    val bestLikelihood: Float,
    val leftLikelihood: Float,
    val rightLikelihood: Float,
    /** Landmarks en repère d'affichage (redressés + miroir), null si aucune pose. */
    val frame: PoseFrame?,
    /** Taille de l'image redressée dans laquelle [frame] est exprimée. */
    val imageWidth: Int,
    val imageHeight: Int,
    val fps: Double,
    val viewMode: ViewMode = ViewMode.PROFILE,
    /** Rotation appliquée par CameraX pour redresser l'image (0/90/180/270). */
    val rotationDegrees: Int = 0,
    /** Personnes détectées dans le cadre (visages ; 1 par défaut si non mesuré). */
    val personCount: Int = 1,
    /** Mode FACE uniquement. */
    val front: FrontState? = null,
    val frontSignals: FrontSignals? = null,
) {
    val isPortrait: Boolean get() = imageHeight >= imageWidth
}

/**
 * Assemble compteur + calculateur + FPS. Pure Kotlin.
 * [process] doit être appelé depuis un seul thread ; [updateConfig] et [reset] peuvent l'être
 * depuis n'importe quel thread (ils sont appliqués au prochain [process]).
 */
class PushUpDetector(initialConfig: PushUpConfig = PushUpConfig(), initialFront: FrontConfig = FrontConfig()) {
    private val calculator = PoseAngleCalculator(initialConfig)
    private val counter = PushUpCounter(initialConfig, calculator)
    private val frontCounter = FrontCounter(initialFront)
    private val fpsMeter = FpsMeter()
    private val pendingConfig = AtomicReference<PushUpConfig?>(null)
    private val pendingFrontConfig = AtomicReference<FrontConfig?>(null)
    private val pendingMode = AtomicReference<ViewMode?>(null)
    private val resetRequested = AtomicBoolean(false)
    private val recalibrateRequested = AtomicBoolean(false)

    @Volatile
    var viewMode: ViewMode = ViewMode.PROFILE
        private set

    fun updateConfig(config: PushUpConfig) = pendingConfig.set(config)

    fun updateFrontConfig(config: FrontConfig) = pendingFrontConfig.set(config)

    /** Change de mode de vue (remet les compteurs à zéro au prochain [process]). */
    fun setViewMode(mode: ViewMode) {
        viewMode = mode
        pendingMode.set(mode)
    }

    fun reset() = resetRequested.set(true)

    /** Mode FACE : refait la calibration. */
    fun recalibrate() = recalibrateRequested.set(true)

    /** [frame] = null si ML Kit n'a détecté personne. */
    fun process(
        frame: PoseFrame?, timestampMs: Long, imageWidth: Int, imageHeight: Int,
        rotationDegrees: Int = 0, personCount: Int = 1,
    ): DetectorSnapshot {
        pendingConfig.getAndSet(null)?.let { counter.updateConfig(it) }
        pendingFrontConfig.getAndSet(null)?.let { frontCounter.updateConfig(it) }
        var mode = activeMode
        pendingMode.getAndSet(null)?.let {
            mode = it; activeMode = it
            counter.reset(); frontCounter.reset(); fpsMeter.reset()
        }
        if (resetRequested.getAndSet(false)) {
            counter.reset(); frontCounter.reset()
            fpsMeter.reset()
        }
        if (recalibrateRequested.getAndSet(false)) frontCounter.recalibrate()
        val input = frame ?: PoseFrame(timestampMs, emptyMap())
        val common = { state: PushUpState, m: PoseMeasurement?, front: FrontState?, sig: FrontSignals? ->
            DetectorSnapshot(
                timestampMs = timestampMs,
                state = state,
                measurement = m,
                bestLikelihood = calculator.bestSideConfidence(input),
                leftLikelihood = calculator.sideConfidence(input, BodySide.LEFT),
                rightLikelihood = calculator.sideConfidence(input, BodySide.RIGHT),
                frame = frame,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                fps = fpsMeter.tick(timestampMs),
                viewMode = mode,
                rotationDegrees = rotationDegrees,
                personCount = personCount,
                front = front,
                frontSignals = sig,
            )
        }
        return if (mode == ViewMode.FRONT) {
            val f = frontCounter.process(input, personCount, imageWidth)
            val st = PushUpState(f.count, f.phase, null, f.message, null)
            common(st, null, f, frontCounter.lastSignals)
        } else {
            common(counter.process(input), counter.lastMeasurement, null, null)
        }
    }

    private var activeMode: ViewMode = ViewMode.PROFILE
}
