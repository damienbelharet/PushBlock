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
    /** Deux colonnes de même largeur, séparées par [Gap] ; le diamètre de l'anneau = la largeur d'une colonne. */
    val Gap = 8.dp
    val TileGap = 8.dp
    val TileRadius = 26.dp
    /** Hauteur d'une tuile = 0,40 × le diamètre de l'anneau ; la colonne de tuiles (3 tuiles + 2 [TileGap]) dépasse donc l'anneau. */
    const val TileHeightRatio = 0.40f
}

/** Indicateur de pages façon Google : points ronds, le point actif est allongé. */
@Composable
fun PageIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == current
            val w = animateDpAsState(if (active) 20.dp else 8.dp, com.pushblock.app.ui.theme.PbMotion.DpSpring, label = "dot").value
            Box(Modifier.width(w).height(8.dp).clip(CircleShape).background(if (active) PbColors.TextPrimary else PbColors.PagerDotInactive))
        }
    }
}
