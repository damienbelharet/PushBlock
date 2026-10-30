package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Jauge de la vue J (clone d'Energy Burned) : arc ouvert en bas de 290°, départ à 125° (sens horaire depuis 3 h), 78 dp de diamètre
 * extérieur, trait 12,3 dp à extrémités arrondies, piste en teinte sombre, icône de 16 × 20 dp au centre. Mesuré sur health_energy_j
 * (234 px de diamètre, trait 37 px, balayage 289°). Reste pleine au-delà de l'objectif.
 */
@Composable
fun ProgressGauge(fraction: Float, colors: MetricColors, modifier: Modifier = Modifier, icon: @Composable (tint: androidx.compose.ui.graphics.Color) -> Unit) {
    Box(modifier.size(GaugeDims.Diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(GaugeDims.Diameter)) {
            val stroke = GaugeDims.Stroke.toPx()
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(colors.track, GaugeDims.START, GaugeDims.SWEEP, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            val sweep = GaugeDims.SWEEP * fraction.coerceIn(0f, 1f)
            if (sweep > 0f) drawArc(colors.light, GaugeDims.START, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        icon(colors.light)
    }
}

object GaugeDims {
    val Diameter = 78.dp
    val Stroke = 12.3.dp
    val Icon = 20.dp
    const val START = 125f
    const val SWEEP = 290f
}
