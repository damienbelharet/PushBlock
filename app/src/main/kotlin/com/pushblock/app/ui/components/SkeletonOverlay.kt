package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.pushblock.app.pushup.BodySide
import com.pushblock.app.pushup.DetectorSnapshot
import com.pushblock.app.pushup.LandmarkType

private data class Segment(val a: LandmarkType, val b: LandmarkType, val side: BodySide?)

private val SEGMENTS = listOf(
    Segment(LandmarkType.LEFT_SHOULDER, LandmarkType.LEFT_ELBOW, BodySide.LEFT),
    Segment(LandmarkType.LEFT_ELBOW, LandmarkType.LEFT_WRIST, BodySide.LEFT),
    Segment(LandmarkType.LEFT_SHOULDER, LandmarkType.LEFT_HIP, BodySide.LEFT),
    Segment(LandmarkType.LEFT_HIP, LandmarkType.LEFT_ANKLE, BodySide.LEFT),
    Segment(LandmarkType.RIGHT_SHOULDER, LandmarkType.RIGHT_ELBOW, BodySide.RIGHT),
    Segment(LandmarkType.RIGHT_ELBOW, LandmarkType.RIGHT_WRIST, BodySide.RIGHT),
    Segment(LandmarkType.RIGHT_SHOULDER, LandmarkType.RIGHT_HIP, BodySide.RIGHT),
    Segment(LandmarkType.RIGHT_HIP, LandmarkType.RIGHT_ANKLE, BodySide.RIGHT),
    Segment(LandmarkType.LEFT_SHOULDER, LandmarkType.RIGHT_SHOULDER, null),
    Segment(LandmarkType.LEFT_HIP, LandmarkType.RIGHT_HIP, null),
)

/**
 * Squelette par-dessus l'aperçu. Vert = côté retenu, bleu clair = autre côté,
 * rouge translucide = landmark sous le seuil de confiance.
 */
@Composable
fun SkeletonOverlay(snapshot: DetectorSnapshot?, minLikelihood: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = snapshot ?: return@Canvas
        val frame = s.frame ?: return@Canvas
        val fit = ImageFit.fitCenter(size.width, size.height, s.imageWidth.toFloat(), s.imageHeight.toFloat())
        val chosen = s.measurement?.side

        fun point(type: LandmarkType): Offset? =
            frame.landmarks[type]?.let { Offset(fit.mapX(it.x), fit.mapY(it.y)) }

        for (seg in SEGMENTS) {
            val la = frame.landmarks[seg.a] ?: continue
            val lb = frame.landmarks[seg.b] ?: continue
            val ok = minOf(la.inFrameLikelihood, lb.inFrameLikelihood) >= minLikelihood
            val color = when {
                !ok -> Color(0x66FF5252)
                seg.side == chosen && chosen != null -> Color(0xFF00E676)
                else -> Color(0xFF90CAF9)
            }
            drawLine(
                color,
                point(seg.a) ?: continue,
                point(seg.b) ?: continue,
                strokeWidth = if (seg.side == chosen && chosen != null) 9f else 5f,
            )
        }
        for ((type, lm) in frame.landmarks) {
            val p = point(type) ?: continue
            drawCircle(
                if (lm.inFrameLikelihood >= minLikelihood) Color.White else Color(0x99FF5252),
                radius = 8f,
                center = p,
            )
        }
    }
}
