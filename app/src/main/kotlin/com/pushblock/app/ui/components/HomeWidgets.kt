package com.pushblock.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.TilePalette

/** Dimensions des modules de l'Accueil (docs/DESIGN.md). */
object ModuleDims {
    val TileHeight = 70.dp
    val TileRadius = 18.dp
    val TileGap = 6.dp
    val RingSize = 172.dp
    val RingStroke = 26.dp
    /** Hauteur du module : trois tuiles et leurs deux espaces. */
    val ModuleHeight = TileHeight * 3 + TileGap * 2
}

/**
 * Anneau des pompes du jour : piste #2C2D2F, progression #4FD6C9 aux extrémités arrondies qui part du bas et tourne dans le
 * sens horaire. « Pompes » suit la courbe en haut, « sur [goal] » suit la courbe en bas, à l'intérieur de l'anneau.
 */
@Composable
fun PushUpRing(pushUps: Int, goal: Int, modifier: Modifier = Modifier) {
    val fraction = if (goal <= 0) 0f else (pushUps.toFloat() / goal).coerceIn(0f, 1f)
    val measurer = rememberTextMeasurer()
    Box(modifier.size(ModuleDims.RingSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = ModuleDims.RingStroke.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(PbColors.RingTrack, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            if (fraction > 0f) {
                drawArc(PbColors.RingProgress, 90f, 360f * fraction, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            val center = Offset(size.width / 2, size.height / 2)
            val inner = size.width / 2 - stroke
            val margin = 8.dp.toPx()
            val topStyle = TextStyle(color = PbColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
            val bottomStyle = TextStyle(color = PbColors.RingProgress, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            // Haut : le dessus des lettres reste à [margin] de l'anneau ; bas : la ligne de base est à [margin] de l'anneau.
            val capTop = 13.sp.toPx() * 0.72f
            drawArcText(measurer, "Pompes", topStyle, center, inner - margin - capTop, top = true)
            drawArcText(measurer, "sur $goal", bottomStyle, center, inner - margin, top = false)
            // Nombre : centré exactement (boîte de texte centrée sur le centre de l'anneau).
            val number = measurer.measure(
                "$pushUps", TextStyle(color = PbColors.TextPrimary, fontSize = if (pushUps >= 100) 36.sp else 42.sp),
                softWrap = false, maxLines = 1,
            )
            drawText(number, topLeft = Offset(center.x - number.size.width / 2f, center.y - number.size.height / 2f))
        }
    }
}

/** Gabarit d'un texte posé sur un arc : un glyphe à la fois, mesuré puis tourné pour être tangent au cercle. */
private fun DrawScope.drawArcText(
    measurer: TextMeasurer, text: String, style: TextStyle, center: Offset, radius: Float, top: Boolean,
) {
    val glyphs = text.map { measurer.measure(it.toString(), style, softWrap = false, maxLines = 1) }
    val total = glyphs.sumOf { it.size.width.toDouble() }.toFloat()
    var x = -total / 2
    glyphs.forEach { g ->
        val w = g.size.width.toFloat()
        val angle = Math.toDegrees(((x + w / 2) / radius).toDouble()).toFloat()
        // Haut : glyphe posé au sommet (lettres vers l'extérieur), tourné vers la droite. Bas : posé en bas (lettres vers le centre),
        // tourné vers la gauche pour que la lecture reste de gauche à droite.
        val anchor = Offset(center.x, if (top) center.y - radius else center.y + radius)
        rotate(if (top) angle else -angle, center) {
            drawText(g, topLeft = Offset(anchor.x - w / 2, anchor.y - g.firstBaseline))
        }
        x += w
    }
}

/**
 * Tuile de module : 70 dp, rayon 18 dp, pastille à gauche, deux lignes de texte. [gauge] (0..1, null = aucune) : le fond sert de
 * jauge horizontale, la partie claire de la palette occupe cette part à partir de la gauche. [cookieBadge] remplace la capsule verticale par une pastille « cookie ».
 */
@Composable
fun ModuleTile(
    palette: TilePalette, icon: ImageVector, value: String, label: String,
    modifier: Modifier = Modifier, gauge: Float? = null, valueFirst: Boolean = false, cookieBadge: Boolean = false,
) {
    val shape = RoundedCornerShape(ModuleDims.TileRadius)
    Row(
        modifier.height(ModuleDims.TileHeight).clip(shape).background(palette.background)
            .drawBehind { if (gauge != null) drawRect(palette.gaugeLight, size = Size(size.width * gauge.coerceIn(0f, 1f), size.height)) }
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cookieBadge) {
            Box(Modifier.size(46.dp).clip(CookieShape(12, 0.07f)).background(palette.capsule), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = palette.icon)
            }
        } else {
            Box(Modifier.size(30.dp, 58.dp).clip(RoundedCornerShape(15.dp)).background(palette.capsule), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp), tint = palette.icon)
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.Center) {
            val big = @Composable {
                Text(value, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = palette.value, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            val small = @Composable {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            if (valueFirst) { big(); small() } else { small(); big() }
        }
    }
}

/** Indicateur de pages façon Google : points ronds, le point actif est allongé. */
@Composable
fun PageIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == current
            val w = animateDpAsState(if (active) 20.dp else 8.dp, label = "dot").value
            Box(Modifier.width(w).height(8.dp).clip(CircleShape).background(if (active) PbColors.TextPrimary else PbColors.PagerDotInactive))
        }
    }
}
