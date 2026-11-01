package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.pushblock.app.ui.theme.HealthDigit
import com.pushblock.app.ui.theme.PbColors
import com.pushblock.app.xp.Rank
import com.pushblock.app.xp.RankColors

/** Forme d'un [RoundedPolygon] étirée à la taille de la zone (le contour garde ses proportions relatives). */
class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val b = FloatArray(4).also { polygon.calculateBounds(it) } // gauche, haut, droite, bas
        val path = polygon.toPath().asComposePath()
        val m = Matrix().apply {
            scale(size.width / (b[2] - b[0]), size.height / (b[3] - b[1]))
            translate(-b[0], -b[1])
        }
        path.transform(m)
        return Outline.Generic(path)
    }
}

/**
 * Formes des rangs (docs/PLAN_parcours.md §3quater.3 ; toutes figées). Construites avec `androidx.graphics.shapes` : material3 1.4.0 n'a pas
 * `MaterialShapes`, « Flower » et « Sunny » sont des équivalents, pas les polygones officiels.
 */
object RankShapes {
    /** Fleur à 6 pétales profonds (Athlète). */
    private val Flower = PolygonShape(RoundedPolygon.star(6, 1f, 0.5f, CornerRounding(0.5f), CornerRounding(0.12f)))

    /** Soleil : 8 pointes nettes (peu d'arrondi en bout), creux marqués : se distingue du cookie 9 lobes même petit et gris (Master). */
    private val Sunny = PolygonShape(RoundedPolygon.star(8, 1f, 0.68f, CornerRounding(0.04f), CornerRounding(0.05f)))

    /** Étoile éclatée à 12 pointes arrondies (Légende). */
    private val Burst = PolygonShape(RoundedPolygon.star(12, 1f, 0.62f, CornerRounding(0.1f)))

    /** Couronne (Gigachad) : cinq pointes sur une bande rectangulaire ; le numéro se centre dans cette bande, jamais sur les pointes. */
    private val Crown = PolygonShape(
        RoundedPolygon(floatArrayOf(0f, 1f, 0f, 0.22f, 0.25f, 0.5f, 0.5f, 0f, 0.75f, 0.5f, 1f, 0.22f, 1f, 1f), CornerRounding(0.07f)),
    )

    fun of(rank: Rank): Shape = when (rank) {
        Rank.DOOMSCROLLER -> CircleShape
        Rank.PNJ -> RoundedCornerShape(30)
        Rank.CIVIL -> RadialShapeOutline(4, 0.14f)
        Rank.ATHLETE -> Flower
        Rank.MACHINE -> CookieShape(9, 0.06f)
        Rank.MASTER -> Sunny
        Rank.LEGENDE -> Burst
        Rank.GIGACHAD -> Crown
    }

    /**
     * Hauteur (part de la forme, 0 = haut) où se centre le numéro : le milieu pour toutes les formes, le milieu de la bande rectangulaire
     * sous les pointes pour la couronne (la bande va des creux, à 50 %, au bas de la forme).
     */
    fun numberCenter(rank: Rank): Float = if (rank == Rank.GIGACHAD) 0.76f else 0.5f
}

/** Forme d'un rang avec son numéro de niveau (ou un contenu libre), en couleur [color] ; le numéro est centré selon [RankShapes.numberCenter]. */
@Composable
fun RankBadge(
    rank: Rank, size: Dp, color: Color, modifier: Modifier = Modifier, number: String? = null, numberSize: TextUnit = TextUnit.Unspecified,
    numberColor: Color = PbColors.OnXpAccent, numberFamily: FontFamily = HealthDigit, brush: Brush? = null, alpha: Float = 1f,
    content: @Composable () -> Unit = {},
) {
    val fill = Modifier.clip(RankShapes.of(rank)).let { if (brush != null) it.background(brush, alpha = alpha) else it.background(color.copy(alpha = color.alpha * alpha)) }
    Box(modifier.size(size).then(fill), contentAlignment = Alignment.Center) {
        if (number != null) {
            Text(
                number, Modifier.offset(y = size * (RankShapes.numberCenter(rank) - 0.5f)), style = com.pushblock.app.ui.theme.tnumStyle(),
                fontFamily = numberFamily, fontSize = numberSize,
                color = numberColor,
            )
        }
        content()
    }
}

/**
 * Échelle des formes de rang selon l'échelle de police : elles grandissent avec elle (le chiffre en sp doit rester dedans) mais moins vite, et
 * jamais au-delà de 1,4.
 */
fun shapeScale(fontScale: Float): Float = (1f + (fontScale - 1f) * 0.5f).coerceIn(1f, 1.4f)

/** Couleur du rang (Gigachad : premier arrêt du prisme, utiliser [rankBrush] pour le dégradé). */
fun rankColor(rank: Rank): Color = Color(rank.colorArgb)

/** Texte sombre posé sur la forme pleine d'un rang (teinte conservée, contraste ≥ 4,5:1). */
fun rankOnColor(rank: Rank): Color = Color(if (rank.isPrism) 0xFF1A1B1C else RankColors.onColor(rank.colorArgb))

/** Couleur de la phrase d'un rang. */
fun rankPhraseColor(rank: Rank): Color = Color(if (rank.isPrism) 0xFFE3D3F7 else RankColors.phraseColor(rank.colorArgb))

/** Dégradé prismatique en diagonale (forme de Gigachad), null pour les autres rangs. */
fun rankBrush(rank: Rank): Brush? = if (rank.isPrism) Brush.linearGradient(RankColors.PRISM.map { Color(it) }) else null
