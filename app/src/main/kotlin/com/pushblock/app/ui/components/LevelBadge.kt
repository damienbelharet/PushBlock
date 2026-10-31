package com.pushblock.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pushblock.app.journey.ParcoursText
import com.pushblock.app.ui.screen.XpBar
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.XpState

/** TalkBack du badge de niveau : « Rang Athlète, niveau 10, 175 sur 250 XP, ouvrir le Parcours ». */
fun levelBadgeSentence(xp: XpState): String {
    val p = xp.progress
    return "Rang ${Rank.of(xp.level).title}, niveau ${p.level}, ${ParcoursText.xpText(p.xpInto)} sur ${ParcoursText.xpText(p.xpSpan)} XP, ouvrir le Parcours"
}

/**
 * Badge de niveau de l'Accueil (phase 3) : forme du rang (couleur du rang, prisme pour Gigachad) avec le niveau dedans, ~32 dp, et une fine
 * barre d'XP bleue de 4 dp ([shownFraction] déjà animée) à droite ; à partir de ×1,5 la barre passe sous la forme (rien ne déborde sur le titre).
 * Un seul élément TalkBack, rôle bouton. [onClick] ouvre le Parcours (l'appelant donne l'haptique).
 */
@Composable
fun LevelBadge(xp: XpState, shownFraction: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val rank = Rank.of(xp.level)
    val fontScale = LocalDensity.current.fontScale
    val shape = 32.dp * shapeScale(fontScale)
    val stacked = fontScale >= 1.5f
    val p = xp.progress
    val content: @Composable () -> Unit = {
        RankBadge(
            rank, shape, rankColor(rank), Modifier.testTag("home_level_shape"), "${p.level}", if (p.level >= 100) 11.sp else 14.sp,
            numberColor = rankOnColor(rank), brush = rankBrush(rank),
        )
        XpBar(shownFraction, 4.dp, PbColors.HeaderBarTrack, PbColors.XpAccent, Modifier.width(if (stacked) shape else 36.dp).testTag("home_level_bar"))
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
        Column(modifier.then(semantics), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) { content() }
    } else {
        Row(modifier.then(semantics).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
