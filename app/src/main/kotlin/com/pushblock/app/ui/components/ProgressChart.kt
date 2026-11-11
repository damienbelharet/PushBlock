package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import com.pushblock.app.mouvement.BarStagger
import com.pushblock.app.ui.theme.PbMotion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.progress.DetailModel
import com.pushblock.app.progress.Span
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.PbColors

/**
 * Les deux tons d'une métrique (ceux de sa tuile de l'Accueil) : [light] = objectif non atteint, [dark] = atteint (avec sceau).
 * [seal] = fond du sceau, [onSeal] = coche. Équivalents des teals de Health (#43DCD0 / #00867D / sceau #5EF2E2).
 */
data class MetricColors(val light: Color, val dark: Color, val seal: Color, val onSeal: Color, val track: Color) {
    /**
     * Palettes « graphique » : indépendantes des tuiles de l'Accueil (Health n'utilise pas non plus le fond de tuile dans ses graphiques).
     * Pompes = teals exacts de Health ; les autres gardent la teinte de la tuile, avec les luminances de Health (clair 0,569, foncé 0,185,
     * sceau 0,714, piste 0,028, coche 0,029) : contrastes clair/foncé 2,63, foncé/fond 4,16, clair/fond 10,95.
     */
    companion object {
        fun of(p: com.pushblock.app.progress.MetricPalette) = when (p) {
            com.pushblock.app.progress.MetricPalette.SCREEN -> Screen
            com.pushblock.app.progress.MetricPalette.APP -> App
            com.pushblock.app.progress.MetricPalette.PUSHUPS -> PushUps
            com.pushblock.app.progress.MetricPalette.STREAK -> Streak
        }
        val Screen = MetricColors(Color(0xFFD6BBFA), Color(0xFF9749FF), Color(0xFFE6D5FD), Color(0xFF3E038C), Color(0xFF37284A))
        val App = MetricColors(Color(0xFF7ED9A4), Color(0xFF188947), Color(0xFFAAEAC5), Color(0xFF0A381D), Color(0xFF1F3327))
        val PushUps = MetricColors(Color(0xFF43DCD0), Color(0xFF00867D), Color(0xFF5EF2E2), Color(0xFF02363A), Color(0xFF1B3332))
        val Streak = MetricColors(Color(0xFFFFAD5C), Color(0xFFBE5B00), Color(0xFFFFC993), Color(0xFF4D2602), Color(0xFF3A2C1F))
    }
}

/** Dimensions du graphique, en dp : mesurées sur docs/ref/progress/health_energy_* (3 px = 1 dp, voir docs/PLAN_progress.md §3). */
object ChartDims {
    /** Retrait gauche de la zone des barres (et du texte) : 72 px. */
    val Left = 24.dp
    /** Marge droite jusqu'au bord de la colonne d'axe : 16 dp. */
    val Right = 16.6.dp
    /** Espace entre la zone des barres et la colonne d'axe : 35 px. */
    val AxisGap = 11.7.dp
    /** Hauteur de la zone des barres (valeur maximale → zéro) : 497 px. */
    val PlotHeight = 165.7.dp
    /** Marge au-dessus du haut de la zone : la 1re graduation est centrée sur la ligne du haut. */
    val TopPad = 9.dp
    /** Ligne de base → haut du trait de graduation X (16 px), longueur du trait (12 px), largeur (7 px). */
    val TickTop = 5.3.dp
    val TickLen = 4.dp
    val TickWidth = 2.dp
    /** Ligne de base des barres → ligne de base des libellés X : 75 px. */
    val LabelBaseline = 25.dp
    /** Hauteur sous la ligne de base (libellés X compris, jambages). */
    val BelowBase = 29.dp
    val GoalLine = 2.dp
    /** Les barres de ≥ 20 dp reçoivent le sceau (7 jours, 12 mois, 13 semaines), pas celles de 24 ou 30 jours. */
    val SealMinBar = 20.dp
    /** Jours oui/non : pas de sceau, une simple coche sombre sur la barre claire (à partir de 12 dp de large). */
    val DayCheckMinBar = 12.dp
    /** Diamètre du sceau = largeur de barre − 6 dp ; retrait du haut de la barre : 3 dp. */
    val SealInset = 2.8.dp
    val MinBar = 8.dp
    /** Vue J : plus petite barre visible de health_energy_j = 59 px (19,7 dp, 1,7 fois la largeur de barre) : minimum d une valeur > 0. */
    val MinBarDay = 19.7.dp
    val TotalHeight = TopPad + PlotHeight + BelowBase
}

/** Hauteurs (part de la zone, 0..1) et échelles de sceau réellement dessinées par un [ProgressChart] à cet instant : propriétés de sémantique propres (jamais annoncées), pour les tests. */
val ChartShown = SemanticsPropertyKey<List<Float>>("ChartShown")
val ChartSeals = SemanticsPropertyKey<List<Float>>("ChartSeals")
private var SemanticsPropertyReceiver.chartShown by ChartShown
private var SemanticsPropertyReceiver.chartSeals by ChartSeals

/** Écart entre deux barres : 7,7 dp pour 7 barres (23 px), 3,8 dp pour 12, 13, 24 ou 30 (11,5 px) : mesuré sur energy_s / _j / _m / _a. */
internal fun barGapDp(count: Int) = if (count <= 7) 7.7f else 3.8f

/**
 * Graphique à barres de l'écran détail (clone d'Energy Burned) : barres en pilule, ligne d'objectif, sceau sur les barres atteintes,
 * colonne d'axe Y à droite (valeur de l'objectif colorée) et graduations X. Tout est dans [model] ; seul le dessin est ici.
 */
@Composable
fun ProgressChart(model: DetailModel, colors: MetricColors, modifier: Modifier = Modifier, reveal: Reveal = Reveal.Settled) {
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontFamily = HealthBody, fontSize = 11.sp, color = PbColors.HealthTextSecondary)
    val xStyle = TextStyle(fontFamily = HealthBody, fontSize = 12.sp, color = PbColors.HealthTextSecondary)
    // Mouvement (docs/PLAN_mouvement.md §24) : à chaque départ de [reveal] (ouverture, changement de période : un nouvel exemplaire), les barres montent de 0, une après
    // l'autre ([BarStagger] : le retard total ne dépasse jamais le plafond), puis chaque sceau se pose en `Pop` à la fin de la montée de sa barre. Ligne d'objectif, axe Y
    // et libellés X sont posés dès t = 0. Une barre dont la valeur change écran visible glisse de l'ancienne à la nouvelle hauteur (jamais de rejeu depuis 0).
    val density = LocalDensity.current
    val plotPx = with(density) { ChartDims.PlotHeight.toPx() }
    val minBarPx = with(density) { (if (model.span == Span.DAY) ChartDims.MinBarDay else ChartDims.MinBar).toPx() }
    val count = model.bars.size
    // Hauteur de chaque barre en part de la zone (0 = absente) : valeur / axe avec la pastille minimale ; jours oui/non : zone entière.
    val targets = model.bars.map { b ->
        when {
            !b.present -> 0f
            model.binary -> 1f
            b.value <= 0L -> 0f
            else -> maxOf(b.value.toFloat() / model.axisMax, minBarPx / plotPx).coerceAtMost(1f)
        }
    }
    val rises = targets.mapIndexed { i, target ->
        rememberGauge(null, target, 0f, reveal.at(BarStagger.delay(i, count)).p(PbMotion.BarRise, PbMotion.Decelerate), PbMotion.BarRise).fraction
    }
    val seals = model.bars.mapIndexed { i, b ->
        rememberSeal(null, b.present && b.reached && (model.binary || b.value > 0L), reveal.at(BarStagger.delay(i, count)), afterMs = PbMotion.BarRise)
    }
    Canvas(modifier.fillMaxWidth().height(ChartDims.TotalHeight).semantics { chartShown = rises; chartSeals = seals }) {
        val w = size.width
        val left = ChartDims.Left.toPx()
        val plotH = ChartDims.PlotHeight.toPx()
        val base = ChartDims.TopPad.toPx() + plotH
        val top = ChartDims.TopPad.toPx()

        // Colonne d'axe : largeur = la plus large des graduations, alignée à gauche, bord droit à 16 dp.
        val axis = model.axisLabels.map { it to measurer.measure(it.text, if (it.goal) axisStyle.copy(color = colors.light) else axisStyle) }
        val colW = axis.maxOfOrNull { it.second.size.width } ?: 0
        val colLeft = w - ChartDims.Right.toPx() - colW
        val right = colLeft - ChartDims.AxisGap.toPx()
        axis.forEach { (a, layout) ->
            val cy = base - a.fraction * plotH
            drawText(layout, topLeft = Offset(colLeft, cy - layout.size.height / 2f))
        }

        val n = model.bars.size.coerceAtLeast(1)
        val slot = (right - left) / n
        val barW = slot - barGapDp(n).dp.toPx()

        // Ligne d'objectif : derrière les barres, ton clair à 70 % (#35A098 sur le fond Health), 2 dp.
        val goalFrac = model.goal?.let { (it.toFloat() / model.axisMax).coerceIn(0f, 1f) }
        if (goalFrac != null && model.bars.isNotEmpty()) {
            val y = base - goalFrac * plotH
            drawLine(colors.light.copy(alpha = 0.7f), Offset(left, y), Offset(right, y), ChartDims.GoalLine.toPx())
        }

        // Barres (pilules) à leur hauteur courante (part de la zone × [plotH] : la pastille minimale est déjà dans la cible).
        fun heightOf(i: Int) = rises[i] * plotH
        model.bars.forEachIndexed { i, b ->
            if (targets[i] <= 0f) return@forEachIndexed
            val h = heightOf(i)
            if (h <= 0.01f) return@forEachIndexed
            val x = left + i * slot + (slot - barW) / 2f
            val r = minOf(barW, h) / 2f
            drawRoundRect(if (model.binary) (if (b.reached) colors.light else colors.track) else if (b.reached) colors.dark else colors.light, Offset(x, base - h), Size(barW, h), CornerRadius(r, r))
        }
        // Sceaux (ou coches des jours oui/non) : `Pop` à la fin de la montée de leur barre ; à 1, dessin direct (identique au pixel à l'état posé).
        if (model.binary && barW >= ChartDims.DayCheckMinBar.toPx()) {
            model.bars.forEachIndexed { i, b ->
                if (!b.present || !b.reached || seals[i] <= 0f) return@forEachIndexed
                val x = left + i * slot + (slot - barW) / 2f
                val center = Offset(x + barW / 2f, base - heightOf(i) / 2f)
                scaled(seals[i], center) { drawDayCheck(center, barW, colors.onSeal) }
            }
        } else if (!model.binary && barW >= ChartDims.SealMinBar.toPx()) {
            model.bars.forEachIndexed { i, b ->
                if (!b.present || !b.reached || targets[i] <= 0f || seals[i] <= 0f) return@forEachIndexed
                val x = left + i * slot + (slot - barW) / 2f
                val d = barW - 2 * ChartDims.SealInset.toPx()
                val topLeft = Offset(x + ChartDims.SealInset.toPx(), base - heightOf(i) + ChartDims.SealInset.toPx())
                scaled(seals[i], Offset(topLeft.x + d / 2f, topLeft.y + d / 2f)) { drawSealBadge(topLeft, d, colors.seal, colors.onSeal) }
            }
        }

        // Graduations et libellés X.
        val tickAll = model.span == Span.QUARTER
        if (tickAll) for (i in model.bars.indices) drawTick(left + (i + 0.5f) * slot, base)
        model.xLabels.forEach { l ->
            val cx = left + (l.index + 0.5f) * slot
            if (l.tick && !tickAll) drawTick(cx, base)
            val layout = measurer.measure(l.text, xStyle)
            val x = (cx - layout.size.width / 2f).coerceIn(8.dp.toPx(), w - 8.dp.toPx() - layout.size.width)
            drawText(layout, topLeft = Offset(x, base + ChartDims.LabelBaseline.toPx() - layout.firstBaseline))
        }
    }
}

private fun DrawScope.drawTick(cx: Float, base: Float) {
    drawRect(
        PbColors.HealthTextSecondary, Offset(cx - ChartDims.TickWidth.toPx() / 2f, base + ChartDims.TickTop.toPx()),
        Size(ChartDims.TickWidth.toPx(), ChartDims.TickLen.toPx()),
    )
}
