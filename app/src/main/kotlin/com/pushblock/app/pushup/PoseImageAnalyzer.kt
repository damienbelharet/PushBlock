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
import java.util.concurrent.Executors

/**
 * CameraX -> ML Kit -> [PushUpDetector].
 *
 * Les listeners des Task ML Kit utilisent [LISTENER_EXECUTOR], mono-thread daemon JAMAIS arrêté (hors du
 * thread principal, et jamais l'exécuteur d'analyse CameraX qui est arrêté à la sortie de l'écran :
 * sinon RejectedExecutionException). Après [close], les résultats tardifs sont ignorés.
 */
class PoseImageAnalyzer(
    private val detector: PushUpDetector,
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

    /** Détection de visages une frame sur [FACE_DETECTION_INTERVAL] seulement (coûteuse) ; dernier compte conservé entre-temps. */
    private var framesSinceFaces = FACE_DETECTION_INTERVAL
    @Volatile
    private var lastPersonCount = 1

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
            val faceTask = if (detectFaces && ++framesSinceFaces >= FACE_DETECTION_INTERVAL) {
                framesSinceFaces = 0
                faceDetector.process(input)
            } else null
            if (!detectFaces) { framesSinceFaces = FACE_DETECTION_INTERVAL; lastPersonCount = 1 }
            Tasks.whenAllComplete(listOfNotNull(poseTask, faceTask))
                .addOnCompleteListener(LISTENER_EXECUTOR) {
                    try {
                        if (closed) return@addOnCompleteListener
                        val pose: Pose? = if (poseTask.isSuccessful) poseTask.result else null
                        val frame = pose?.let { MlKitPoseAdapter.toFrame(it, timestampMs, w, useMirror) }
                        if (faceTask != null && faceTask.isSuccessful) {
                            val widths = faceTask.result.map { f -> f.boundingBox.width().toFloat() }
                            lastPersonCount = if (widths.isEmpty()) 1 else PersonCounter.count(widths, otherPersonFaceRatio)
                        }
                        val persons = lastPersonCount
                        onSnapshot(detector.process(frame, timestampMs, w, h, rotation, persons))
                    } finally {
                        imageProxy.close()
                    }
                }
        } catch (e: Exception) {
            imageProxy.close()
        }
    }

    companion object {
        /** ~1 s à 29 FPS. */
        const val FACE_DETECTION_INTERVAL = 10

        /** Jamais arrêté (un seul thread daemon pour toute l'appli). */
        private val LISTENER_EXECUTOR = Executors.newSingleThreadExecutor { r ->
            Thread(r, "pose-listener").apply { isDaemon = true }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { poseDetector.close() }
        runCatching { faceDetector.close() }
    }
}
