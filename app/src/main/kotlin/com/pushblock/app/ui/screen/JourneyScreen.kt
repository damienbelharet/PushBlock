package com.pushblock.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.pushblock.app.journey.BadgeText
import com.pushblock.app.journey.ParcoursDetail
import com.pushblock.app.journey.ParcoursDetails
import com.pushblock.app.time.ClockState
import com.pushblock.app.ui.components.LocalMotionEnabled
import com.pushblock.app.ui.components.ShakeMotion
import com.pushblock.app.ui.components.shake
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pushblock.app.journey.JourneyDates
import com.pushblock.app.journey.ParcoursRow
import com.pushblock.app.journey.ParcoursRows
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.journey.RowState
import com.pushblock.app.ui.components.ArenaContent
import com.pushblock.app.ui.components.ArenaAnim
import com.pushblock.app.ui.components.ArenaShape
import com.pushblock.app.ui.components.BalancedLines
import com.pushblock.app.ui.components.PbPillButton
import com.pushblock.app.ui.components.RankShapes
import com.pushblock.app.ui.components.RarityPill
import com.pushblock.app.ui.components.rememberArenaReveal
import com.pushblock.app.ui.components.PbSheet
import com.pushblock.app.ui.components.SheetBody
import androidx.compose.ui.semantics.semantics
import com.pushblock.app.mouvement.Count
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.ui.components.rememberTimedProgress
import com.pushblock.app.ui.components.rememberXpFillAt
import com.pushblock.app.ui.theme.PbMotion
import com.pushblock.app.ui.components.RankBadge
import com.pushblock.app.ui.components.RankBarStyle
import com.pushblock.app.ui.components.RankCardStyle
import com.pushblock.app.ui.components.RankXpBar
import com.pushblock.app.ui.components.XpBar
import com.pushblock.app.ui.components.rememberXpFill
import com.pushblock.app.xp.XpSurface
import com.pushblock.app.ui.components.RewardIcon
import com.pushblock.app.ui.components.rememberMarkerScale
import com.pushblock.app.ui.components.rankBrush
import com.pushblock.app.ui.components.rankColor
import com.pushblock.app.ui.components.rankOnColor
import com.pushblock.app.ui.components.rankPhraseColor
import com.pushblock.app.ui.components.shapeScale
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.tnumStyle
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.HealthPeriod
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.ArenaSeen
import com.pushblock.app.xp.ArenaSeenRepository
import com.pushblock.app.xp.LevelRewards
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpRepository
import com.pushblock.app.xp.XpRules
import com.pushblock.app.xp.XpState
import kotlinx.coroutines.launch

/** Onglet Parcours « voie à rail » (docs/PLAN_parcours.md §3quater) : en-tête fixe, puis la liste (niveau 1 en bas) ouverte sur la position du joueur. */
@Composable
fun JourneyScreen(onOpenBadges: () -> Unit = {}) {
    val xp by XpRepository.state.collectAsStateWithLifecycle()
    val arenaSeen by ArenaSeenRepository.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selected by remember { mutableStateOf<ParcoursRow?>(null) }
    val today by ClockState.today.collectAsStateWithLifecycle() // jour de confiance, en flux
    ParcoursScreenContent(
        xp, onSelect = { selected = it }, Modifier.fillMaxSize().statusBarsPadding(), arenaSeen = arenaSeen ?: ArenaSeen(),
        onArenaRevealed = { ArenaSeenRepository.markSeen(context, it) }, onOpenBadges = onOpenBadges,
    )
    selected?.let { row ->
        val detail = remember(row, xp, today) {
            // Avant le premier avancement de l'horloge : aucune entrée du jour (le jour de confiance n'est pas connu).
            ParcoursDetails.of(row, ParcoursRows.state(row, xp), xp, today?.let { XpRepository.entriesOfDay(it) }.orEmpty())
        }
        ParcoursDetailSheet(detail, onDismiss = { selected = null })
    }
}

/** Contenu de l'onglet, sans singleton : testable en JVM (captures, sémantique) avec un [XpState] fabriqué. */
@Composable
fun ParcoursScreenContent(
    xp: XpState, onSelect: (ParcoursRow) -> Unit, modifier: Modifier = Modifier, arenaSeen: ArenaSeen = ArenaSeen(),
    onArenaRevealed: (Rank) -> Unit = {}, onOpenBadges: () -> Unit = {},
) {
    BoxWithConstraints(modifier.background(PbColors.Background)) {
        val s = maxWidth.value / ParcoursDims.REF_WIDTH
        val rows = remember(xp.level) { ParcoursRows.build(xp) }
        val player = ParcoursRows.playerIndex(rows, xp)
        // Barre, chiffres et rail partent de la dernière valeur vue sur le Parcours (mémoire persistée) et suivent une seule chronologie.
        val fill = rememberXpFill(XpSurface.PARCOURS, xp, railOf = { level -> ParcoursRows.railPositionAt(rows, level) })
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val fontScale = LocalDensity.current.fontScale
        CenterOnPlayer(listState, player, fontScale)
        val rewardIndex = ParcoursRows.nextRewardIndex(rows, xp)
        Column(Modifier.fillMaxSize()) {
            ParcoursHeader(
                xp, s, fill, onGoToReward = rewardIndex?.let { i -> { scope.launch { listState.centerItem(i) } } }, onOpenBadges = onOpenBadges,
            )
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().fadingTop(ParcoursDims.TopFade).testTag("parcours_list"), listState, reverseLayout = true,
                contentPadding = PaddingValues(top = ParcoursDims.TopFade, bottom = 16.dp),
            ) {
                itemsIndexed(rows, key = { _, r -> r.key }) { index, row ->
                    ParcoursRowView(
                        row, index, rows.size, rows.getOrNull(index + 1)?.let(ParcoursRows::rankOf), rows.getOrNull(index - 1)?.let(ParcoursRows::rankOf),
                        xp, s, shapeScale(fontScale), fill, isPlayer = index == player, onSelect, arenaSeen, onArenaRevealed,
                    )
                }
            }
        }
    }
}

// --- En-tête ---

/** En-tête fixe : forme du rang avec le niveau, nom du rang, « Niveau N », barre d'XP, « X / Y XP » et la puce de la prochaine récompense. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ParcoursHeader(xp: XpState, s: Float, fill: XpFillFrame, onGoToReward: (() -> Unit)?, modifier: Modifier = Modifier, onOpenBadges: () -> Unit = {}) {
    val p = xp.progress
    // Forme, nom du rang, niveau, chiffres et couleur de barre décrivent TOUJOURS le même niveau, celui de l'image [fill] ; TalkBack lit l'état final.
    val rank = fill.shownRank
    val scale = shapeScale(LocalDensity.current.fontScale)
    Column(modifier.fillMaxWidth().padding(start = 16.dp * s, end = 16.dp * s, top = 24.dp * s), verticalArrangement = Arrangement.spacedBy(18.dp * s)) {
        Row(
            Modifier.testTag("parcours_header").clearAndSetSemantics {
                contentDescription = ParcoursText.headerSentence(xp)
                progressBarRangeInfo = ProgressBarRangeInfo(p.xpInto.toFloat(), 0f..p.xpSpan.toFloat())
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp * s),
        ) {
            RankBadge(
                rank, ParcoursDims.HeaderShape * s * scale, rankColor(rank), Modifier.testTag("parcours_header_shape"), "${fill.level}", 26.sp,
                numberColor = rankOnColor(rank), brush = rankBrush(rank),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp * s)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        rank.title, Modifier.weight(1f).testTag("parcours_header_name"), fontFamily = HealthListValue, fontSize = 26.sp, color = PbColors.TextPrimary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text("Niveau ${fill.level}", Modifier.testTag("parcours_header_level"), fontFamily = HealthBody, fontSize = 15.sp, color = PbColors.ParcoursTitleMuted, maxLines = 1)
                }
                RankXpBar(fill, ParcoursDims.HeaderBar * s, PbColors.HeaderBarTrack, Modifier.testTag("parcours_header_bar"))
                // Les chiffres défilent avec la barre (format français à chaque image) ; TalkBack lit la valeur finale (clearAndSetSemantics du parent).
                Text(
                    "${ParcoursText.xpText(fill.into)} / ${ParcoursText.xpText(fill.span)} XP", Modifier.testTag("parcours_header_xp"), style = tnumStyle(), fontFamily = HealthBody,
                    fontSize = 14.sp, color = PbColors.ParcoursTextMuted, maxLines = 2,
                )
            }
        }
        // Les deux puces côte à côte sur une ligne (« Niveau 15 », « Badges 7 / 23 ») ; à partir de ×1,5 elles passent à la ligne proprement.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp * s), verticalArrangement = Arrangement.spacedBy(8.dp * s)) {
            LevelRewards.nextRewardLevel(fill.level)?.let { "Niveau $it" }?.let { chip ->
                Row(
                    Modifier.heightIn(min = maxOf(ParcoursDims.Chip * s, 48.dp)).clip(RoundedCornerShape(50)).background(PbColors.CardReached)
                        .clickable(enabled = onGoToReward != null, interactionSource = remember { MutableInteractionSource() }, indication = null) { onGoToReward?.invoke() }
                        .testTag("parcours_chip_reward")
                        .clearAndSetSemantics {
                            contentDescription = ParcoursText.rewardChipDescription(xp).orEmpty()
                            role = Role.Button
                            onClick(label = null) { onGoToReward?.invoke(); true }
                        }
                        .padding(horizontal = 16.dp * s),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp * s),
                ) {
                    Icon(RewardIcon, null, Modifier.size(18.dp * s), tint = PbColors.XpAccent)
                    Text(chip, Modifier.testTag("parcours_chip_reward_text"), fontFamily = HealthBody, fontSize = 15.sp, color = PbColors.TextPrimary, maxLines = 2)
                }
            }
            // Puce « Badges 7 / 23 » : icône de badge, texte, chevron ; ouvre la collection (zone tactile ≥ 48 dp).
            Row(
                Modifier.heightIn(min = maxOf(ParcoursDims.Chip * s, 48.dp)).clip(RoundedCornerShape(50)).background(PbColors.CardReached)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpenBadges)
                    .testTag("parcours_chip_badges")
                    .clearAndSetSemantics {
                        contentDescription = BadgeText.chipDescription(xp)
                        role = Role.Button
                        onClick(label = null) { onOpenBadges(); true }
                    }
                    .padding(start = 16.dp * s, end = 12.dp * s),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp * s),
            ) {
                Icon(Icons.Filled.MilitaryTech, null, Modifier.size(18.dp * s), tint = PbColors.XpAccent)
                Text(BadgeText.chip(xp), Modifier.testTag("parcours_chip_badges_text"), fontFamily = HealthBody, fontSize = 15.sp, color = PbColors.TextPrimary, maxLines = 2)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp * s), tint = PbColors.ParcoursTitleMuted)
            }
        }
    }
}

// --- Liste ---

/** Fondu du haut de la liste : les cartes disparaissent progressivement sous l'en-tête au lieu d'être coupées net. */
private fun Modifier.fadingTop(height: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = height.toPx()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
    }

/**
 * Centre la ligne d'indice [index] dans la liste (la liste est inversée : le « début » est le bas). Positions lues sur les mesures réelles de la
 * liste, pas calculées à priori.
 */
suspend fun LazyListState.centerItem(index: Int) {
    scrollToItem(index)
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    scrollBy(info.offset + info.size / 2f - layoutInfo.viewportSize.height / 2f)
}

/**
 * Ouvre la liste sur la position du joueur (centrée), puis la recentre quand la hauteur visible, l'échelle de police ou la position change, tant
 * que l'utilisateur n'a pas fait défiler lui-même.
 */
@Composable
private fun CenterOnPlayer(state: LazyListState, target: Int, fontScale: Float) {
    var userScrolled by remember { mutableStateOf(false) }
    var programmatic by remember { mutableStateOf(false) }
    LaunchedEffect(state) { snapshotFlow { state.isScrollInProgress }.collect { if (it && !programmatic) userScrolled = true } }
    val viewport = state.layoutInfo.viewportSize.height
    LaunchedEffect(target, fontScale, viewport) {
        if (userScrolled || viewport == 0) return@LaunchedEffect
        programmatic = true
        try {
            state.centerItem(target)
        } finally {
            withFrameNanos { }
            withFrameNanos { }
            programmatic = false
        }
    }
}

@Composable
private fun ParcoursRowView(
    row: ParcoursRow, index: Int, count: Int, railAbove: Rank?, railBelow: Rank?, xp: XpState, s: Float, shape: Float, xpFill: XpFillFrame, isPlayer: Boolean,
    onSelect: (ParcoursRow) -> Unit, arenaSeen: ArenaSeen, onArenaRevealed: (Rank) -> Unit,
) {
    val state = ParcoursRows.state(row, xp)
    val fill = (xpFill.rail - index).coerceIn(0f, 1f)
    // Chaque tronçon du rail prend la couleur de SON rang (docs/PLAN_mouvement.md §5) ; le remplissage s'arrête à la position exacte.
    val railOwn = ParcoursRows.rankOf(row)
    val railColors = RankBarStyle.colors(railOwn)
    val tap = rememberRowTap(state, onSelect)
    if (row is ParcoursRow.Finale) {
        FinaleRow(xp, s, shape, state, fill, isPlayer, tap, arenaSeen, onArenaRevealed)
        // (la finale dessine son propre rail : extrémité prismatique une fois le niveau 50 atteint)
        return
    }
    val dot = when {
        row is ParcoursRow.Level -> if (state == RowState.REACHED) Dot.REACHED else Dot.UPCOMING
        row is ParcoursRow.Reward && state == RowState.REACHED -> Dot.REACHED
        else -> Dot.NONE
    }
    val gap = ParcoursDims.RowGap * s
    Box(Modifier.fillMaxWidth().drawBehind { drawRail(index, count, s, fill, dot, railColors, railAbove, railBelow, railOwn) }.testTag("parcours_rail:${row.key}")) {
        if (row is ParcoursRow.Arena) {
            Box(Modifier.tapShake(tap)) { ArenaBlock(row.rank, state, xp, s, shape, arenaSeen, onArenaRevealed, tap.onSelect, row) }
        } else {
            Box(
                Modifier.fillMaxWidth().padding(start = ParcoursDims.CardLeft * s, end = ParcoursDims.SideMargin * s, top = gap / 2, bottom = gap / 2)
                    .tapShake(tap).rowSemantics(row, state, xp, tap.onSelect),
            ) {
                when (row) {
                    is ParcoursRow.Level -> LevelCard(row.level, state, ParcoursRows.isNextLevel(row, xp), xp, s)
                    is ParcoursRow.Progress -> ProgressCard(row.level, xp, s, xpFill)
                    is ParcoursRow.Reward -> RewardCard(row.level, state, xp, s)
                    else -> Unit
                }
            }
        }
        if (isPlayer) PlayerMarker(xpFill.level, s, shape, Modifier.align(Alignment.CenterStart))
    }
}

/** Tap sur une ligne : haptique (Reject sur un élément verrouillé), tremblement horizontal si verrouillé (coupé sans animations), puis la feuille. */
class RowTap(val onSelect: (ParcoursRow) -> Unit, val shake: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>)

@Composable
private fun rememberRowTap(state: RowState, onSelect: (ParcoursRow) -> Unit): RowTap {
    val haptic = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    val latest = rememberUpdatedState(onSelect)
    return remember(state, motion) {
        RowTap({ row ->
            val locked = state == RowState.UPCOMING
            haptic.performHapticFeedback(if (locked) HapticFeedbackType.Reject else HapticFeedbackType.ContextClick)
            if (locked) scope.launch { shake.shake(motion) }
            latest.value(row)
        }, shake)
    }
}

private fun Modifier.tapShake(tap: RowTap): Modifier = graphicsLayer { translationX = ShakeMotion.offsetDp(tap.shake.value) * density }

/** Ligne cliquable, un seul élément TalkBack (nom + état, rôle bouton, clic). */
@Composable
private fun Modifier.rowSemantics(row: ParcoursRow, state: RowState, xp: XpState, onSelect: (ParcoursRow) -> Unit): Modifier = this
    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(row) }
    .testTag("parcours_row:${row.key}")
    .clearAndSetSemantics {
        contentDescription = ParcoursText.name(row, state, xp)
        stateDescription = ParcoursText.stateText(row, state, xp)
        role = Role.Button
        onClick(label = null) { onSelect(row); true }
        if (row is ParcoursRow.Progress) progressBarRangeInfo = ProgressBarRangeInfo(xp.progress.xpInto.toFloat(), 0f..xp.progress.xpSpan.toFloat())
    }

/** Repère du joueur sur le rail : la forme de son rang (en couleur du rang) et son niveau ; arrive avec un rebond puis respire (coupé sans animations). */
@Composable
private fun PlayerMarker(level: Int, s: Float, shape: Float, modifier: Modifier) {
    // Le repère reste à gauche des cartes (x = 80) même à la plus grande police : plafonné à ×1,3 (et 1,05 de respiration).
    val size = ParcoursDims.Marker * s * shape.coerceAtMost(1.3f)
    val scale = rememberMarkerScale()
    val railCenter = (ParcoursDims.RailLeft + ParcoursDims.RailWidth / 2) * s
    Box(
        modifier.offset(x = railCenter - size / 2).graphicsLayer { scaleX = scale; scaleY = scale }.testTag("parcours_marker").clearAndSetSemantics { },
    ) {
        val rank = Rank.of(level)
        RankBadge(rank, size, rankColor(rank), number = "$level", numberSize = 20.sp, numberColor = rankOnColor(rank), brush = rankBrush(rank))
    }
}

private enum class Dot { NONE, UPCOMING, REACHED }

/** La tranche de rail de la ligne : piste, remplissage accent depuis le bas (part [fill] de la ligne) et point à hauteur du centre de la ligne. */
private fun DrawScope.drawRail(index: Int, count: Int, s: Float, fill: Float, dot: Dot, colors: List<Color>, above: Rank?, below: Rank?, own: Rank) {
    val accent = colors.first()
    // Aux frontières de rang : dégradé court (RailBlend, 40 dp au total) centré sur la frontière, donc 20 dp dans chaque ligne voisine ; au bord
    // commun les deux lignes ont exactement la même couleur (mélange 50 / 50). La piste est d'un gris unique : rien à dégrader.
    val h = size.height
    val reach = (ParcoursDims.RailBlend.toPx() / 2f).coerceAtMost(h / 2f)
    val mixTop = above?.takeIf { it != own }?.let { RankBarStyle.mix(accent, RankBarStyle.solid(it), 0.5f) }
    val mixBottom = below?.takeIf { it != own }?.let { RankBarStyle.mix(accent, RankBarStyle.solid(it), 0.5f) }
    val paint: Brush = when {
        colors.size > 1 -> Brush.verticalGradient(colors, 0f, h) // prisme
        mixTop == null && mixBottom == null -> SolidColor(accent)
        else -> Brush.verticalGradient(
            colorStops = arrayOf(0f to (mixTop ?: accent), reach / h to accent, 1f - reach / h to accent, 1f to (mixBottom ?: accent)), startY = 0f, endY = h,
        )
    }
    val x = ParcoursDims.RailLeft.toPx() * s
    val w = ParcoursDims.RailWidth.toPx() * s
    val r = w / 2f
    val top = if (index == count - 1) CornerRadius(r) else CornerRadius.Zero
    val bottom = if (index == 0) CornerRadius(r) else CornerRadius.Zero
    drawPath(Path().apply { addRoundRect(RoundRect(x, 0f, x + w, size.height, top, top, bottom, bottom)) }, PbColors.RailTrack)
    if (fill > 0f) {
        val y = size.height * (1f - fill)
        val fillTop = if (fill < 1f || index == count - 1) CornerRadius(r) else CornerRadius.Zero
        drawPath(Path().apply { addRoundRect(RoundRect(x, y, x + w, size.height, fillTop, fillTop, bottom, bottom)) }, paint)
    }
    val c = Offset(x + r, size.height / 2f)
    when (dot) {
        Dot.UPCOMING -> drawCircle(PbColors.RailDotUpcoming, ParcoursDims.DotUpcoming.toPx() * s / 2f, c)
        Dot.REACHED -> {
            drawCircle(PbColors.Background, ParcoursDims.DotReached.toPx() * s / 2f, c)
            drawCircle(accent, (ParcoursDims.DotReached - ParcoursDims.DotRing * 2).toPx() * s / 2f, c)
        }
        Dot.NONE -> Unit
    }
}

// --- Cartes ---

@Composable
private fun LevelCard(level: Int, state: RowState, next: Boolean, xp: XpState, s: Float) {
    val reached = state == RowState.REACHED
    val key = "level:$level"
    Row(
        Modifier.fillMaxWidth().heightIn(min = ParcoursDims.LevelRowHeight * s).clip(RoundedCornerShape(ParcoursDims.LevelRowRadius * s))
            .background(if (reached) PbColors.CardReached else PbColors.CardUpcoming).padding(horizontal = 18.dp * s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            ParcoursText.levelTitle(level), Modifier.weight(1f).testTag("parcours_title:$key"), fontFamily = HealthPeriod, fontSize = 16.sp,
            color = when { reached -> PbColors.TextPrimary; next -> PbColors.ParcoursTextMuted; else -> PbColors.ParcoursTextFaint },
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (reached) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp * s)) {
                Icon(Icons.Filled.Check, null, Modifier.size(16.dp * s), tint = PbColors.CheckGreen)
                JourneyDates.short(xp.levelDays[level])?.let {
                    Text(it, Modifier.testTag("parcours_line:$key"), fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.ParcoursTextMuted, maxLines = 1)
                }
            }
        }
    }
}

/** Carte de progression : la seule « position actuelle », avec la barre d'XP et ce qu'il reste ; pas de carte séparée pour le niveau actuel. */
@Composable
internal fun ProgressCard(level: Int, xp: XpState, s: Float, fill: XpFillFrame) {
    val key = "progress:$level"
    // Carte teintée par le rang (fond, titre, pourcentage, texte secondaire) ; au changement de rang elle fond avec la barre (même image d'XP).
    val titleColor = RankCardStyle.titleAt(fill)
    Column(
        Modifier.fillMaxWidth().heightIn(min = ParcoursDims.ProgressHeight * s).clip(RoundedCornerShape(ParcoursDims.BigRadius * s))
            .background(RankCardStyle.brush(RankCardStyle.backgroundAt(fill)))
            .padding(horizontal = 20.dp * s, vertical = 18.dp * s),
        verticalArrangement = Arrangement.spacedBy(10.dp * s),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Text(
                ParcoursText.progressTitle(fill.level), Modifier.weight(1f).testTag("parcours_title:$key"), fontFamily = HealthListValue, fontSize = 18.sp, lineHeight = 22.sp,
                color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text("${fill.percent} %", style = tnumStyle(), fontFamily = HealthListValue, fontSize = 15.sp, lineHeight = 20.sp, color = titleColor, maxLines = 1)
        }
        RankXpBar(fill, ParcoursDims.ProgressBar * s, Color.Black.copy(alpha = 0.28f), Modifier.testTag("parcours_card_bar"))
        Text(
            "Encore ${ParcoursText.xpText(fill.remaining)} XP", Modifier.testTag("parcours_line:$key"), style = tnumStyle(), fontFamily = HealthBody, fontSize = 14.sp, lineHeight = 18.sp,
            color = RankCardStyle.secondaryAt(fill), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RewardCard(level: Int, state: RowState, xp: XpState, s: Float) {
    val reached = state == RowState.REACHED
    val key = "reward:$level"
    Row(
        Modifier.fillMaxWidth().heightIn(min = ParcoursDims.RewardHeight * s).clip(RoundedCornerShape(ParcoursDims.BigRadius * s))
            .background(if (reached) PbColors.CardReached else PbColors.CardUpcoming).padding(horizontal = 16.dp * s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp * s),
    ) {
        Box(
            Modifier.size(ParcoursDims.Tile * s).clip(RoundedCornerShape(ParcoursDims.TileRadius * s))
                .background(if (reached) PbColors.XpContainer else PbColors.ParcoursTileLocked),
            contentAlignment = Alignment.Center,
        ) {
            Icon(RewardIcon, null, Modifier.size(ParcoursDims.TileIcon * s), tint = if (reached) PbColors.OnXpContainer else PbColors.ParcoursIconMuted)
        }
        Column(Modifier.weight(1f).padding(vertical = 12.dp * s), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                ParcoursText.rewardTitle(level, state), Modifier.testTag("parcours_title:$key"), fontFamily = HealthPeriod, fontSize = 17.sp,
                color = if (reached) PbColors.TextPrimary else PbColors.ParcoursTitleMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                ParcoursText.rewardLine(level, state, xp), Modifier.testTag("parcours_line:$key"), fontFamily = HealthBody, fontSize = 14.sp,
                color = if (reached) PbColors.XpAccent else PbColors.ParcoursTextFaint, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Arène d'un rang dans le flux (sans fond), cliquable : un seul élément TalkBack ; s'anime à l'entrée, et se révèle une fois si jamais vue pleine. */
@Composable
private fun ArenaBlock(
    rank: Rank, state: RowState, xp: XpState, s: Float, shape: Float, arenaSeen: ArenaSeen, onRevealed: (Rank) -> Unit, onSelect: (ParcoursRow) -> Unit,
    row: ParcoursRow,
) {
    val unseen = state == RowState.REACHED && arenaSeen.shouldAnimate(rank)
    val anim = rememberArenaReveal(unseen) { onRevealed(rank) }
    ArenaContent(rank, state, xp, s, shape, anim, Modifier.rowSemantics(row, state, xp, onSelect))
}

/**
 * Finale Gigachad, tout en haut : halo multicolore, couronne prismatique, étiquette, nom, phrase, puis la récompense finale ; le rail s'arrête
 * sous elle avec une extrémité marquée (anneau), et ne passe pas au-dessus. Le repère du joueur se pose sur l'extrémité une fois le niveau 50 atteint.
 */
@Composable
private fun FinaleRow(
    xp: XpState, s: Float, shape: Float, state: RowState, fill: Float, isPlayer: Boolean, tap: RowTap, arenaSeen: ArenaSeen,
    onRevealed: (Rank) -> Unit,
) {
    val onSelect = tap.onSelect
    val reached = state == RowState.REACHED
    val unseen = reached && arenaSeen.shouldAnimate(Rank.GIGACHAD)
    val anim = rememberArenaReveal(unseen) { onRevealed(Rank.GIGACHAD) }
    val rank = Rank.GIGACHAD
    Column(Modifier.fillMaxWidth().tapShake(tap), horizontalAlignment = Alignment.CenterHorizontally) {
        val size = ParcoursDims.CrownShape * s * shape
        val haloRadius = ParcoursDims.FinaleHalo * s / 2
        // En haut de la liste (défilement maximal) : au moins 32 dp entre le bas de l'en-tête et le haut visible du halo (70 % du rayon, le reste est
        // transparent) ; la liste ajoute déjà [ParcoursDims.TopFade] au-dessus de la finale.
        val top = (ParcoursDims.FinaleTopClearance - ParcoursDims.TopFade + haloRadius * 0.7f - size / 2).coerceAtLeast(ParcoursDims.ArenaPadTop * s)
        Column(
            // La finale est au-dessus de la fin du rail : rien ne l'encadre à gauche, elle est centrée sur l'axe de l'ÉCRAN.
            Modifier.fillMaxWidth().padding(top = top, start = 16.dp * s, end = 16.dp * s).rowSemantics(ParcoursRow.Finale, state, xp, onSelect),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                ArenaShape(
                    rank, size, s, anim, locked = !reached, haloRadius = haloRadius, haloPeak = 0.24f, modifier = Modifier.testTag("parcours_shape:finale"),
                )
                if (reached) {
                    Text(
                        "${XpRules.LAST_PATH_LEVEL}", Modifier.offset(y = size * (RankShapes.numberCenter(rank) - 0.5f)).testTag("parcours_finale_number"),
                        fontFamily = HealthDigit, fontSize = 40.sp, color = rankOnColor(rank), maxLines = 1,
                    )
                }
            }
            RarityPill(rank, rankColor(rank), Modifier.padding(top = 10.dp * s).testTag("parcours_pill:finale"))
            Text(
                rank.title, Modifier.fillMaxWidth().testTag("parcours_title:finale"), fontFamily = HealthListValue, fontSize = 34.sp, color = Color(0xFFF2F2F2), textAlign = TextAlign.Center, maxLines = 2,
            )
            Text(
                ParcoursText.finaleLine(state), Modifier.fillMaxWidth().testTag("parcours_line:finale"), fontFamily = HealthBody, fontSize = 14.sp, color = PbColors.ParcoursTextMuted,
                textAlign = TextAlign.Center, maxLines = 2,
            )
            Text(
                ParcoursText.arenaPhrase(rank), Modifier.fillMaxWidth().testTag("parcours_phrase:finale"), fontFamily = HealthBody, fontSize = 15.sp, color = rankPhraseColor(rank),
                textAlign = TextAlign.Center, maxLines = 3, style = BalancedLines,
            )
        }
        val reward = ParcoursRow.Reward(XpRules.LAST_PATH_LEVEL)
        // Carte « Récompense finale » : la largeur des autres cartes, centrée sur l'écran.
        Box(
            Modifier.padding(top = 18.dp * s).width((ParcoursDims.REF_WIDTH - ParcoursDims.CardLeft.value - ParcoursDims.SideMargin.value).dp * s)
                .rowSemantics(reward, state, xp, onSelect),
        ) {
            FinaleRewardCard(state, xp, s)
        }
        Spacer(Modifier.height(ParcoursDims.FinaleRailGap * s)) // 48 dp de vide : la finale se détache du flux
        // Extrémité du rail : anneau (le repère du joueur le remplace une fois le niveau atteint), collée en haut ; la piste continue vers le bas.
        val endSize = if (isPlayer) ParcoursDims.Marker * s * shape.coerceAtMost(1.3f) else ParcoursDims.RingEnd * s
        Box(Modifier.fillMaxWidth().height(endSize / 2 + 24.dp * s).testTag("parcours_finale_end").drawBehind { drawRailEnd(s, fill > 0f, endSize.toPx()) }) {
            if (isPlayer) PlayerMarker(xp.level, s, shape, Modifier.align(Alignment.TopStart))
        }
    }
}

/** Piste du rail depuis l'anneau (au centre de la hauteur) vers le bas, et l'anneau ; en bleu XP quand le niveau 50 est atteint. */
private fun DrawScope.drawRailEnd(s: Float, reached: Boolean, endPx: Float) {
    val x = ParcoursDims.RailLeft.toPx() * s
    val w = ParcoursDims.RailWidth.toPx() * s
    val r = w / 2f
    val cy = endPx / 2f // l'extrémité (anneau ou repère) est collée en haut du bloc
    val down = CornerRadius.Zero
    val p = Path().apply { addRoundRect(RoundRect(x, cy, x + w, size.height, down, down, down, down)) }
    // Niveau 50 atteint : piste et anneau en prisme (couleurs de Gigachad), sinon gris.
    if (reached) drawPath(p, Brush.verticalGradient(RankBarStyle.colors(Rank.GIGACHAD), cy, size.height)) else drawPath(p, SolidColor(PbColors.RailTrack))
    val ring = ParcoursDims.RingEnd.toPx() * s
    val border = ParcoursDims.RingBorder.toPx() * s
    val c = Offset(x + r, cy)
    if (reached) drawCircle(Brush.verticalGradient(RankBarStyle.colors(Rank.GIGACHAD), cy - ring / 2f, cy + ring / 2f), ring / 2f, c)
    else drawCircle(PbColors.RailDotUpcoming, ring / 2f, c)
    drawCircle(PbColors.Background, ring / 2f - border, c)
}

/** Récompense finale intégrée sous la finale : « Récompense finale » / « Débloquée au niveau 50 » (ou « Obtenue le … »). */
@Composable
private fun FinaleRewardCard(state: RowState, xp: XpState, s: Float) {
    val reached = state == RowState.REACHED
    val level = XpRules.LAST_PATH_LEVEL
    Row(
        Modifier.fillMaxWidth().heightIn(min = ParcoursDims.FinaleRewardHeight * s).clip(RoundedCornerShape(ParcoursDims.BigRadius * s))
            .background(if (reached) PbColors.CardReached else PbColors.CardUpcoming).padding(horizontal = 16.dp * s, vertical = 12.dp * s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp * s),
    ) {
        Box(
            Modifier.size(ParcoursDims.FinaleTile * s).clip(RoundedCornerShape(18.dp * s)).background(if (reached) PbColors.XpContainer else PbColors.ParcoursTileLocked),
            contentAlignment = Alignment.Center,
        ) {
            Icon(RewardIcon, null, Modifier.size(24.dp * s), tint = if (reached) PbColors.OnXpContainer else PbColors.ParcoursTitleMuted)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                ParcoursText.rewardTitle(level, state), Modifier.testTag("parcours_title:reward:$level"), fontFamily = HealthPeriod, fontSize = 16.sp,
                color = PbColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                ParcoursText.rewardLine(level, state, xp), Modifier.testTag("parcours_line:reward:$level"), fontFamily = HealthBody, fontSize = 14.sp,
                color = if (reached) PbColors.XpAccent else PbColors.ParcoursTextFaint, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Feuille de détail d'une ligne du Parcours : poignée ([PbSheet]), contenu, 24 dp, « Fermer » ([SheetBody]). */
@Composable
fun ParcoursDetailSheet(detail: ParcoursDetail, onDismiss: () -> Unit) {
    PbSheet(onDismiss) { ParcoursDetailSheetContent(detail, onDismiss) }
}

/** Contenu de la feuille (sans la fenêtre : captures et tests JVM). */
@Composable
fun ParcoursDetailSheetContent(detail: ParcoursDetail, onClose: () -> Unit) {
    SheetBody(onClose) {
        // Barre et chiffres de la carte de progression : de 0 à la valeur à CHAQUE ouverture (rien n'est mémorisé) ; TalkBack lit la valeur finale.
        val sheetFill = detail.barPos?.let { rememberXpFillAt(null, it, true) }
        val countP = rememberTimedProgress(PbMotion.CountXp, PbMotion.Decelerate)
        val rank = detail.arena
        if (rank != null) {
            // Feuille d'arène : le visuel de l'arène en petit (forme 64 dp avec halo, atténuée + cadenas si verrouillée), puis rareté, nom, phrase…
            Column(Modifier.fillMaxWidth().testTag("parcours_sheet"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.padding(top = 20.dp, bottom = 12.dp)) {
                    ArenaShape(
                        rank, 64.dp, 1f, ArenaAnim(1f, 1f, 1f), locked = detail.arenaLocked, haloRadius = 60.dp, haloPeak = 0.20f,
                        modifier = Modifier.testTag("parcours_sheet_shape"),
                    )
                }
                RarityPill(rank, rankColor(rank), Modifier.testTag("parcours_sheet_pill"))
                Text(detail.title, Modifier.fillMaxWidth().testTag("parcours_sheet_title"), fontFamily = HealthListValue, fontSize = 24.sp, color = PbColors.TextPrimary, textAlign = TextAlign.Center, maxLines = 3)
                detail.lines.forEachIndexed { i, l ->
                    Text(
                        l, Modifier.fillMaxWidth().testTag("parcours_sheet_line:$i"), fontFamily = HealthBody, fontSize = if (i == 0) 16.sp else 15.sp,
                        color = if (i == 0) rankPhraseColor(rank) else PbColors.TextSecondary, textAlign = TextAlign.Center, maxLines = 3,
                    )
                }
            }
            return@SheetBody
        }
        Column(Modifier.fillMaxWidth().testTag("parcours_sheet"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(detail.title, Modifier.testTag("parcours_sheet_title"), fontFamily = HealthListValue, fontSize = 22.sp, color = PbColors.TextPrimary, maxLines = 3)
            detail.subtitle?.let {
                val shown = if (sheetFill != null) "${sheetFill.percent} % · encore ${ParcoursText.xpText(sheetFill.remaining)} XP" else it
                Text(shown, Modifier.testTag("parcours_sheet_subtitle").semantics { contentDescription = it }, style = tnumStyle(), fontFamily = HealthBody, fontSize = 16.sp, color = PbColors.XpAccent, maxLines = 3)
            }
            if (sheetFill != null) RankXpBar(sheetFill, ParcoursDims.ProgressBar, PbColors.RailTrack, Modifier.padding(vertical = 6.dp).testTag("parcours_sheet_bar"))
            else detail.barFraction?.let { XpBar(it, ParcoursDims.ProgressBar, PbColors.RailTrack, PbColors.XpAccent, Modifier.padding(vertical = 6.dp).testTag("parcours_sheet_bar")) }
            detail.lines.forEachIndexed { i, l ->
                val shown = if (sheetFill != null && i == 0) "${ParcoursText.xpText(sheetFill.into)} / ${ParcoursText.xpText(sheetFill.span)} XP" else l
                Text(shown, Modifier.testTag("parcours_sheet_line:$i").semantics { contentDescription = l }, style = tnumStyle(), fontFamily = HealthBody, fontSize = 16.sp, color = PbColors.TextSecondary, maxLines = 3)
            }
            detail.rank?.let { r ->
                Row(Modifier.padding(top = 6.dp).testTag("parcours_sheet_rank"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RankBadge(r, 32.dp, rankColor(r), Modifier.testTag("parcours_sheet_rank_shape"), brush = rankBrush(r))
                    Text("Rang ${r.title}", Modifier.testTag("parcours_sheet_rank_text"), fontFamily = HealthListValue, fontSize = 16.sp, color = PbColors.TextPrimary, maxLines = 2)
                }
            }
        }
        detail.sectionTitle?.let { title ->
            Text(title, Modifier.padding(top = 16.dp, bottom = 6.dp).testTag("parcours_sheet_section"), fontFamily = HealthListValue, fontSize = 16.sp, color = PbColors.TextPrimary, maxLines = 2)
            if (detail.section.isEmpty()) {
                Text("Aucune XP gagnée aujourd'hui", fontFamily = HealthBody, fontSize = 16.sp, color = PbColors.TextSecondary, maxLines = 3)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                detail.section.forEachIndexed { i, row ->
                    if (row.total) Box(Modifier.fillMaxWidth().height(1.dp).background(PbColors.Outline).testTag("parcours_sheet_separator"))
                    Row(Modifier.fillMaxWidth().testTag("parcours_sheet_row:$i"), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        Text(
                            row.label, Modifier.weight(1f), fontFamily = if (row.total) HealthListValue else HealthBody, fontSize = 16.sp,
                            fontWeight = if (row.total) FontWeight.Bold else null, color = if (row.total) PbColors.TextPrimary else PbColors.TextSecondary, maxLines = 3,
                        )
                        Text(
                            row.amount?.let { "+${ParcoursText.xpText(Count.value(0, it, countP))} XP" } ?: row.value,
                            Modifier.semantics { contentDescription = row.value }, style = tnumStyle(), fontFamily = HealthListValue, fontSize = 16.sp, fontWeight = if (row.total) FontWeight.Bold else null,
                            color = PbColors.XpAccent, maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}
