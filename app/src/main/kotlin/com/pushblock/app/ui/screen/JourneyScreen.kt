package com.pushblock.app.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.journey.NodeState
import com.pushblock.app.journey.ParcoursItem
import com.pushblock.app.journey.ParcoursItems
import com.pushblock.app.journey.ParcoursPath
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.ui.components.ParcoursCookie
import com.pushblock.app.ui.components.ParcoursNodeView
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.PbProgressBar
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.components.ReliefNode
import com.pushblock.app.ui.components.levelColors
import com.pushblock.app.ui.components.nodeBoxWidth
import com.pushblock.app.ui.components.nodeScale
import com.pushblock.app.ui.components.rememberShownFraction
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpState

/** Onglet Parcours : en-tête d'XP fixe, puis le chemin en S (LazyColumn inversée : niveau 1 en bas), ouvert sur le niveau courant. */
@Composable
fun JourneyScreen() {
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<ParcoursItem?>(null) }
    ParcoursScreenContent(xp, onSelect = { selected = it }, Modifier.statusBarsPadding())
    selected?.let { ParcoursDetailSheet(it, xp, onDismiss = { selected = null }) }
}

/** Contenu de l'onglet, sans singleton : testable en JVM (captures, sémantique) avec un [XpState] fabriqué. */
@Composable
fun ParcoursScreenContent(xp: XpState, onSelect: (ParcoursItem) -> Unit, modifier: Modifier = Modifier) {
    val shown = rememberShownFraction(xp.progress.fraction, xp.level)
    Column(modifier) {
        ParcoursHeader(xp, shown)
        ParcoursList(xp, shown, onSelect, Modifier.weight(1f).fillMaxWidth())
    }
}

/** En-tête fixe (inspiré de docs/ref/liftoff/02) : forme de niveau, « X / Y XP », niveau suivant, barre d'XP, prochaine récompense. */
@Composable
fun ParcoursHeader(xp: XpState, shown: Float, modifier: Modifier = Modifier) {
    val p = xp.progress
    val scale = nodeScale(LocalDensity.current.fontScale)
    val colors = levelColors(NodeState.OBTAINED)
    val description = ParcoursText.headerSentence(xp)
    Column(
        modifier.fillMaxWidth().padding(horizontal = ParcoursDims.HeaderPadding, vertical = 12.dp).testTag("parcours_header")
            .clearAndSetSemantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(p.xpInto.toFloat(), 0f..p.xpSpan.toFloat())
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ReliefNode(ParcoursCookie, ParcoursDims.HeaderShape * scale, colors.face, colors.edge) {
                Text("${p.level}", fontFamily = HealthDigit, fontSize = 26.sp, color = colors.content, modifier = Modifier.testTag("parcours_header_level"))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${ParcoursText.xp(p.xpInto)} / ${ParcoursText.xp(p.xpSpan)} XP", Modifier.weight(1f).testTag("parcours_header_xp"),
                        fontFamily = HealthListValue, fontSize = 16.sp, color = PbColors.TextPrimary, maxLines = 2,
                    )
                    Text("Niveau ${p.level + 1}", fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.TextSecondary, maxLines = 1)
                }
                PbProgressBar(shown, PbColors.ParcoursTeal)
            }
        }
        ParcoursText.nextReward(xp)?.let {
            Text(it, Modifier.testTag("parcours_header_reward"), fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.TextSecondary, maxLines = 2)
        }
    }
}

@Composable
private fun ParcoursList(xp: XpState, shown: Float, onSelect: (ParcoursItem) -> Unit, modifier: Modifier) {
    val items = ParcoursItems.all
    val pathIndex = ParcoursItems.pathIndex(items, xp)
    val fontScale = LocalDensity.current.fontScale
    val scale = nodeScale(fontScale)
    val state = rememberLazyListState()
    CenterOnCurrent(state, pathIndex, fontScale)
    LazyColumn(
        modifier.fadingTop(ParcoursDims.TopFade).testTag("parcours_list"), state, reverseLayout = true,
        contentPadding = PaddingValues(top = ParcoursDims.TopFade + 8.dp, bottom = 24.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            ParcoursRow(item, index, items.size, ParcoursItems.state(item, xp), pathIndex, xp, shown, scale, onSelect)
        }
    }
}

/**
 * Ouvre la liste sur le niveau courant (centré), puis le recentre quand la hauteur visible, l'échelle de police ou le niveau change, tant que
 * l'utilisateur n'a pas fait défiler lui-même. Les positions viennent des mesures réelles de la liste, pas d'un calcul à priori.
 */
@Composable
private fun CenterOnCurrent(state: LazyListState, target: Int, fontScale: Float) {
    var userScrolled by remember { mutableStateOf(false) }
    var programmatic by remember { mutableStateOf(false) }
    LaunchedEffect(state) { snapshotFlow { state.isScrollInProgress }.collect { if (it && !programmatic) userScrolled = true } }
    val viewport = state.layoutInfo.viewportSize.height
    LaunchedEffect(target, fontScale, viewport) {
        if (userScrolled || viewport == 0) return@LaunchedEffect
        programmatic = true
        try {
            state.scrollToItem(target)
            val info = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
            if (info != null) {
                // Distance du centre du nœud au bord de départ (le bas : la liste est inversée) moins la moitié de la hauteur visible.
                state.scrollBy(info.offset + info.size / 2f - state.layoutInfo.viewportSize.height / 2f)
            }
        } finally {
            withFrameNanos { }
            withFrameNanos { }
            programmatic = false
        }
    }
}

/** Fondu du haut de la liste : le chemin disparaît progressivement sous l'en-tête au lieu d'être coupé net. */
private fun Modifier.fadingTop(height: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = height.toPx()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = h),
            size = Size(size.width, h), blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun ParcoursRow(
    item: ParcoursItem, index: Int, count: Int, state: NodeState, pathIndex: Int, xp: XpState, shown: Float, scale: Float,
    onSelect: (ParcoursItem) -> Unit,
) {
    val left = ParcoursPath.isLeft(index)
    val boxWidth = nodeBoxWidth(item, state, scale)
    val minHeight = when {
        item is ParcoursItem.Level && state == NodeState.CURRENT -> ParcoursDims.RowCurrent
        item is ParcoursItem.Level -> ParcoursDims.RowLevel
        else -> ParcoursDims.RowReward
    } * scale
    val name = ParcoursText.name(item)
    val stateText = ParcoursText.stateText(item, state, xp)
    val rise = ParcoursDims.JunctionRise
    // Marge verticale de la ligne : elle grandit avec la police, pour que le tracé ait la place de contourner un libellé plus haut.
    val rowPadding = ParcoursDims.RowPadding * LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val progress = xp.progress
    // Anneau d'XP du niveau courant : le tracé est découpé dans son disque (rien entre le cookie et l'anneau). Largeur de l'anneau, relief.
    val ring = if (item is ParcoursItem.Level && state == NodeState.CURRENT) boxWidth to ParcoursDims.Relief * scale else null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val centerX = maxWidth * ParcoursPath.centerFraction(index)
        val before = centerX - boxWidth / 2
        val after = maxWidth - centerX - boxWidth / 2
        Row(
            Modifier.fillMaxWidth().heightIn(min = minHeight)
                .drawBehind { drawParcoursPath(index, count, pathIndex, rise.toPx(), ring?.let { Ring(Offset(ParcoursPath.centerFraction(index) * size.width, size.height / 2f - it.second.toPx() / 2f), it.first.toPx() / 2f) }) }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(item) }
                .testTag("parcours_row:${item.key}")
                .clearAndSetSemantics {
                    contentDescription = name
                    stateDescription = stateText
                    role = Role.Button
                    onClick(label = null) { onSelect(item); true }
                    if (state == NodeState.CURRENT) progressBarRangeInfo = ProgressBarRangeInfo(progress.xpInto.toFloat(), 0f..progress.xpSpan.toFloat())
                }
                .padding(vertical = rowPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (left) {
                Spacer(Modifier.width(before))
                ParcoursNodeView(item, state, shown, scale)
                Spacer(Modifier.width(ParcoursDims.LabelGap))
                ParcoursLabel(item, state, xp, left = true, Modifier.weight(1f))
                Spacer(Modifier.width(ParcoursDims.SideMargin))
            } else {
                Spacer(Modifier.width(ParcoursDims.SideMargin))
                ParcoursLabel(item, state, xp, left = false, Modifier.weight(1f))
                Spacer(Modifier.width(ParcoursDims.LabelGap))
                ParcoursNodeView(item, state, shown, scale)
                Spacer(Modifier.width(after))
            }
        }
    }
}

/** Libellé d'un nœud (tous les nœuds en ont un) : sur l'espace réellement disponible à côté du nœud, 2 lignes au plus par texte. */
@Composable
private fun ParcoursLabel(item: ParcoursItem, state: NodeState, xp: XpState, left: Boolean, modifier: Modifier) {
    val locked = state == NodeState.LOCKED
    val align = if (left) TextAlign.Start else TextAlign.End
    Column(modifier.testTag("parcours_label:${item.key}"), horizontalAlignment = if (left) Alignment.Start else Alignment.End) {
        Text(
            ParcoursText.title(item), Modifier.testTag("parcours_title:${item.key}"), fontFamily = HealthListValue, fontSize = 16.sp,
            color = if (locked) PbColors.OnParcoursLocked else PbColors.TextPrimary, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(
            ParcoursText.line(item, state, xp), Modifier.testTag("parcours_line:${item.key}"), fontFamily = HealthBody, fontSize = 14.sp,
            color = PbColors.TextSecondary, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Le morceau de tracé de la ligne : moitié basse puis moitié haute, plein (teal) jusqu'au niveau courant, pointillé au-delà. Voir [ParcoursPath]
 * pour la continuité entre lignes.
 */
/** Disque de l'anneau d'XP (centre, rayon, en px) : le tracé n'y est pas dessiné. */
private class Ring(val center: Offset, val radius: Float)

private fun DrawScope.drawParcoursPath(index: Int, count: Int, pathIndex: Int, rise: Float, ring: Ring?) {
    val stroke = ParcoursDims.PathStroke.toPx()
    val solid = Stroke(stroke, cap = StrokeCap.Round)
    val dotted = Stroke(
        stroke * ParcoursDims.DottedStrokeShare, cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, ParcoursDims.DotSpacing.toPx())),
    )
    fun draw(c: ParcoursPath.Curve, isSolid: Boolean) {
        val path = Path().apply {
            moveTo(c.p0.x, c.p0.y)
            cubicTo(c.c1.x, c.c1.y, c.c2.x, c.c2.y, c.p3.x, c.p3.y)
        }
        drawPath(path, if (isSolid) PbColors.ParcoursTeal else PbColors.ParcoursPathDashed, style = if (isSolid) solid else dotted)
    }
    val cy = size.height / 2f
    val paintPath = {
        ParcoursPath.lowerHalf(index, size.width, size.height, cy, rise)?.let { draw(it, ParcoursPath.lowerSolid(index, pathIndex)) }
        ParcoursPath.upperHalf(index, count, size.width, cy, rise)?.let { draw(it, ParcoursPath.upperSolid(index, pathIndex)) }
    }
    if (ring == null) paintPath()
    else clipPath(Path().apply { addOval(Rect(ring.center, ring.radius)) }, ClipOp.Difference) { paintPath() }
}

/** Feuille de détail d'un nœud (version simple de la phase 2a ; condition, progression et XP rapportée viennent en 2b). */
@Composable
private fun ParcoursDetailSheet(item: ParcoursItem, xp: XpState, onDismiss: () -> Unit) {
    val state = ParcoursItems.state(item, xp)
    PbSheet(onDismiss) {
        Text(ParcoursText.title(item), fontFamily = HealthListValue, fontSize = 22.sp, color = PbColors.TextPrimary)
        Text(ParcoursText.sentence(item, state, xp), fontFamily = HealthBody, fontSize = 16.sp, color = PbColors.TextSecondary)
        PbPillButton("Fermer", onClick = onDismiss, filled = false, modifier = Modifier.fillMaxWidth())
    }
}
