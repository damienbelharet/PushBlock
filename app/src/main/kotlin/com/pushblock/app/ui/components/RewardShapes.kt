package com.pushblock.app.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath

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
 * Formes candidates du nœud récompense, dans l'esprit des formes M3 Expressive « Gem » et « Arch » (utilisées nulle part ailleurs : le cookie,
 * le trèfle et le sceau sont pris). `MaterialShapes` n'existe pas dans material3 1.4.0 (le projet) : ce sont des équivalents construits avec
 * `androidx.graphics.shapes` (déjà dans le projet), pas les polygones officiels.
 */
enum class RewardShapeChoice { GEM, ARCH }

/** Gemme : pentagone à épaules larges et pointe en bas, coins arrondis. */
private val GemPolygon = RoundedPolygon(
    floatArrayOf(0.22f, 0f, 0.78f, 0f, 1f, 0.36f, 0.5f, 1f, 0f, 0.36f),
    CornerRounding(0.09f),
)

/** Arche : rectangle dont le haut est un demi-cercle, bas à coins doucement arrondis. */
private val ArchPolygon = RoundedPolygon(
    floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
    perVertexRounding = listOf(CornerRounding(0.5f), CornerRounding(0.5f), CornerRounding(0.12f), CornerRounding(0.12f)),
)

private val GemShape = PolygonShape(GemPolygon)
private val ArchShape = PolygonShape(ArchPolygon)

fun rewardShape(choice: RewardShapeChoice): Shape = when (choice) {
    RewardShapeChoice.GEM -> GemShape
    RewardShapeChoice.ARCH -> ArchShape
}
