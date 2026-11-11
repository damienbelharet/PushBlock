package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.mouvement.BarStagger
import com.pushblock.app.progress.DetailModel
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbMotion

/** Dimensions du mini-graphique des cartes du hub (docs/ref/progress/fitness_6, carte « Steps », 3 px = 1 dp). */
object MiniDims {
    /** Zone : 462 px ; 7 cases de 66 px (22 dp) ; barre 54 px (18 dp), écart 4 dp (mesuré à mi-hauteur : plus bas, l'extrémité arrondie fait paraître 48 px). */
    val Width = 154.dp
    val Slot = 22.dp
    val Bar = 18.dp
    /** Hauteur de la barre maximale : 131 px. Ligne de base à 132 px du haut du canevas. */
    val Plot = 43.7.dp
    val Base = 44.dp
    /** Barre de valeur faible : pilule aplatie de 27 px au moins. */
    val MinBar = 9.dp
    val GoalLine = 1.dp
    /** Sceau : 42-43 px (barre − 11 px), décalé de 2 dp du haut de la barre. */
    val SealInset = 1.8.dp
    val SealTop = 2.dp
    /** Lettre : ligne de base à 193 px du haut du canevas ; disque du jour : 57 px, centré à 176,5 px. */
    val LetterBase = 64.3.dp
    val DiscDiameter = 19.dp
    val DiscCenter = 58.8.dp
    val Height = 69.dp
}

/**
 * Mini-graphique d'une carte du hub : 7 jours glissants (barres en pilule, ligne d'objectif, sceaux), lettres des jours dessous et
 * disque gris sur le jour courant. [model] vient du même calcul que l'écran détail (vue S). Jours oui/non : barres pleines hauteur,
 * claires avec coche si validé, sombres sinon.
 *
 * Mouvement (docs/PLAN_mouvement.md §23) : à l'apparition de la carte ([reveal]), les barres montent depuis la base, une après l'autre ([BarStagger] : la 7e part
 * à 180 ms), puis chaque sceau (ou coche) se pose en `Pop` à la fin de la montée de sa barre. Ligne d'objectif et lettres sont posées. Une barre dont la valeur
 * change glisse de l'ancienne à la nouvelle hauteur ([memoryKey] : mémoire de la session, jamais de rejeu depuis 0). Sans [reveal] ni mémoire : tout posé.
 */
@Composable
fun MiniBars(model: DetailModel, colors: MetricColors, modifier: Modifier = Modifier, reveal: Reveal = Reveal.Settled, memoryKey: String? = null) {
    val measurer = rememberTextMeasurer()
    val letter = TextStyle(fontFamily = HealthBody, fontSize = 12.sp, color = PbColors.HealthTextSecondary)
    val today = TextStyle(fontFamily = HealthBody, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PbColors.TextPrimary)
    val n = model.bars.size.coerceAtLeast(1)
    val dataMax = model.bars.filter { it.present }.maxOfOrNull { it.value } ?: 0L
    val axisMax = maxOf(dataMax, model.goal ?: 0L, 1L).toFloat()
    // Hauteur de chaque barre en part de la zone (0 = absente), calculée comme avant : jours oui/non = zone entière, sinon valeur/axe avec la pilule minimale.
    val density = LocalDensity.current
    val minFraction = with(density) { MiniDims.MinBar.toPx() / MiniDims.Plot.toPx() }
    val targets = model.bars.map { b ->
        when {
            !b.present -> 0f
            model.binary -> 1f
            b.value <= 0L -> 0f
            else -> maxOf(b.value / axisMax, minFraction)
        }
    }
    val rises = targets.mapIndexed { i, target ->
        rememberGauge(memoryKey?.let { "$it/bar:$i" }, target, 0f, reveal.at(BarStagger.delay(i, n)).p(PbMotion.BarRise, PbMotion.Decelerate), PbMotion.BarRise).fraction
    }
    val seals = model.bars.mapIndexed { i, b ->
        rememberSeal(memoryKey?.let { "$it/bar:$i:seal" }, b.present && b.reached && (model.binary || b.value > 0L), reveal.at(BarStagger.delay(i, n)), afterMs = PbMotion.BarRise)
    }
    Canvas(modifier.size(MiniDims.Width, MiniDims.Height)) {
        val slot = MiniDims.Slot.toPx(); val barW = MiniDims.Bar.toPx(); val plot = MiniDims.Plot.toPx(); val base = MiniDims.Base.toPx()
        // Ligne d'objectif derrière les barres : ton clair à 70 %, 1 dp, sur toute la zone.
        if (!model.binary && model.goal != null && model.bars.any { it.present }) {
            val y = base - (model.goal / axisMax).coerceIn(0f, 1f) * plot
            drawLine(colors.light.copy(alpha = 0.7f), Offset(0f, y), Offset(slot * n, y), MiniDims.GoalLine.toPx())
        }
        model.bars.forEachIndexed { i, b ->
            if (targets[i] <= 0f) return@forEachIndexed
            val h = if (model.binary) plot * rises[i] else maxOf(rises[i] * plot, 0f)
            if (h <= 0.01f) return@forEachIndexed
            val x = i * slot + (slot - barW) / 2f
            val r = minOf(barW, h) / 2f
            val c = if (model.binary) (if (b.reached) colors.light else colors.track) else if (b.reached) colors.dark else colors.light
            drawRoundRect(c, Offset(x, base - h), Size(barW, h), CornerRadius(r, r))
            val s = seals[i]
            if (b.reached && s > 0f) {
                if (model.binary) {
                    val center = Offset(x + barW / 2f, base - h / 2f)
                    scaled(s, center) { drawDayCheck(center, barW, colors.onSeal) }
                } else {
                    val d = barW - 2 * MiniDims.SealInset.toPx()
                    val topLeft = Offset(x + MiniDims.SealInset.toPx(), base - h + MiniDims.SealTop.toPx())
                    scaled(s, Offset(topLeft.x + d / 2f, topLeft.y + d / 2f)) { drawSealBadge(topLeft, d, colors.seal, colors.onSeal) }
                }
            }
        }
        // Lettres des jours, disque gris sur le dernier (aujourd'hui).
        val last = model.xLabels.lastIndex
        model.xLabels.forEachIndexed { i, l ->
            val isToday = i == last
            val cx = (l.index + 0.5f) * slot
            if (isToday) drawCircle(Color(0xFF333537), MiniDims.DiscDiameter.toPx() / 2f, Offset(cx, MiniDims.DiscCenter.toPx()))
            val layout = measurer.measure(l.text, if (isToday) today else letter)
            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, MiniDims.LetterBase.toPx() - layout.firstBaseline))
        }
    }
}

/** Dessine [block] mis à l'échelle [s] autour de [pivot] (le `Pop` d'un sceau) ; à 1 : dessin direct, identique au pixel. */
internal fun DrawScope.scaled(s: Float, pivot: Offset, block: DrawScope.() -> Unit) {
    if (s == 1f) block() else withTransform({ scale(s, s, pivot) }) { block() }
}
