package com.pushblock.app.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Contour « cookie » : cercle à [lobes] ondulations douces d'amplitude relative [amplitude] (0,07 = 7 % du rayon). */
fun cookiePath(size: Size, lobes: Int, amplitude: Float, steps: Int = 240): Path {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val base = min(size.width, size.height) / 2f / (1f + amplitude) // les sommets restent dans la zone
    return Path().apply {
        for (i in 0..steps) {
            val a = (2.0 * Math.PI * i / steps).toFloat()
            val r = base * (1f + amplitude * cos(lobes * a))
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/** Forme « cookie » (pastille de l'écran du jour : 12 crans ; sceau d'objectif atteint : 12 crans). */
class CookieShape(private val lobes: Int = 12, private val amplitude: Float = 0.07f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(cookiePath(size, lobes, amplitude))
}
