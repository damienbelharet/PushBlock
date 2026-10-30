package com.pushblock.app.geometry

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Formes à rayon modulé par un cosinus : r(a) = base × (1 + amplitude × cos(lobes × a)). Logique pure (sans Compose) pour
 * être testable ; [com.pushblock.app.ui.components.radialPath] en fait un Path. 9 lobes à 6 % = « cookie » (niveaux),
 * 4 lobes à 14 % = « trèfle » (badges), 12 lobes à 7 % = pastilles de l'Accueil.
 */
object RadialShape {
    /** Rayon relatif (base = 1) à l'angle [angle] en radians : maximum aux sommets des lobes. */
    fun relativeRadius(angle: Float, lobes: Int, amplitude: Float): Float = 1f + amplitude * cos(lobes * angle)

    /** Rayon de base pour que les sommets des lobes restent dans la zone [width] × [height]. */
    fun baseRadius(width: Float, height: Float, amplitude: Float): Float = min(width, height) / 2f / (1f + amplitude)

    /** Points du contour fermé (le dernier répète le premier), centré dans [width] × [height] : paires x, y. */
    fun points(width: Float, height: Float, lobes: Int, amplitude: Float, steps: Int = 240): List<Pair<Float, Float>> {
        val cx = width / 2f
        val cy = height / 2f
        val base = baseRadius(width, height, amplitude)
        return (0..steps).map { i ->
            val a = (2.0 * Math.PI * i / steps).toFloat()
            val r = base * relativeRadius(a, lobes, amplitude)
            (cx + r * cos(a)) to (cy + r * sin(a))
        }
    }
}
