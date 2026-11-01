package com.pushblock.app.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors

/**
 * Couleurs de la carte de progression du Parcours, teintées par le rang (choix du 01/11/2026, docs/PLAN_mouvement.md §15) : fond = couleur du rang
 * à 16 % sur le fond de l'appli (comme la puce de rareté ; prisme : les quatre arrêts en dégradé horizontal, chacun à 16 %), titre et pourcentage =
 * couleur du rang mêlée à 80 % de blanc, texte secondaire = 60 %. Doomscroller : le gris neutre du rang. Au changement de rang, fondu de
 * [com.pushblock.app.ui.theme.PbMotion.Color] (le `mix` de l'image d'XP) ; avec le prisme (pas de mélange possible) bascule à la moitié.
 * Contraste de chaque texte sur le pire arrêt du fond ≥ 4,5:1 (test `RankCardStyleTest`).
 */
object RankCardStyle {
    private const val APP_BACKGROUND = 0xFF131314L
    private const val WHITE = 0xFFFFFFFFL
    const val TINT = 0.16f
    const val TITLE_WHITE = 0.80f
    const val SECONDARY_WHITE = 0.60f

    /** Teinte du texte : la couleur du rang ; le prisme prend sa teinte moyenne (#CDB4FF). */
    private fun hue(rank: Rank): Long = if (rank.isPrism) RankColors.PRISM[1] else rank.colorArgb

    /** Arrêts du fond : un seul (uni) ou les quatre du prisme. */
    fun background(rank: Rank): List<Color> =
        (if (rank.isPrism) RankColors.PRISM.toList() else listOf(rank.colorArgb)).map { Color(RankColors.over(it, TINT, APP_BACKGROUND)) }

    fun title(rank: Rank): Color = Color(RankColors.mix(hue(rank), WHITE, TITLE_WHITE))
    fun secondary(rank: Rank): Color = Color(RankColors.mix(hue(rank), WHITE, SECONDARY_WHITE))

    private fun blend(from: Rank, to: Rank, mix: Float, f: (Rank) -> List<Color>): List<Color> {
        if (from == to || mix >= 1f) return f(to)
        if (mix <= 0f) return f(from)
        if (from.isPrism || to.isPrism) return if (mix < 0.5f) f(from) else f(to)
        return listOf(RankBarStyle.mix(f(from).first(), f(to).first(), mix))
    }

    fun backgroundAt(frame: XpFillFrame): List<Color> = blend(frame.fromRank, frame.rank, frame.mix, ::background)
    fun titleAt(frame: XpFillFrame): Color = blend(frame.fromRank, frame.rank, frame.mix) { listOf(title(it)) }.first()
    fun secondaryAt(frame: XpFillFrame): Color = blend(frame.fromRank, frame.rank, frame.mix) { listOf(secondary(it)) }.first()

    /** Pinceau du fond (uni ou dégradé horizontal). */
    fun brush(stops: List<Color>): Brush = if (stops.size == 1) SolidColor(stops[0]) else Brush.horizontalGradient(stops)
}
