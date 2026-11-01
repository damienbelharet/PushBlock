package com.pushblock.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpState

/** TalkBack du badge de niveau : « Rang Athlète, niveau 10, 175 sur 250 XP, ouvrir le Parcours ». */
fun levelBadgeSentence(xp: XpState): String {
    val p = xp.progress
    return "Rang ${Rank.of(xp.level).title}, niveau ${p.level}, ${ParcoursText.xpText(p.xpInto)} sur ${ParcoursText.xpText(p.xpSpan)} XP, ouvrir le Parcours"
}

/** Cotes du badge de niveau : forme 32 dp × [shapeScale], barre de 4 dp, 36 dp de long quand elle est à droite (même largeur que la forme dessous). */
object LevelBadgeDims {
    val Shape = 32.dp
    val BarLength = 36.dp
    val BarGap = 4.dp
    val BarSideGap = 6.dp

    /** Largeur VISUELLE du badge (forme + barre), sans la zone tactile de 48 dp qui peut la dépasser. */
    fun visualWidth(fontScale: Float, barBelow: Boolean): Dp {
        val shape = Shape * shapeScale(fontScale)
        return if (barBelow) shape else shape + BarSideGap + BarLength
    }
}

/**
 * Badge de niveau de l'Accueil (phase 3) : forme du rang (couleur du rang, prisme pour Gigachad) avec le niveau dedans, ~32 dp, et une fine
 * barre d'XP de 4 dp en couleur du rang ([fill] : image courante du remplissage), SOUS la forme ([barBelow], même largeur) ou à sa droite.
 * Un seul élément TalkBack, rôle bouton. [onClick] ouvre le Parcours (l'appelant donne l'haptique).
 */
@Composable
fun LevelBadge(xp: XpState, fill: XpFillFrame, onClick: () -> Unit, modifier: Modifier = Modifier, barBelow: Boolean = true) {
    // Forme, numéro et barre décrivent le même niveau à chaque instant : celui de l'image [fill] (TalkBack lit l'état final, `xp`).
    val rank = fill.shownRank
    val fontScale = LocalDensity.current.fontScale
    val shape = 32.dp * shapeScale(fontScale)
    val stacked = barBelow
    val p = xp.progress
    val shownLevel = fill.level
    // Le numéro grandit avec la police mais reste plafonné à une part de la forme (≈ celle de l'en-tête du Parcours, 0,41 à ×1,0 → 0,54 à ×2,0).
    val density = LocalDensity.current
    val digits = if (shownLevel >= 100) 3 else 2
    val numberSize = with(density) {
        val wanted = (if (digits >= 3) 11.sp else 14.sp).toDp()
        // La couronne (Gigachad) n'a que sa bande basse pour le numéro : plafond un peu plus bas.
        minOf(wanted, shape * (if (digits >= 3) 0.36f else if (rank == Rank.GIGACHAD) 0.38f else 0.5f)).toPx().toSp()
    }
    val content: @Composable () -> Unit = {
        RankBadge(
            rank, shape, rankColor(rank), Modifier.testTag("home_level_shape"), "$shownLevel", numberSize,
            numberColor = rankOnColor(rank), brush = rankBrush(rank),
        )
        RankXpBar(fill, 4.dp, PbColors.HeaderBarTrack, Modifier.width(if (stacked) shape else LevelBadgeDims.BarLength).testTag("home_level_bar"))
    }
    val semantics = Modifier
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .testTag("home_level_badge")
        .clearAndSetSemantics {
            contentDescription = levelBadgeSentence(xp)
            role = Role.Button
            progressBarRangeInfo = ProgressBarRangeInfo(p.xpInto.toFloat(), 0f..p.xpSpan.toFloat())
            onClick(label = null) { onClick(); true }
        }
    if (stacked) {
        Column(modifier.then(semantics), horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(LevelBadgeDims.BarGap, Alignment.CenterVertically)) { content() }
    } else {
        Row(modifier.then(semantics), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LevelBadgeDims.BarSideGap)) { content() }
    }
}
