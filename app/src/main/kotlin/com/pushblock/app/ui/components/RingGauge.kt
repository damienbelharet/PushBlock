package com.pushblock.app.ui.components

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.pushblock.app.home.RingUiState
import com.pushblock.app.ui.theme.PbColors
import kotlin.math.PI
import kotlin.math.min

/**
 * Anneau de pompes de [diameter] : trait épais (13 % du diamètre) à extrémité arrondie, qui part de 6 h dans le sens horaire
 * et reste plein au-delà de l'objectif. Le libellé du haut et « sur X » suivent la courbe, collés au bord intérieur.
 * [disabled] : anneau gris désaturé (protection coupée). Un Canvas n'a pas de taille intrinsèque : le diamètre est imposé.
 */
@Composable
fun RingGauge(
    ring: RingUiState, diameter: Dp, modifier: Modifier = Modifier, disabled: Boolean = false, onClick: (() -> Unit)? = null,
) {
    val progress = animateFloatAsState(ring.fraction, label = "ring")
    val accent = if (disabled) PbColors.Outline else PbColors.RingProgress
    val topColor = PbColors.TextSecondary.toArgb()
    val bottomColor = accent.toArgb()
    val track = PbColors.RingTrack
    val fontScale = min(LocalDensity.current.fontScale, ModuleDims.MaxFontScale)
    Box(
        modifier.size(diameter).clip(CircleShape)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .clearAndSetSemantics { contentDescription = ring.description }
            .drawWithCache {
                val d = size.minDimension
                val stroke = d * STROKE_RATIO
                val arcTopLeft = Offset(stroke / 2, stroke / 2)
                val arcSize = Size(d - stroke, d - stroke)
                val inner = d / 2 - stroke
                val margin = d * 0.04f
                val text = CurvedLabels(
                    d / 2, inner, margin, ring.topLabel, "sur ${ring.goal}", topColor, bottomColor,
                    topPx = min(density * 12f * fontScale, d * 0.085f), bottomPx = min(density * 14f * fontScale, d * 0.1f),
                )
                onDrawBehind {
                    drawArc(track, 0f, 360f, false, arcTopLeft, arcSize, style = Stroke(stroke))
                    val sweep = 360f * progress.value
                    if (sweep > 0f) {
                        drawArc(accent, 90f, sweep, false, arcTopLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    drawIntoCanvas { text.draw(it.nativeCanvas) }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val digits = ring.value.toString().length
        val ratio = when { digits <= 2 -> 0.30f; digits == 3 -> 0.24f; else -> 0.19f }
        // Taille fixée par le diamètre (en dp, indépendante de l'échelle de police) : le nombre ne peut jamais déborder.
        val size = with(LocalDensity.current) { (diameter * ratio).toSp() }
        Text(
            "${ring.value}", fontSize = size, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary,
            maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        )
    }
}

private const val STROKE_RATIO = 0.13f

/**
 * Les deux libellés courbes : Paint et Path créés une seule fois (dans drawWithCache). Haut : arc horaire, lettres vers
 * l'extérieur ; bas : arc anti-horaire (sinon le texte serait à l'envers), lettres vers le centre.
 */
private class CurvedLabels(
    outerR: Float, innerR: Float, margin: Float, private val top: String, private val bottom: String,
    topColor: Int, bottomColor: Int, topPx: Float, bottomPx: Float,
) {
    private val center = outerR
    private val topPaint = paint(topColor, topPx)
    private val bottomPaint = paint(bottomColor, bottomPx)
    private val topPath = Path()
    private val bottomPath = Path()
    private val topOffset: Float
    private val bottomOffset: Float

    init {
        fit(topPaint, top, innerR - margin)
        fit(bottomPaint, bottom, innerR - margin)
        // Ligne de base du haut : rayon intérieur − marge − |ascent| ; du bas : rayon intérieur − marge − descent.
        val rTop = innerR - margin + topPaint.fontMetrics.ascent
        val rBottom = innerR - margin - bottomPaint.fontMetrics.descent
        topPath.addArc(RectF(center - rTop, center - rTop, center + rTop, center + rTop), 180f, 180f)
        bottomPath.addArc(RectF(center - rBottom, center - rBottom, center + rBottom, center + rBottom), 180f, -180f)
        // Paint.Align.CENTER + moitié de la longueur de l'arc = texte centré au sommet / au creux.
        topOffset = (PI * rTop / 2).toFloat()
        bottomOffset = (PI * rBottom / 2).toFloat()
    }

    fun draw(canvas: android.graphics.Canvas) {
        canvas.drawTextOnPath(top, topPath, topOffset, 0f, topPaint)
        canvas.drawTextOnPath(bottom, bottomPath, bottomOffset, 0f, bottomPaint)
    }

    private fun paint(color: Int, px: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = px
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
        letterSpacing = 0.08f
    }

    /** Réduit la taille tant que le texte est plus long que 90 % de l'arc de rayon [r] (ex. « sur 1500 » dans un petit anneau). */
    private fun fit(p: Paint, text: String, r: Float) {
        val max = (PI * r * 0.9).toFloat()
        while (p.measureText(text) > max && p.textSize > 6f) p.textSize -= 1f
    }
}
