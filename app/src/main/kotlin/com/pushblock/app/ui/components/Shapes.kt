package com.pushblock.app.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.pushblock.app.geometry.RadialShape

/** Contour à [lobes] ondulations douces d'amplitude relative [amplitude] (0,07 = 7 % du rayon) : cookie, trèfle… */
fun radialPath(size: Size, lobes: Int, amplitude: Float, steps: Int = 240): Path = Path().apply {
    RadialShape.points(size.width, size.height, lobes, amplitude, steps).forEachIndexed { i, (x, y) ->
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Contour « cookie » (rétrocompatible : même signature qu'avant). */
fun cookiePath(size: Size, lobes: Int, amplitude: Float, steps: Int = 240): Path = radialPath(size, lobes, amplitude, steps)

/** Forme « cookie » (pastille de l'écran du jour : 12 crans ; sceau d'objectif atteint : 12 crans). */
class CookieShape(private val lobes: Int = 12, private val amplitude: Float = 0.07f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(cookiePath(size, lobes, amplitude))
}

/** Forme à lobes quelconque (trèfle du Parcours : 4 lobes, amplitude 14 %). */
class RadialShapeOutline(private val lobes: Int, private val amplitude: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(radialPath(size, lobes, amplitude))
}
