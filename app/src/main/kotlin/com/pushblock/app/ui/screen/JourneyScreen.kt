package com.pushblock.app.ui.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.home.JourneyLevels
import com.pushblock.app.home.LevelProgress
import com.pushblock.app.home.WeeklyGoals
import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.JourneyPath
import com.pushblock.app.journey.JourneyRepository
import com.pushblock.app.journey.JourneyState
import com.pushblock.app.journey.LevelStatus
import com.pushblock.app.journey.PathItem
import com.pushblock.app.stats.StatsRepository
import com.pushblock.app.ui.components.BadgeNode
import com.pushblock.app.ui.components.CurrentLevelNode
import com.pushblock.app.ui.components.DoneLevelNode
import com.pushblock.app.ui.components.FutureLevelNode
import com.pushblock.app.ui.components.JourneyCookie
import com.pushblock.app.ui.components.JourneyCurrentEdge
import com.pushblock.app.ui.components.ReliefNode
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.ui.theme.PbDims
import com.pushblock.app.ui.theme.PbText
import com.pushblock.app.usage.UsageTracker
import kotlin.math.roundToInt

private val TOP_PAD = 24.dp
private val BOTTOM_PAD = 48.dp
private val NODE_TEXT_WIDTH = 150.dp

/** Onglet Parcours : phrase-résumé puis chemin en S qui monte (défilable), positionné sur le niveau en cours à l'ouverture. */
@Composable
fun JourneyScreen() {
    val journey by JourneyRepository.state.collectAsStateWithLifecycle()
    val stats by StatsRepository.data.collectAsStateWithLifecycle()
    val usage by UsageTracker.state.collectAsStateWithLifecycle()
    val today = StatsRepository.todayEpoch()
    val weekStart = if (usage.weekStart == Long.MIN_VALUE) WeeklyGoals.mondayOf(today) else usage.weekStart
    // Tant que le Parcours n'est pas chargé : total des statistiques (comme avant).
    val total = if (journey.ready) journey.pushUps else stats.days.values.sumOf { it.pushUps }
    val progress = JourneyLevels.progress(total)
    val items = remember(progress.level) { JourneyPath.items(progress.level) }
    var selected by remember { mutableStateOf<PathItem?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Parcours", style = MaterialTheme.typography.titleLarge, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, start = PbDims.ScreenMargin, end = PbDims.ScreenMargin),
        )
        Column(Modifier.padding(horizontal = PbDims.ScreenMargin).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(JourneyPath.summary(progress.remaining, progress.level), style = MaterialTheme.typography.headlineMedium, color = PbColors.TextPrimary)
            Text(JourneyPath.subtitle(WeeklyGoals.weekTotals(stats, weekStart, today).pushUps), style = PbText.Subtitle, color = PbColors.TextSecondary)
        }
        JourneyPathView(items, progress, journey, Modifier.weight(1f).fillMaxWidth()) { selected = it }
    }
    selected?.let { JourneyDetailSheet(it, progress, journey, onDismiss = { selected = null }) }
}

/** Le chemin : tracé courbe (plein jusqu'au niveau en cours, pointillé ensuite) et balises, dans une colonne défilante. */
@Composable
private fun JourneyPathView(items: List<PathItem>, progress: LevelProgress, journey: JourneyState, modifier: Modifier, onSelect: (PathItem) -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val viewportPx = with(density) { maxHeight.toPx() }
        val topPx = with(density) { TOP_PAD.toPx() }
        // Du haut vers le bas : le dernier élément (le plus haut) est en premier ; le centre de l'élément i (du bas) est :
        val rowPx = items.map { with(density) { JourneyPath.rowHeightDp(it).dp.toPx() } }
        val contentPx = topPx + rowPx.sum() + with(density) { BOTTOM_PAD.toPx() }
        val centers = items.indices.map { i ->
            val above = (i + 1 until items.size).sumOf { rowPx[it].toDouble() }.toFloat()
            Offset(JourneyPath.centerX(i) * widthPx, topPx + above + rowPx[i] / 2f)
        }
        val current = JourneyPath.currentIndex(items)
        // Ouverture : le niveau en cours à ~60 % de la hauteur visible.
        val initial = (centers[current].y - viewportPx * 0.6f).coerceIn(0f, (contentPx - viewportPx).coerceAtLeast(0f)).roundToInt()
        val scroll = rememberScrollState(initial)

        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(with(density) { contentPx.toDp() })) {
                PathCanvas(centers, current)
                items.forEachIndexed { i, item ->
                    val c = centers[i]
                    val alpha = (item as? PathItem.LevelNode)?.takeIf { it.status == LevelStatus.FUTURE }?.let { JourneyPath.futureAlpha(it.ahead) } ?: 1f
                    val open = { haptic.performHapticFeedback(HapticFeedbackType.ContextClick); onSelect(item) }
                    val half = with(density) { nodeBox(item).toPx() } / 2f
                    Box(
                        Modifier.offset { IntOffset((c.x - half).roundToInt(), (c.y - half).roundToInt()) }
                            .size(nodeBox(item))
                            .alpha(alpha)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = open),
                        contentAlignment = Alignment.Center,
                    ) { NodeView(item, progress, journey) }
                    NodeText(item, c, half, widthPx, progress, journey, density)
                }
            }
        }
    }
}

/** Taille (dp) de la boîte d'une balise, pour la centrer sur son point du chemin. */
private fun nodeBox(item: PathItem) = when (item) {
    is PathItem.LevelNode -> if (item.status == LevelStatus.CURRENT) 136.dp else 82.dp
    is PathItem.BadgeNode -> 62.dp
}

@Composable
private fun NodeView(item: PathItem, progress: LevelProgress, journey: JourneyState) {
    when (item) {
        is PathItem.LevelNode -> when (item.status) {
            LevelStatus.DONE -> DoneLevelNode()
            LevelStatus.CURRENT -> CurrentLevelNode(item.level, progress.fraction)
            LevelStatus.FUTURE -> FutureLevelNode(item.level)
        }
        is PathItem.BadgeNode -> BadgeNode(item.badge.kind, journey.isUnlocked(item.badge))
    }
}

/** Texte à côté d'une balise, du côté où il y a de la place : niveau en cours, prochain niveau, et libellé court des badges. */
@Composable
private fun NodeText(item: PathItem, c: Offset, half: Float, widthPx: Float, progress: LevelProgress, journey: JourneyState, density: androidx.compose.ui.unit.Density) {
    val (title, line) = when (item) {
        is PathItem.LevelNode -> when {
            item.status == LevelStatus.CURRENT -> "Niveau ${item.level}" to "${progress.total} / ${progress.to} pompes"
            item.status == LevelStatus.FUTURE && item.ahead == 1 ->
                "Niveau ${item.level}" to (JourneyLevels.unlockLine(item.level) ?: "${thousands(JourneyLevels.threshold(item.level))} pompes")
            else -> return
        }
        is PathItem.BadgeNode -> item.badge.title to null
    }
    val onRight = c.x < widthPx / 2f // balise à gauche : texte à droite
    val gap = with(density) { 14.dp.toPx() }
    val w = with(density) { NODE_TEXT_WIDTH.toPx() }
    val x = if (onRight) c.x + half + gap else c.x - half - gap - w
    val isBadge = item is PathItem.BadgeNode
    val dim = isBadge && !journey.isUnlocked((item as PathItem.BadgeNode).badge)
    Column(
        Modifier.offset { IntOffset(x.roundToInt(), (c.y - with(density) { 22.dp.toPx() }).roundToInt()) }.width(NODE_TEXT_WIDTH),
        horizontalAlignment = if (onRight) Alignment.Start else Alignment.End,
    ) {
        Text(
            title, fontSize = if (isBadge) 13.sp else 16.sp, fontWeight = if (isBadge) FontWeight.Normal else FontWeight.SemiBold,
            color = if (dim) PbColors.OnJourneyLocked else PbColors.TextPrimary, textAlign = if (onRight) TextAlign.Start else TextAlign.End,
        )
        line?.let { Text(it, fontSize = 14.sp, color = PbColors.TextSecondary, textAlign = if (onRight) TextAlign.Start else TextAlign.End) }
    }
}

/** Tracé en S : une courbe de Bézier entre deux balises voisines (tangentes verticales) ; plein jusqu'au niveau en cours, pointillé après. */
@Composable
private fun PathCanvas(centers: List<Offset>, current: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 6.dp.toPx()
        fun segment(a: Offset, b: Offset) = Path().apply {
            val mid = (a.y + b.y) / 2f
            moveTo(a.x, a.y)
            cubicTo(a.x, mid, b.x, mid, b.x, b.y)
        }
        val solid = Path()
        val dotted = Path()
        for (i in 0 until centers.size - 1) {
            (if (i < current) solid else dotted).addPath(segment(centers[i], centers[i + 1]))
        }
        // Le chemin se perd vers le haut : un dernier segment pointillé dépasse la dernière balise.
        centers.lastOrNull()?.let { top ->
            dotted.addPath(Path().apply { moveTo(top.x, top.y); cubicTo(top.x, top.y - 40.dp.toPx(), top.x + (if (top.x < size.width / 2) 40.dp.toPx() else -40.dp.toPx()), top.y - 60.dp.toPx(), top.x, 0f) })
        }
        drawPath(dotted, PbColors.JourneyPath, style = Stroke(stroke * 0.8f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 17.dp.toPx()))))
        drawPath(solid, PbColors.JourneyAccent, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** Feuille de détail d'une balise : seuil, date de réussite ou ce qu'il reste. */
@Composable
private fun JourneyDetailSheet(item: PathItem, progress: LevelProgress, journey: JourneyState, onDismiss: () -> Unit) {
    PbSheet(onDismiss) {
        when (item) {
            is PathItem.LevelNode -> {
                val threshold = JourneyLevels.threshold(item.level)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (item.status) {
                        LevelStatus.DONE -> DoneLevelNode(56.dp)
                        LevelStatus.CURRENT -> ReliefNode(JourneyCookie, 56.dp, PbColors.JourneyAccent, JourneyCurrentEdge) {
                            Text("${item.level}", fontSize = 24.sp, fontWeight = FontWeight.Medium, color = PbColors.OnJourneyCurrent)
                        }
                        LevelStatus.FUTURE -> FutureLevelNode(item.level, 56.dp)
                    }
                    Column {
                        Text("Niveau ${item.level}", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
                        Text("Seuil : ${thousands(threshold)} pompes", style = PbText.Subtitle, color = PbColors.TextSecondary)
                    }
                }
                Text(
                    when (item.status) {
                        LevelStatus.DONE -> JourneyDates.sentence("Réussi", journey.levelDates[item.level] ?: com.pushblock.app.journey.Journey.UNKNOWN_DAY) + "."
                        else -> "Il te reste ${thousands((threshold - progress.total).coerceAtLeast(0))} pompes (${thousands(progress.total)} / ${thousands(threshold)})."
                    },
                    style = PbText.Subtitle, color = PbColors.TextPrimary,
                )
                JourneyLevels.unlockLine(item.level)?.let { Text(it, style = PbText.Subtitle, color = PbColors.JourneyAccent) }
            }
            is PathItem.BadgeNode -> {
                val unlocked = journey.isUnlocked(item.badge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BadgeNode(item.badge.kind, unlocked, 64.dp)
                    Column {
                        Text(item.badge.title, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = PbColors.TextPrimary)
                        Text(item.badge.description, style = PbText.Subtitle, color = PbColors.TextSecondary)
                    }
                }
                Text(
                    if (unlocked) JourneyDates.sentence("Débloqué", journey.badgeDates.getValue(item.badge)) + "." else "Pas encore débloqué.",
                    style = PbText.Subtitle, color = PbColors.TextPrimary,
                )
            }
        }
        PbPillButton("Fermer", onClick = onDismiss, filled = false, modifier = Modifier.fillMaxWidth())
    }
}

/** 1 000 -> « 1 000 » (espace insécable fine, comme les libellés du reste de l'appli). */
private fun thousands(n: Int): String = if (n < 1_000) "$n" else "${n / 1_000} ${"%03d".format(n % 1_000)}"
