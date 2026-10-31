package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.journey.RowState
import com.pushblock.app.ui.theme.HealthBody
import com.pushblock.app.ui.theme.HealthListValue
import com.pushblock.app.ui.theme.ParcoursDims
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors
import com.pushblock.app.xp.XpState

/** Couleur du cadenas posé sur une forme atténuée. */
private val LockTint = Color(0xFFE2E2E2)

/** Arène d'un rang (jusqu'à Légende) : halo, forme, étiquette de rareté, nom, ligne d'info, phrase. Pas une carte : aucun fond. */
@Composable
fun ArenaContent(
    rank: Rank, state: RowState, xp: XpState, s: Float, shape: Float, anim: ArenaAnim, modifier: Modifier = Modifier,
) {
    val reached = state == RowState.REACHED
    // 104 dp pour les arènes verrouillées et celle du rang actuel ; 88 dp pour les rangs déjà dépassés
    val passed = reached && rank != Rank.of(xp.level)
    val size = (if (passed) ParcoursDims.ArenaShapePassed else ParcoursDims.ArenaShape) * s * shape
    val color = rankColor(rank)
    Column(
        modifier.fillMaxWidth().padding(top = ParcoursDims.ArenaPadTop * s, bottom = ParcoursDims.ArenaPadBottom * s, start = ParcoursDims.CardLeft * s, end = ParcoursDims.SideMargin * s), // axe = colonne des cartes (le rail la décale)
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ArenaShape(
            rank, size, s, anim, locked = !reached, haloRadius = ParcoursDims.ArenaHalo * s / 2, haloPeak = if (reached) 0.22f else 0.20f,
            modifier = Modifier.testTag("parcours_shape:rank:${rank.name.lowercase()}"),
        )
        Spacer6(s)
        RarityPill(rank, color, Modifier.testTag("parcours_pill:rank:${rank.name.lowercase()}"))
        Text(
            rank.title, Modifier.fillMaxWidth().testTag("parcours_title:rank:${rank.name.lowercase()}"), fontFamily = HealthListValue, fontSize = 30.sp, color = PbColors.TextPrimary, textAlign = TextAlign.Center,
            maxLines = 2,
        )
        // Deux lignes voulues : le statut, puis les niveaux couverts.
        Text(
            ParcoursText.arenaStatus(rank, state, xp), Modifier.fillMaxWidth().testTag("parcours_line:rank:${rank.name.lowercase()}"), fontFamily = HealthBody, fontSize = 14.sp,
            color = PbColors.ParcoursTextMuted, textAlign = TextAlign.Center, maxLines = 2,
        )
        Text(
            ParcoursText.arenaRange(rank), Modifier.fillMaxWidth().testTag("parcours_range:rank:${rank.name.lowercase()}"), fontFamily = HealthBody, fontSize = 14.sp,
            color = PbColors.ParcoursTextMuted, textAlign = TextAlign.Center, maxLines = 2,
        )
        // Phrase : retour à la ligne équilibré (pas de mot seul sur la 2e ligne), largeur = colonne des cartes.
        Text(
            ParcoursText.arenaPhrase(rank), Modifier.fillMaxWidth().testTag("parcours_phrase:rank:${rank.name.lowercase()}"), fontFamily = HealthBody, fontSize = 15.sp,
            color = rankPhraseColor(rank), textAlign = TextAlign.Center, maxLines = 3, style = BalancedLines,
        )
    }
}

/** Style de retour à la ligne équilibré (titres et phrases courtes). */
val BalancedLines = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)

@Composable
private fun Spacer6(s: Float) = Box(Modifier.size(1.dp, 4.dp * s))

/** Étiquette de rareté : pilule, 12 sp, majuscules espacées, couleur du rang sur un fond à 14 %. */
@Composable
fun RarityPill(rank: Rank, color: Color, modifier: Modifier = Modifier) {
    val bg = if (rank.isPrism) Modifier.background(Brush.horizontalGradient(RankColors.PRISM.map { Color(it) }), RoundedCornerShape(12.dp))
    else Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
    Text(
        if (rank.isPrism) com.pushblock.app.journey.ParcoursText.FINALE_TAG else rank.rarity,
        modifier.then(bg).padding(horizontal = if (rank.isPrism) 14.dp else 12.dp, vertical = 4.dp),
        fontFamily = HealthListValue, fontSize = 12.sp, fontWeight = if (rank.isPrism) FontWeight.Bold else FontWeight.SemiBold,
        letterSpacing = if (rank.isPrism) 2.sp else 1.5.sp, color = if (rank.isPrism) Color(0xFF1A1B1C) else color, maxLines = 2, textAlign = TextAlign.Center,
    )
}

/** Forme du rang avec son halo derrière (déborde de la zone, sans la grandir) ; zoom et fondu de [anim], cadenas dans le corps si [locked]. */
@Composable
fun ArenaShape(
    rank: Rank, size: androidx.compose.ui.unit.Dp, s: Float, anim: ArenaAnim, locked: Boolean, haloRadius: androidx.compose.ui.unit.Dp, haloPeak: Float,
    modifier: Modifier = Modifier,
) {
    val color = rankColor(rank)
    val brush = rankBrush(rank)
    val shapeAlpha = if (locked) ArenaMotion.DIM else anim.reveal
    Box(
        modifier.size(size).drawBehind {
            val r = haloRadius.toPx()
            val a = haloPeak * anim.halo
            val stops = if (rank.isPrism) arrayOf(
                0f to Color(RankColors.PRISM[3]).copy(alpha = a), 0.32f to Color(RankColors.PRISM[1]).copy(alpha = 0.6f * a),
                0.52f to Color(RankColors.PRISM[0]).copy(alpha = 0.25f * a), 0.7f to Color.Transparent,
            ) else arrayOf(
                0f to color.copy(alpha = a), 0.45f to color.copy(alpha = a * 0.3f), 0.7f to Color.Transparent,
            )
            drawCircle(Brush.radialGradient(*stops, center = center, radius = r), r, center)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = anim.zoom; scaleY = anim.zoom }, contentAlignment = Alignment.Center) {
            RankBadge(rank, size, color, brush = brush, alpha = shapeAlpha) {
                if (locked) {
                    Icon(Icons.Filled.Lock, null, Modifier.size(size * 0.28f).offset(y = size * (RankShapes.numberCenter(rank) - 0.5f)), tint = LockTint)
                } else if (rank.isPrism) {
                    // numéro 50 posé par l'appelant (finale)
                }
            }
        }
    }
}

/** Haptique « confirmation » d'une arène révélée (respecte le réglage système des vibrations). */
@Composable
fun rememberRevealHaptic(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return { haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
}

/** [rememberArenaAnim] avec l'haptique et le marquage « vue » à la fin de la révélation. */
@Composable
fun rememberArenaReveal(unseen: Boolean, onSeen: () -> Unit): ArenaAnim {
    val haptic = rememberRevealHaptic()
    val seen = rememberUpdatedState(onSeen)
    return rememberArenaAnim(unseen, onRevealed = { haptic(); seen.value() })
}
