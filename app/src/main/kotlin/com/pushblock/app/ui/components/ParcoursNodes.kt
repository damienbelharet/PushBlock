package com.pushblock.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.journey.NodeState
import com.pushblock.app.journey.ParcoursItem
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.BadgeKind

/** Cookie des niveaux : 9 ondulations douces (amplitude 6 %). */
val ParcoursCookie: Shape = CookieShape(9, 0.06f)

/** Trèfle des badges : 4 lobes (amplitude 14 %). */
val ParcoursClover: Shape = RadialShapeOutline(4, 0.14f)

/**
 * Échelle des nœuds selon l'échelle de police : ils grandissent avec elle (le chiffre en sp doit rester dedans) mais moins vite, et jamais au
 * point de déborder de la largeur de l'écran.
 */
fun nodeScale(fontScale: Float): Float = (1f + (fontScale - 1f) * 0.5f).coerceIn(1f, 1.4f)

/** Couleurs d'un nœud : face, arête (relief), contenu (chiffre, icône). */
class NodeColors(val face: Color, val edge: Color, val content: Color)

fun levelColors(state: NodeState): NodeColors =
    if (state == NodeState.LOCKED) NodeColors(PbColors.ParcoursLocked, PbColors.ParcoursLockedEdge, PbColors.OnParcoursLocked)
    else NodeColors(PbColors.ParcoursTeal, PbColors.ParcoursTealEdge, PbColors.OnParcoursObtained)

/** Couleur de la métrique d'un badge : séries et « semaine sans joker » en orange Série, pompes et défi libre en teal ; gris verrouillé. */
fun badgeColors(kind: BadgeKind, state: NodeState): NodeColors = when {
    state == NodeState.LOCKED -> NodeColors(PbColors.ParcoursLocked, PbColors.ParcoursLockedEdge, PbColors.OnParcoursLocked)
    kind == BadgeKind.STREAK || kind == BadgeKind.NO_JOKER -> NodeColors(PbColors.SerieOrange, PbColors.SerieOrangeEdge, PbColors.OnParcoursObtained)
    else -> NodeColors(PbColors.ParcoursTeal, PbColors.ParcoursTealEdge, PbColors.OnParcoursObtained)
}

fun badgeIcon(kind: BadgeKind): ImageVector = when (kind) {
    BadgeKind.STREAK -> Icons.Filled.LocalFireDepartment
    BadgeKind.PUSHUPS -> Icons.Filled.FitnessCenter
    BadgeKind.FREE -> Icons.Filled.Bolt
    BadgeKind.NO_JOKER -> Icons.Filled.Style
}

/** Taille (dp, déjà à l'échelle) de la forme d'un nœud. */
fun nodeSize(item: ParcoursItem, state: NodeState, scale: Float): Dp = when (item) {
    is ParcoursItem.Level -> (if (state == NodeState.CURRENT) ParcoursDims.CurrentNode else ParcoursDims.LevelNode) * scale
    is ParcoursItem.Reward -> ParcoursDims.RewardNode * scale
}

/** Largeur de la boîte d'un nœud : l'anneau d'XP du niveau courant déborde de la forme. */
fun nodeBoxWidth(item: ParcoursItem, state: NodeState, scale: Float): Dp =
    nodeSize(item, state, scale) + if (item is ParcoursItem.Level && state == NodeState.CURRENT) ParcoursDims.CurrentRingExtra * 2 * scale else 0.dp

/** Forme avec relief : [shape] de taille [size] en [face], et la même forme décalée de [ParcoursDims.Relief] vers le bas en [edge]. */
@Composable
fun ReliefNode(shape: Shape, size: Dp, face: Color, edge: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    Box(modifier.size(size, size + ParcoursDims.Relief)) {
        Box(Modifier.align(Alignment.BottomCenter).size(size).clip(shape).background(edge))
        Box(Modifier.align(Alignment.TopCenter).size(size).clip(shape).background(face), contentAlignment = Alignment.Center) { content() }
    }
}

/** Anneau de progression d'XP : piste grise, arc teal (départ en haut, sens horaire). [fraction] déjà animée. */
@Composable
fun XpRing(fraction: Float, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = ParcoursDims.RingStroke.toPx()
        val inset = w / 2f
        val arc = Size(this.size.width - w, this.size.height - w)
        drawArc(PbColors.ParcoursLocked, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
        drawArc(PbColors.ParcoursTeal, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Niveau : cookie (gris verrouillé, teal obtenu) ; le niveau en cours porte l'anneau d'XP. */
@Composable
fun LevelNodeView(level: Int, state: NodeState, fraction: Float, scale: Float, modifier: Modifier = Modifier) {
    val colors = levelColors(state)
    if (state == NodeState.CURRENT) {
        val size = ParcoursDims.CurrentNode * scale
        val ring = size + ParcoursDims.CurrentRingExtra * 2 * scale
        Box(modifier.size(ring, ring + ParcoursDims.Relief), contentAlignment = Alignment.TopCenter) {
            XpRing(fraction, ring)
            ReliefNode(ParcoursCookie, size, colors.face, colors.edge, Modifier.align(Alignment.Center)) {
                Text("$level", fontFamily = HealthDigit, fontSize = 40.sp, color = colors.content)
            }
        }
    } else {
        ReliefNode(ParcoursCookie, ParcoursDims.LevelNode * scale, colors.face, colors.edge, modifier) {
            Text("$level", fontFamily = HealthDigit, fontSize = 28.sp, color = colors.content)
        }
    }
}

/** Badge : trèfle, gris verrouillé, couleur de la métrique obtenu (icône sombre), y compris au-dessus du niveau courant. */
@Composable
fun BadgeNodeView(kind: BadgeKind, state: NodeState, scale: Float, modifier: Modifier = Modifier) {
    val colors = badgeColors(kind, state)
    val size = ParcoursDims.BadgeNode * scale
    ReliefNode(ParcoursClover, size, colors.face, colors.edge, modifier) {
        Icon(badgeIcon(kind), null, Modifier.size(size * 0.46f), tint = colors.content)
    }
}

/** Forme retenue pour le nœud récompense (choix de Damien après comparaison, voir RewardShapes.kt). */
val RewardShapeInUse = RewardShapeChoice.ARCH

/** Couleurs du nœud récompense : gris verrouillé, bleu `#7FCFFF` obtenu (icône sombre). */
fun rewardColors(state: NodeState): NodeColors =
    if (state == NodeState.LOCKED) NodeColors(PbColors.ParcoursLocked, PbColors.ParcoursLockedEdge, PbColors.OnParcoursLocked)
    else NodeColors(PbColors.RewardBlue, PbColors.RewardBlueEdge, PbColors.OnParcoursObtained)

/** Récompense : une forme M3 Expressive avec l'icône cadeau ; mystère tant que la récompense n'est pas codée (jamais de texte de récompense). */
@Composable
fun RewardNodeView(state: NodeState, scale: Float, modifier: Modifier = Modifier, shape: RewardShapeChoice = RewardShapeInUse) {
    val colors = rewardColors(state)
    val size = ParcoursDims.RewardNode * scale
    ReliefNode(rewardShape(shape), size, colors.face, colors.edge, modifier) {
        Icon(RewardIcon, null, Modifier.size(size * 0.5f), tint = colors.content)
    }
}

/** Le nœud d'un [item] dans l'état [state]. */
@Composable
fun ParcoursNodeView(item: ParcoursItem, state: NodeState, fraction: Float, scale: Float, modifier: Modifier = Modifier) {
    when (item) {
        is ParcoursItem.Level -> LevelNodeView(item.level, state, fraction, scale, modifier)
        is ParcoursItem.Reward -> RewardNodeView(state, scale, modifier)
    }
}
