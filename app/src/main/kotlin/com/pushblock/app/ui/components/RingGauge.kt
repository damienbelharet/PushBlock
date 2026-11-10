package com.pushblock.app.ui.components

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.clickable
import androidx.compose.runtime.rememberUpdatedState
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.xp.FrNumber
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.paddingFrom
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import com.pushblock.app.R
import com.pushblock.app.home.RingUiState
import com.pushblock.app.ui.theme.HEALTH_CURVED_BOTTOM_AXES
import com.pushblock.app.ui.theme.HEALTH_CURVED_TOP_AXES
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.TNUM
import kotlin.math.PI
import kotlin.math.min

/** Couleurs de l'anneau : [progress] = arc, [bottomLabel] = « sur X » (teal clair en page 1, même bleu que l'arc en page 2). */
enum class RingStyle(val progress: Color, val bottomLabel: Color) {
    DAILY(PbColors.RingProgress, PbColors.RingLabelDaily),
    WEEKLY(PbColors.RingProgressWeekly, PbColors.RingProgressWeekly),
}

/**
 * Anneau de pompes de [diameter] : piste et progression de même épaisseur (15,7 % du diamètre), progression à extrémité arrondie
 * qui part de 6 h dans le sens horaire et reste pleine au-delà de l'objectif. Chiffre central regular, libellé du haut centré à
 * 12 h et « sur X » centré à 6 h, tous deux courbés le long du bord intérieur. Proportions mesurées sur docs/ref (measure.py).
 * [disabled] : anneau gris désaturé (protection coupée). Un Canvas n'a pas de taille intrinsèque : le diamètre est imposé.
 */
@Composable
fun RingGauge(
    ring: RingUiState, diameter: Dp, modifier: Modifier = Modifier, disabled: Boolean = false,
    style: RingStyle = RingStyle.DAILY, onClick: (() -> Unit)? = null, reveal: Reveal = Reveal.Settled, memoryKey: String? = null,
) {
    // Arc et chiffre : UN SEUL avancement (GaugeFill) à l'apparition ; ensuite, une valeur qui change est suivie de l'ancienne à la nouvelle.
    // L'arc est plafonné à 100 % (fraction bornée), le chiffre va jusqu'à la vraie valeur.
    val shown = rememberGauge(memoryKey, ring.fraction, ring.value.toFloat(), reveal.p(PbMotion.GaugeFill, PbMotion.Decelerate))
    val progress = rememberUpdatedState(shown.fraction)
    val accent = if (disabled) PbColors.Outline else style.progress
    val bottomColor = (if (disabled) PbColors.Outline else style.bottomLabel).toArgb()
    val topColor = PbColors.RingLabelTop.toArgb()
    val track = PbColors.RingTrack
    val context = LocalContext.current
    Box(
        modifier.size(diameter).clip(CircleShape)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .clearAndSetSemantics { contentDescription = ring.description }
            .drawWithCache {
                val d = size.minDimension
                val stroke = d * STROKE_RATIO
                val arcTopLeft = Offset(stroke / 2, stroke / 2)
                val arcSize = Size(d - stroke, d - stroke)
                val text = CurvedLabels(context, d, ring.topLabel, "sur ${ring.goal}", topColor, bottomColor)
                onDrawBehind {
                    drawArc(track, 0f, 360f, false, arcTopLeft, arcSize, style = Stroke(stroke))
                    val sweep = 360f * progress.value
                    if (sweep > 0f) {
                        drawArc(accent, 90f, sweep, false, arcTopLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    drawIntoCanvas { text.draw(it.nativeCanvas) }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        // Taille fixée par le diamètre (px exacts, indépendants de l'échelle de police) : le nombre ne peut jamais déborder.
        // La capitale du chiffre fait 12,7 % de D ; sa ligne de base est à 0,0635 D sous le centre (chiffre centré sur l'anneau).
        val density = LocalDensity.current
        // Taille et largeur calculées sur la valeur FINALE : le chiffre qui défile ne change ni la taille ni la place du texte (aligné à droite dans la largeur finale).
        val digits = ring.value.toString().length
        val shrink = if (digits <= 4) 1f else 4f / digits
        val size = with(density) { (diameter * DIGIT_RATIO * shrink).toSp() }
        val digitModifier = Modifier.paddingFrom(FirstBaseline, before = diameter * (0.5f + DIGIT_CAP_RATIO / 2f * shrink))
        val digitStyle = TextStyle(fontFamily = HealthDigit, fontSize = size, color = PbColors.RingDigit, fontFeatureSettings = TNUM)
        // Largeur du texte FINAL mesurée (un seul texte à l'écran : pas de texte invisible superposé que le détecteur de chevauchement relèverait).
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val finalWidth = with(density) { measurer.measure(FrNumber.format(ring.value), digitStyle, maxLines = 1, softWrap = false).size.width.toDp() }
        Box(Modifier.width(finalWidth)) {
            BasicText(
                FrNumber.format(shown.number.roundToInt()), digitModifier.align(Alignment.TopEnd),
                style = digitStyle, maxLines = 1, softWrap = false,
            )
        }
    }
}

private const val STROKE_RATIO = 0.157f
/** Capitale = 0,127 D (mesuré 0,125 à 0,129) ; la police a une capitale de 0,716 em. */
private const val DIGIT_CAP_RATIO = 0.127f
private const val DIGIT_RATIO = DIGIT_CAP_RATIO / 0.716f
/** Corps des libellés courbes (mesuré sur la largeur d'arc des textes de la référence). */
private const val TOP_LABEL_RATIO = 0.092f
private const val BOTTOM_LABEL_RATIO = 0.096f
/** Écart entre le bord intérieur de l'anneau et la capitale du haut / la ligne de base du bas. */
private const val TOP_GAP_RATIO = 0.015f
private const val BOTTOM_GAP_RATIO = 0.025f
private const val CAP_EM = 0.716f

/**
 * Les deux libellés courbes : Paint et Path créés une seule fois (dans drawWithCache). Haut : arc horaire de 9 h à 3 h, lettres
 * vers l'extérieur ; bas : arc anti-horaire de 9 h à 3 h par 6 h (sens de lecture gauche → droite), lettres vers le centre.
 * Le centrage est calculé à la main (offset = (longueur de l'arc − largeur du texte) / 2) car drawTextOnPath ignore
 * Paint.Align.CENTER, ce qui posait les libellés à 3 h.
 */
private class CurvedLabels(
    context: Context, d: Float, private val top: String, private val bottom: String, topColor: Int, bottomColor: Int,
) {
    private val typeface: Typeface = ResourcesCompat.getFont(context, R.font.google_sans_flex) ?: Typeface.DEFAULT_BOLD
    private val topPaint = paint(topColor, d * TOP_LABEL_RATIO, HEALTH_CURVED_TOP_AXES)
    private val bottomPaint = paint(bottomColor, d * BOTTOM_LABEL_RATIO, HEALTH_CURVED_BOTTOM_AXES)
    private val topPath = Path()
    private val bottomPath = Path()
    private val topOffset: Float
    private val bottomOffset: Float

    init {
        val inner = d / 2 - d * STROKE_RATIO
        // Haut : la capitale touche presque le bord intérieur ; bas : la ligne de base en est proche, les lettres montent vers le centre.
        val rTop0 = inner - d * TOP_GAP_RATIO
        val rBottom = inner - d * BOTTOM_GAP_RATIO
        fit(topPaint, top, rTop0)
        fit(bottomPaint, bottom, rBottom)
        val rTop = rTop0 - CAP_EM * topPaint.textSize
        val c = d / 2
        topPath.addArc(RectF(c - rTop, c - rTop, c + rTop, c + rTop), 180f, 180f)
        bottomPath.addArc(RectF(c - rBottom, c - rBottom, c + rBottom, c + rBottom), 180f, -180f)
        topOffset = (PI * rTop - topPaint.measureText(top)).toFloat() / 2f
        bottomOffset = (PI * rBottom - bottomPaint.measureText(bottom)).toFloat() / 2f
    }

    fun draw(canvas: android.graphics.Canvas) {
        canvas.drawTextOnPath(top, topPath, topOffset, 0f, topPaint)
        canvas.drawTextOnPath(bottom, bottomPath, bottomOffset, 0f, bottomPaint)
    }

    private fun paint(color: Int, px: Float, axes: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = px
        textAlign = Paint.Align.LEFT
        typeface = this@CurvedLabels.typeface
        fontVariationSettings = axes
        fontFeatureSettings = TNUM // « sur 50 » : un objectif qui change ne déplace pas le texte courbé
    }

    /** Réduit la taille tant que le texte dépasse 80 % du demi-cercle de rayon [r] (ex. « sur 1500 » dans un petit anneau). */
    private fun fit(p: Paint, text: String, r: Float) {
        val max = (PI * r * 0.8).toFloat()
        while (p.measureText(text) > max && p.textSize > 6f) p.textSize -= 0.5f
    }
}
