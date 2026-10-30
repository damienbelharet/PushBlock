package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sceau « atteint » de Health (barres, listes, mini-graphiques, objectifs) : 12 pétales ronds et une coche sombre à bouts arrondis.
 * Géométrie ajustée sur health_energy_s (barre et liste) et health_energy_a : rayon extérieur R = 1, 12 cercles de pétale de rayon
 * 0,155 centrés à 0,845, réunis à un disque de rayon 0,775 (écart quadratique 0,024 sur le profil polaire, rmin/rmax mesuré 0,71-0,73).
 * Coche : trait de 0,044 D (au moins 1,1 dp), sommets (−0,19 ; 0), (−0,075 ; 0,115), (0,165 ; −0,125) en unités de D depuis le centre.
 */
object SealGeometry {
    const val LOBES = 12
    const val PETAL_CENTER = 0.845f
    const val PETAL_RADIUS = 0.155f
    const val CORE = 0.775f
    const val CHECK_STROKE = 0.044f

    /** Rayon du contour (R = 1) dans la direction [theta], pétales aux angles k × 30° (haut, bas, gauche, droite compris). */
    fun radius(theta: Double): Double {
        var r = CORE.toDouble()
        for (k in 0 until LOBES) {
            var d = theta - k * 2 * PI / LOBES
            d = (d + PI).mod(2 * PI) - PI
            val disc = PETAL_RADIUS.toDouble().let { it * it } - (PETAL_CENTER * sin(d)).let { it * it }
            if (disc >= 0) r = max(r, PETAL_CENTER * cos(d) + sqrt(disc))
        }
        return r
    }
}

private val unitOutline: List<Pair<Float, Float>> by lazy {
    (0 until 720).map { i ->
        val t = i * 2 * PI / 720
        val r = SealGeometry.radius(t)
        (r * cos(t)).toFloat() to (r * sin(t)).toFloat()
    }
}

/** Contour du sceau pour un diamètre [d] (px), centré en (d/2, d/2). */
fun sealPath(d: Float): Path = Path().apply {
    val h = d / 2f
    unitOutline.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(h + x * h, h + y * h) else lineTo(h + x * h, h + y * h) }
    close()
}

/** Sceau de diamètre [d] à [topLeft] : fond dentelé et coche [check]. [minStroke] : épaisseur minimale de la coche (px). */
fun DrawScope.drawSealBadge(topLeft: Offset, d: Float, fill: Color, check: Color, minStroke: Float = 1.1.dp.toPx()) {
    translate(topLeft.x, topLeft.y) {
        drawPath(sealPath(d), fill)
        val c = d / 2f
        val p = Path().apply {
            moveTo(c - 0.19f * d, c); lineTo(c - 0.075f * d, c + 0.115f * d); lineTo(c + 0.165f * d, c - 0.125f * d)
        }
        drawPath(p, check, style = Stroke(width = max(SealGeometry.CHECK_STROKE * d, minStroke), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun SealBadge(size: Dp, fill: Color, check: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawSealBadge(Offset.Zero, this.size.minDimension, fill, check) }
}

/**
 * Coche d'une barre « jour validé » (Exercise days de Health, health_onglet_2_cartes : barre de 54 × 132 px) : trait de 6 px (0,111 de la largeur
 * de barre), extrémités plates, sommets (−14,5 ; −0,5), (−5 ; 9), (13 ; −9,5) px du centre de la barre, centrée verticalement. Au-delà de 18 dp
 * de large, la coche garde la taille d'une barre de 18 dp. Mesuré : 33 × 25 px ; couleur = ton « coche » de la métrique (Health y met un bleu marine #062E6E).
 */
fun DrawScope.drawDayCheck(center: Offset, barWidth: Float, color: Color) {
    val w = minOf(barWidth, 18.dp.toPx())
    val u = w / 54f
    val k = 1.06f * u // les sommets mesurés donnent 33 × 25 px ; à 1,0 on obtenait 31 × 24 px
    val p = Path().apply {
        moveTo(center.x - 14.5f * k, center.y - 0.5f * k); lineTo(center.x - 5f * k, center.y + 9f * k); lineTo(center.x + 13f * k, center.y - 9.5f * k)
    }
    drawPath(p, color, style = Stroke(width = 6f * u, cap = StrokeCap.Butt, join = StrokeJoin.Miter))
}
