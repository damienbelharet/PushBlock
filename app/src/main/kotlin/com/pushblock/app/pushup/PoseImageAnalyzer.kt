package com.pushblock.app.pushup

import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executor

/**
 * CameraX -> ML Kit -> [PushUpDetector].
 *
 * [executor] doit être le même exécuteur mono-thread que celui passé à ImageAnalysis.setAnalyzer :
 * ainsi analyse, détecteur et publication des snapshots restent sur un seul thread.
 */
class PoseImageAnalyzer(
    private val detector: PushUpDetector,
    private val executor: Executor,
    private val onSnapshot: (DetectorSnapshot) -> Unit,
) : ImageAnalysis.Analyzer {

    /** True pour la caméra frontale (miroir horizontal de l'affichage). */
    @Volatile
    var mirror: Boolean = true

    /** Active le comptage de personnes (détection de visages, coûteuse) : mode FACE uniquement. */
    @Volatile
    var detectFaces: Boolean = false

    /** Ratio de taille de visage à partir duquel une autre personne compte (cf. [PersonCounter]). */
    @Volatile
    var otherPersonFaceRatio: Double = 0.35

    @Volatile
    private var closed = false

    private val faceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).build(),
        )
    }

    private val poseDetector: PoseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build(),
    )

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val media = imageProxy.image
        if (closed || media == null) {
            imageProxy.close()
            return
        }
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            val (w, h) = PoseOrientation.uprightSize(imageProxy.width, imageProxy.height, rotation)
            val timestampMs = imageProxy.imageInfo.timestamp / 1_000_000
            val useMirror = mirror
            val input = InputImage.fromMediaImage(media, rotation)
            val poseTask = poseDetector.process(input)
            val faceTask = if (detectFaces) faceDetector.process(input) else null
            Tasks.whenAllComplete(listOfNotNull(poseTask, faceTask))
                .addOnCompleteListener(executor) {
                    try {
                        val pose: Pose? = if (poseTask.isSuccessful) poseTask.result else null
                        val frame = pose?.let { MlKitPoseAdapter.toFrame(it, timestampMs, w, useMirror) }
                        val persons = if (faceTask != null && faceTask.isSuccessful) {
                            val widths = faceTask.result.map { f -> f.boundingBox.width().toFloat() }
                            if (widths.isEmpty()) 1 else PersonCounter.count(widths, otherPersonFaceRatio)
                        } else 1
                        onSnapshot(detector.process(frame, timestampMs, w, h, rotation, persons))
                    } finally {
                        imageProxy.close()
                    }
                }
        } catch (e: Exception) {
            imageProxy.close()
        }
    }

    fun close() {
        closed = true
        poseDetector.close()
        faceDetector.close()
    }
}
