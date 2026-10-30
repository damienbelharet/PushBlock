package com.pushblock.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.pushblock.app.ui.theme.PbColors

/** Dimensions du module de l'Accueil (anneau + 3 tuiles). */
object ModuleDims {
    /** Part de la largeur du module prise par l'anneau. */
    const val RingShare = 0.46f
    val Gap = 12.dp
    val TileGap = 8.dp
    val TileRadius = 26.dp
    /** Plafond de l'échelle de police dans l'anneau et les tuiles (au-delà, la mise en page déborderait). */
    const val MaxFontScale = 1.3f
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
