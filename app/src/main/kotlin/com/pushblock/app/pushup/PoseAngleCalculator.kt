package com.pushblock.app.pushup

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Mesure géométrique issue d'une frame, sur le côté le plus fiable. */
data class PoseMeasurement(
    val side: BodySide,
    val elbowAngleDeg: Double,
    /** Angle épaule-hanche-cheville (180 = corps droit). */
    val bodyAlignmentDeg: Double,
    /** Inclinaison épaule->cheville par rapport à l'horizontale (0 = couché, 90 = debout). */
    val bodyTiltDeg: Double,
    val isInPushUpPosition: Boolean,
    /** Confiance du côté retenu (pire landmark du côté). */
    val inFrameLikelihood: Float,
)

/** [config] est modifiable à chaud (écran de test). Non thread-safe. */
class PoseAngleCalculator(var config: PushUpConfig = PushUpConfig()) {

    /** Angle en degrés (0..180) au sommet [b] entre les segments b->a et b->c. */
    fun angle(a: Landmark, b: Landmark, c: Landmark): Double {
        val v1x = (a.x - b.x).toDouble()
        val v1y = (a.y - b.y).toDouble()
        val v2x = (c.x - b.x).toDouble()
        val v2y = (c.y - b.y).toDouble()
        val cross = v1x * v2y - v1y * v2x
        val dot = v1x * v2x + v1y * v2y
        return Math.toDegrees(atan2(abs(cross), dot))
    }

    /**
     * Côté dont les landmarks ont la meilleure confiance (le pire landmark du côté fait foi).
     * Retourne null si aucun côté n'atteint le seuil configuré.
     */
    fun selectSide(frame: PoseFrame): BodySide? {
        val left = sideConfidence(frame, BodySide.LEFT)
        val right = sideConfidence(frame, BodySide.RIGHT)
        val (side, score) = if (left >= right) BodySide.LEFT to left else BodySide.RIGHT to right
        return if (score >= config.minInFrameLikelihood) side else null
    }

    /** Meilleure confiance parmi les deux côtés (pour affichage debug), 0 si aucune donnée. */
    fun bestSideConfidence(frame: PoseFrame): Float =
        maxOf(sideConfidence(frame, BodySide.LEFT), sideConfidence(frame, BodySide.RIGHT))

    /** Null si aucun côté n'est assez visible. */
    fun measure(frame: PoseFrame): PoseMeasurement? {
        val side = selectSide(frame) ?: return null
        return measureSide(frame, side)
    }

    /** Mesure sur un côté imposé (verrouillage du côté) ; null si landmarks manquants. */
    fun measureSide(frame: PoseFrame, side: BodySide): PoseMeasurement? {
        val (shoulder, elbow, wrist, hip, ankle) = landmarksOf(frame, side) ?: return null

        val elbowAngle = angle(shoulder, elbow, wrist)
        val alignment = angle(shoulder, hip, ankle)
        val dx = abs((ankle.x - shoulder.x).toDouble())
        val dy = abs((ankle.y - shoulder.y).toDouble())
        val tilt = if (hypot(dx, dy) == 0.0) 90.0 else Math.toDegrees(atan2(dy, dx))

        val inPosition = tilt <= config.maxBodyTiltDeg && alignment >= config.minBodyAlignmentDeg
        return PoseMeasurement(side, elbowAngle, alignment, tilt, inPosition, sideConfidence(frame, side))
    }

    private data class SideLandmarks(
        val shoulder: Landmark, val elbow: Landmark, val wrist: Landmark,
        val hip: Landmark, val ankle: Landmark,
    )

    private fun landmarksOf(frame: PoseFrame, side: BodySide): SideLandmarks? {
        val types = typesOf(side)
        val l = types.map { frame.landmarks[it] ?: return null }
        return SideLandmarks(l[0], l[1], l[2], l[3], l[4])
    }

    fun sideConfidence(frame: PoseFrame, side: BodySide): Float =
        typesOf(side).minOf { frame.landmarks[it]?.inFrameLikelihood ?: 0f }

    private fun typesOf(side: BodySide): List<LandmarkType> = when (side) {
        BodySide.LEFT -> listOf(
            LandmarkType.LEFT_SHOULDER, LandmarkType.LEFT_ELBOW, LandmarkType.LEFT_WRIST,
            LandmarkType.LEFT_HIP, LandmarkType.LEFT_ANKLE,
        )
        BodySide.RIGHT -> listOf(
            LandmarkType.RIGHT_SHOULDER, LandmarkType.RIGHT_ELBOW, LandmarkType.RIGHT_WRIST,
            LandmarkType.RIGHT_HIP, LandmarkType.RIGHT_ANKLE,
        )
    }
}
