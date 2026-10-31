package com.pushblock.app.ui.theme

import androidx.compose.ui.unit.dp

/** Dimensions de l'onglet Parcours (dp de base : les nœuds grandissent avec la police, voir ParcoursNodes.nodeScale). */
object ParcoursDims {
    val LevelNode = 76.dp
    val CurrentNode = 104.dp
    /** Anneau d'XP autour du niveau courant : marge de chaque côté du nœud et épaisseur du trait. */
    val CurrentRingExtra = 16.dp
    val RingStroke = 7.dp
    val BadgeNode = 64.dp
    val RewardNode = 60.dp
    val Relief = 6.dp

    /** Hauteurs minimales d'une ligne (le contenu les fait grandir). */
    val RowLevel = 124.dp
    val RowCurrent = 200.dp
    val RowSmall = 108.dp
    val RowPadding = 14.dp

    val LabelGap = 14.dp
    val SideMargin = 16.dp

    val PathStroke = 6.dp
    /** Pointillés : épaisseur (part du trait plein) et intervalle. */
    const val DottedStrokeShare = 0.8f
    val DotSpacing = 17.dp
    /** Pente de raccord du tracé à la jonction de deux lignes : dénivelé de référence (même valeur des deux côtés). */
    val JunctionRise = 120.dp

    /** Fondu du haut de la liste, sous l'en-tête. */
    val TopFade = 24.dp

    /** En-tête fixe. */
    val HeaderShape = 60.dp
    val HeaderBar = 8.dp
    val HeaderPadding = 16.dp
}
