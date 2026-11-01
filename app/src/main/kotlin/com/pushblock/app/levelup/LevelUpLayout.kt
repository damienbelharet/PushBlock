package com.pushblock.app.levelup

/** Placement vertical de l'écran de montée de niveau (dp depuis le haut) après adaptation à la hauteur et à la taille du texte de rang. */
data class LevelUpPlacement(
    /** Facteur de compression verticale (1 = positions de la spec). */
    val scale: Float,
    /** Remontée du bloc badge + texte de rang (dp, dans le repère de la spec) pour laisser la place au bouton. */
    val shiftDp: Float,
    val bandTopDp: Float,
    val bandBottomDp: Float,
    /** Position du titre à l'état final (la montée du titre y arrive). */
    val titleTopDp: Float,
    val badgeTopDp: Float,
    val badgeSizeDp: Float,
    val rankTextTopDp: Float,
    val ctaTopDp: Float,
    /** Bas du contenu (texte de rang, ou badge sans texte) avant le bouton : le bouton ne recouvre jamais rien si c'est vrai. */
    val contentBottomDp: Float,
    val fits: Boolean,
)

/**
 * Positions de la spec (docs/ref/levelup/SPEC_mouvement_levelup.md : écran 448 × 997 dp) et règle d'adaptation (plan §3.4) :
 * le bouton est ancré en bas ; si le texte de rang (plus haut à grande police) toucherait le bouton, le bloc du badge REMONTE (dans la limite de
 * la bande de chevrons du bas) puis, si ça ne suffit pas, toute la pile se compresse verticalement. Sur l'écran de référence rien ne bouge
 * tant que le texte tient (cas ×1,0 à ×2,0 testé).
 */
object LevelUpLayout {
    const val REF_HEIGHT = 997f
    const val BAND_TOP = 98f
    const val BAND_BOTTOM = 226f
    const val BAND_HEIGHT = 26f
    const val TITLE_TOP = 150f
    const val BADGE_TOP = 300f
    const val BADGE_SIZE = 200f
    const val RANK_TEXT_TOP = 560f
    const val RANK_TEXT_GAP = 12f
    const val CTA_HEIGHT = 56f
    const val CTA_BOTTOM = 40f
    const val SIDE_MARGIN = 24f

    /** Écart minimal exigé entre le texte de rang et le bouton. */
    const val MIN_GAP = 16f

    /** Écart minimal entre le bas de la bande de chevrons du bas et le haut du badge quand le bloc remonte. */
    const val BAND_CLEARANCE = 8f
    const val MIN_SCALE = 0.55f

    /** Diamètre du halo = 1,7 × le badge (340 / 200) ; rayon où il s'éteint = 62 % de la distance au coin (farthest-corner CSS). */
    const val HALO_RATIO = 1.7f
    fun haloFadeRadiusDp(badgeSizeDp: Float): Float = badgeSizeDp * HALO_RATIO / 2f * Math.sqrt(2.0).toFloat() * 0.62f

    fun compute(heightDp: Float, rankBlockDp: Float): LevelUpPlacement {
        val ctaTop = heightDp - CTA_BOTTOM - CTA_HEIGHT
        val hasRank = rankBlockDp > 0f
        val bottom = if (hasRank) RANK_TEXT_TOP + rankBlockDp else BADGE_TOP + BADGE_SIZE
        val need = bottom + MIN_GAP - ctaTop
        val maxShift = BADGE_TOP - (BAND_BOTTOM + BAND_HEIGHT + BAND_CLEARANCE)
        val shift = need.coerceIn(0f, maxShift)
        var f = 1f
        if (need - shift > 0.01f) {
            val lowest = (if (hasRank) RANK_TEXT_TOP else BADGE_TOP + BADGE_SIZE) - shift
            val room = ctaTop - MIN_GAP - (if (hasRank) rankBlockDp else 0f)
            f = (room / lowest).coerceIn(MIN_SCALE, 1f)
        }
        val badgeTop = (BADGE_TOP - shift) * f
        val rankTop = (RANK_TEXT_TOP - shift) * f
        val contentBottom = if (hasRank) rankTop + rankBlockDp else badgeTop + BADGE_SIZE * f
        return LevelUpPlacement(
            scale = f, shiftDp = shift, bandTopDp = BAND_TOP * f, bandBottomDp = BAND_BOTTOM * f, titleTopDp = TITLE_TOP * f,
            badgeTopDp = badgeTop, badgeSizeDp = BADGE_SIZE * f, rankTextTopDp = rankTop, ctaTopDp = ctaTop,
            contentBottomDp = contentBottom, fits = contentBottom + MIN_GAP <= ctaTop + 0.01f,
        )
    }
}
