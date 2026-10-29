package com.pushblock.app.pushup

/** Fabrique de frames simulées (vue de profil, y vers le bas). */
object PoseTestUtils {
    const val FRAME_MS = 33L

    /**
     * Corps horizontal le long de l'axe x (cheville 0, hanche 200, épaule 400) si [standing] = false,
     * vertical sinon. Le coude est placé sous l'épaule ; le poignet donne l'angle voulu.
     */
    fun frame(
        t: Long,
        elbowAngle: Double,
        standing: Boolean = false,
        leftLikelihood: Float = 0.9f,
        rightLikelihood: Float = 0.9f,
        rightElbowAngle: Double = elbowAngle,
    ): PoseFrame {
        val map = HashMap<LandmarkType, Landmark>()
        fun side(
            likelihood: Float, angle: Double,
            sh: LandmarkType, el: LandmarkType, wr: LandmarkType, hi: LandmarkType, an: LandmarkType,
        ) {
            val shoulder: Pair<Float, Float>
            val hip: Pair<Float, Float>
            val ankle: Pair<Float, Float>
            if (standing) {
                shoulder = 400f to 100f; hip = 400f to 300f; ankle = 400f to 500f
            } else {
                shoulder = 400f to 300f; hip = 200f to 300f; ankle = 0f to 300f
            }
            val rad = Math.toRadians(angle)
            val elbow = shoulder.first to shoulder.second + 150f
            val wrist = (elbow.first + 150f * Math.sin(rad).toFloat()) to
                (elbow.second - 150f * Math.cos(rad).toFloat())
            map[sh] = Landmark(shoulder.first, shoulder.second, likelihood)
            map[el] = Landmark(elbow.first, elbow.second, likelihood)
            map[wr] = Landmark(wrist.first, wrist.second, likelihood)
            map[hi] = Landmark(hip.first, hip.second, likelihood)
            map[an] = Landmark(ankle.first, ankle.second, likelihood)
        }
        side(leftLikelihood, elbowAngle, LandmarkType.LEFT_SHOULDER, LandmarkType.LEFT_ELBOW,
            LandmarkType.LEFT_WRIST, LandmarkType.LEFT_HIP, LandmarkType.LEFT_ANKLE)
        side(rightLikelihood, rightElbowAngle, LandmarkType.RIGHT_SHOULDER, LandmarkType.RIGHT_ELBOW,
            LandmarkType.RIGHT_WRIST, LandmarkType.RIGHT_HIP, LandmarkType.RIGHT_ANKLE)
        return PoseFrame(t, map)
    }

    /** Liste d'angles : [hold] frames à [top], descente, [bottomHold] en bas, remontée, [topHold] en haut. */
    fun repAngles(
        top: Double = 170.0, bottom: Double = 60.0,
        down: Int = 15, bottomHold: Int = 3, up: Int = 15, topHold: Int = 5,
    ): List<Double> {
        val a = ArrayList<Double>()
        for (i in 1..down) a += top + (bottom - top) * i / down
        repeat(bottomHold) { a += bottom }
        for (i in 1..up) a += bottom + (top - bottom) * i / up
        repeat(topHold) { a += top }
        return a
    }

    fun feed(
        counter: PushUpCounter, angles: List<Double>, startMs: Long = 0, standing: Boolean = false,
    ): Long {
        var t = startMs
        for (angle in angles) {
            counter.process(frame(t, angle, standing))
            t += FRAME_MS
        }
        return t
    }
}
