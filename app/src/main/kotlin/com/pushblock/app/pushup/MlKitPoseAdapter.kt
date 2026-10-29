package com.pushblock.app.pushup

import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseLandmark

/** ML Kit -> PoseFrame (seul endroit du moteur qui connaît ML Kit). */
object MlKitPoseAdapter {
    private val mapping = mapOf(
        LandmarkType.NOSE to PoseLandmark.NOSE,
        LandmarkType.LEFT_SHOULDER to PoseLandmark.LEFT_SHOULDER,
        LandmarkType.LEFT_ELBOW to PoseLandmark.LEFT_ELBOW,
        LandmarkType.LEFT_WRIST to PoseLandmark.LEFT_WRIST,
        LandmarkType.LEFT_HIP to PoseLandmark.LEFT_HIP,
        LandmarkType.LEFT_ANKLE to PoseLandmark.LEFT_ANKLE,
        LandmarkType.RIGHT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
        LandmarkType.RIGHT_ELBOW to PoseLandmark.RIGHT_ELBOW,
        LandmarkType.RIGHT_WRIST to PoseLandmark.RIGHT_WRIST,
        LandmarkType.RIGHT_HIP to PoseLandmark.RIGHT_HIP,
        LandmarkType.RIGHT_ANKLE to PoseLandmark.RIGHT_ANKLE,
    )

    /** [uprightWidth] : largeur de l'image redressée (cf. [PoseOrientation]). Null si aucune pose. */
    fun toFrame(pose: Pose, timestampMs: Long, uprightWidth: Int, mirror: Boolean): PoseFrame? {
        val map = HashMap<LandmarkType, Landmark>()
        for ((type, mlType) in mapping) {
            val lm = pose.getPoseLandmark(mlType) ?: continue
            map[type] = PoseOrientation.toDisplaySpace(
                lm.position.x, lm.position.y, lm.inFrameLikelihood, uprightWidth, mirror,
            ).copy(z = lm.position3D.z)
        }
        return if (map.isEmpty()) null else PoseFrame(timestampMs, map)
    }
}
