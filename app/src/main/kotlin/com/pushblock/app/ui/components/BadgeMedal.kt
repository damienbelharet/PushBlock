package com.pushblock.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.pushblock.app.xp.BadgeColor
import com.pushblock.app.xp.BadgeFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hexagone arrondi des badges (sommet en haut, coins bien ronds), à l'échelle uniforme (sans déformation). Aucune forme de rang n'est
 * réutilisée : le trèfle est celui de Civil.
 */
object BadgeHexShape : Shape {
    private val polygon: RoundedPolygon by lazy {
        val pts = FloatArray(12) { i ->
            val a = (PI / 2 + (i / 2) * PI / 3).toFloat()
            if (i % 2 == 0) cos(a) else sin(a)
        }
        RoundedPolygon(pts, CornerRounding(0.32f))
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val b = FloatArray(4).also { polygon.calculateBounds(it) }
        val bw = b[2] - b[0]
        val bh = b[3] - b[1]
        val k = minOf(size.width / bw, size.height / bh)
        val path = polygon.toPath().asComposePath()
        path.transform(Matrix().apply {
            translate(size.width / 2f, size.height / 2f)
            scale(k, k)
            translate(-(b[0] + b[2]) / 2f, -(b[1] + b[3]) / 2f)
        })
        return Outline.Generic(path)
    }
}

/** Icône Material de la famille (fitness_center, local_fire_department, event_available, style, task_alt, bolt). */
fun badgeIcon(family: BadgeFamily): ImageVector = when (family.icon) {
    "fitness_center" -> Icons.Filled.FitnessCenter
    "local_fire_department" -> Icons.Filled.LocalFireDepartment
    "event_available" -> Icons.Filled.EventAvailable
    "style" -> Icons.Filled.Style
    "task_alt" -> Icons.Filled.TaskAlt
    else -> Icons.Filled.Bolt
}

/** Couleurs de la métrique d'une famille (comme dans Progrès) : teal pour pompes et défis libres, orange pour le reste. */
fun badgeColors(family: BadgeFamily): MetricColors = if (family.color == BadgeColor.TEAL) MetricColors.PushUps else MetricColors.Streak

/** Forme et texte de l'icône d'une famille sans palier : fond #262728, icône #8A9190. */
val BadgeEmptyFill = Color(0xFF262728)
val BadgeEmptyIcon = Color(0xFF8A9190)
val BadgeDotEmpty = Color(0xFF3A3B3C)

/**
 * Médaille d'une famille : hexagone [size] avec l'icône (pas de pastille : le chiffre romain est dans la feuille). [highest] = plus haut palier
 * obtenu ; 0 = famille sans palier : forme grise, icône grisée.
 */
@Composable
fun BadgeMedal(family: BadgeFamily, size: Dp, highest: Int, modifier: Modifier = Modifier) {
    val colors = badgeColors(family)
    val none = highest == 0
    Box(modifier.size(size).clip(BadgeHexShape).background(if (none) BadgeEmptyFill else colors.light), contentAlignment = Alignment.Center) {
        Icon(badgeIcon(family), null, Modifier.size(size * 0.5f), tint = if (none) BadgeEmptyIcon else colors.onSeal)
    }
}

/** Rangée de points : un par palier, pleins = obtenus (couleur de la métrique), vides = #3A3B3C. */
@Composable
fun BadgeDots(family: BadgeFamily, obtained: Set<Int>, dot: Dp, modifier: Modifier = Modifier) {
    val colors = badgeColors(family)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(dot * 0.7f)) {
        family.tiers.indices.forEach { i -> Box(Modifier.size(dot).background(if ((i + 1) in obtained) colors.light else BadgeDotEmpty, CircleShape)) }
    }
}
