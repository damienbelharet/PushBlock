package com.pushblock.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Dimensions de l'onglet Parcours « voie à rail », en dp **de la maquette** (412 dp de large : `docs/ref/parcours/maquette/maquette_D3_bleu.html`).
 * La géométrie (rail, cartes, formes, hauteurs minimales) est multipliée par `largeur réelle / [REF_WIDTH]` ; les textes restent en sp.
 */
object ParcoursDims {
    const val REF_WIDTH = 412f

    // Rail
    val RailLeft = 40.dp
    val RailWidth = 8.dp
    val DotUpcoming = 10.dp
    val DotReached = 14.dp
    val DotRing = 3.dp
    val Marker = 52.dp

    // Cartes
    val CardLeft = 80.dp
    val SideMargin = 16.dp
    val RowGap = 20.dp
    val LevelRowHeight = 52.dp
    val LevelRowRadius = 26.dp
    val ProgressHeight = 104.dp
    val RewardHeight = 88.dp
    val BigRadius = 28.dp
    val Tile = 56.dp
    val TileRadius = 20.dp
    val TileIcon = 28.dp

    // Arènes (maquettes E1, E2)
    val ArenaShape = 104.dp
    val ArenaShapePassed = 88.dp
    val ArenaHalo = 260.dp
    val ArenaPadTop = 16.dp
    val ArenaPadBottom = 12.dp
    val CrownShape = 156.dp
    val FinaleHalo = 432.dp // 360 + 20 %
    val FinaleReward = 300.dp
    /** Espace vide entre la carte « Récompense finale » et la fin du rail : la finale se détache du flux. */
    val FinaleRailGap = 48.dp
    /** Distance minimale entre le bas de l'en-tête et le haut (visible) du halo de la finale, en haut de la liste. */
    val FinaleTopClearance = 32.dp
    val FinaleRewardHeight = 72.dp
    val FinaleTile = 48.dp
    val RingEnd = 20.dp
    val RingBorder = 3.dp
    val RailCap = 28.dp

    // En-tête
    val HeaderShape = 64.dp
    val HeaderBar = 10.dp
    val ProgressBar = 8.dp
    val Chip = 40.dp

    /** Fondu du haut de la liste, sous l'en-tête. */
    val TopFade = 28.dp

    /** Largeur du dégradé du rail à une frontière de rang : 40 dp centrés sur la frontière (20 dp de chaque côté). */
    val RailBlend = 40.dp
}
