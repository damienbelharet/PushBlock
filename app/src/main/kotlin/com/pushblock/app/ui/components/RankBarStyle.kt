package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import com.pushblock.app.mouvement.XpFillFrame
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors

/**
 * Couleur des barres d'XP = couleur du rang actuel (docs/PLAN_mouvement.md §2). Doomscroller : blanc (une barre grise aurait l'air désactivée,
 * option A choisie le 01/11/2026), la forme du rang reste grise. Gigachad : le prisme, sur toute la longueur de la piste.
 */
object RankBarStyle {
    val Doomscroller = Color.White

    /** Couleurs d'un rang : une seule (unie) ou les quatre arrêts du prisme. */
    fun colors(rank: Rank): List<Color> = when {
        rank.isPrism -> RankColors.PRISM.map { Color(it) }
        rank == Rank.DOOMSCROLLER -> listOf(Doomscroller)
        else -> listOf(rankColor(rank))
    }

    /** Le premier plan d'un point ou d'une icône « atteint » : une couleur unie (premier arrêt du prisme pour Gigachad). */
    fun solid(rank: Rank): Color = colors(rank).first()

    /**
     * Couleurs à l'avancement [mix] (0..1) d'un fondu de [from] vers [to] : mélange de deux couleurs unies ; avec un prisme (pas de mélange
     * possible entre un dégradé et une couleur) on bascule à la moitié.
     */
    fun colorsAt(from: Rank, to: Rank, mix: Float): List<Color> {
        if (from == to || mix >= 1f) return colors(to)
        if (mix <= 0f) return colors(from)
        if (from.isPrism || to.isPrism) return if (mix < 0.5f) colors(from) else colors(to)
        return listOf(mix(solid(from), solid(to), mix))
    }

    fun colorsAt(frame: XpFillFrame): List<Color> = colorsAt(frame.fromRank, frame.rank, frame.mix)

    /**
     * Mélange linéaire en sRGB de [a] vers [b] (part [t]) : le même espace que l'interpolation des dégradés de pinceau, donc un milieu « 50 / 50 »
     * est exactement le milieu du dégradé (`androidx.compose.ui.graphics.lerp` travaille en Oklab : milieu différent).
     */
    fun mix(a: Color, b: Color, t: Float): Color =
        Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t)
}

/**
 * Barre d'XP : piste et remplissage arrondis. [colors] (une couleur = unie, plusieurs = dégradé horizontal étalé sur TOUTE la piste, donc la
 * teinte dépend de la position et non du remplissage) ; sans [colors], [fill] uni. [fraction] déjà animée (0..1).
 */
@Composable
fun XpBar(fraction: Float, height: Dp, track: Color, fill: Color, modifier: Modifier = Modifier, colors: List<Color>? = null) {
    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track).drawBehind {
            val w = size.width * fraction.coerceIn(0f, 1f)
            if (w <= 0f) return@drawBehind
            val brush: Brush = if (colors == null || colors.size == 1) SolidColor(colors?.first() ?: fill) else Brush.horizontalGradient(colors, 0f, size.width)
            drawRoundRect(brush, size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2f))
        },
    )
}

/** Barre d'XP à la couleur du rang de l'image [frame] (fondu compris). */
@Composable
fun RankXpBar(frame: XpFillFrame, height: Dp, track: Color, modifier: Modifier = Modifier) =
    XpBar(frame.fraction, height, track, RankBarStyle.solid(frame.rank), modifier, RankBarStyle.colorsAt(frame))
