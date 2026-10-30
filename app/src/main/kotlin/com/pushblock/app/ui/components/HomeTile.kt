package com.pushblock.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.toPath
import com.pushblock.app.home.TileIcon
import com.pushblock.app.home.TileTone
import com.pushblock.app.home.TileUiState
import com.pushblock.app.ui.theme.PbTiles
import com.pushblock.app.ui.theme.TilePalette
import kotlin.math.min

fun TileTone.palette(): TilePalette = when (this) {
    TileTone.PURPLE -> PbTiles.Purple
    TileTone.GREEN -> PbTiles.Green
    TileTone.AMBER -> PbTiles.Amber
    TileTone.RED -> PbTiles.Red
    TileTone.BLUE -> PbTiles.Blue
    TileTone.TEAL -> PbTiles.Teal
    TileTone.GRAY -> PbTiles.Gray
}

private fun TileIcon.vector(): ImageVector = when (this) {
    TileIcon.SCREEN -> Icons.Filled.PhoneAndroid
    TileIcon.APP -> Icons.Filled.HourglassTop
    TileIcon.JOKER -> Icons.Filled.Style
    TileIcon.LEVEL -> Icons.Filled.Flag
    TileIcon.AVERAGE -> Icons.Filled.BarChart
    TileIcon.CHALLENGES -> Icons.Filled.Bolt
}

/** Largeur de la pilule par rapport au carré qui contient le sceau (même repère unitaire pour les deux formes). */
private const val PILL_RATIO = 0.62f

/** Pilule -> sceau dentelé (10 lobes) : les deux formes sont dans le repère [-1, 1], donc la mise à l'échelle est uniforme. */
private val PillToSeal: Morph by lazy {
    val pill = RoundedPolygon.rectangle(
        width = 2f * PILL_RATIO, height = 2f, rounding = CornerRounding(PILL_RATIO), centerX = 0f, centerY = 0f,
    )
    val seal = RoundedPolygon.star(
        numVerticesPerRadius = 10, radius = 1f, innerRadius = 0.84f,
        rounding = CornerRounding(0.2f), innerRounding = CornerRounding(0.2f), centerX = 0f, centerY = 0f,
    )
    Morph(pill, seal)
}

/**
 * Tuile de l'Accueil : le fond est une barre de progression horizontale (clair = progression, foncé = reste), animée ;
 * à gauche une pilule verticale sombre avec l'icône, qui devient un sceau clair dentelé quand [TileUiState.rewarded].
 * [disabled] : tout en gris (protection coupée). Toute la logique d'état vient du ViewModel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeTile(tile: TileUiState, modifier: Modifier = Modifier, disabled: Boolean = false, onClick: (() -> Unit)? = null) {
    val palette = (if (disabled || tile.noData) TileTone.GRAY else tile.tone).palette()
    val rewarded = tile.rewarded && !disabled
    val spec = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)
    val fill = animateFloatAsState(if (rewarded) 1f else tile.fill.coerceIn(0f, 1f), animationSpec = spring(stiffness = Spring.StiffnessLow), label = "fill")
    val seal = animateFloatAsState(if (rewarded) 1f else 0f, animationSpec = spec, label = "seal")
    val spin = animateFloatAsState(if (rewarded) 18f else 0f, animationSpec = spec, label = "spin")
    val background = animateColorAsState(palette.background, label = "bg")
    val light = animateColorAsState(palette.gaugeLight, label = "light")
    val shapeColor = animateColorAsState(if (rewarded) palette.icon else palette.capsule, label = "shape")
    val iconColor = animateColorAsState(if (rewarded) palette.capsule else palette.icon, label = "icon")
    // Android Path réutilisé à chaque image ; sa version Compose partage le même objet.
    val androidPath = remember { android.graphics.Path() }
    val composePath = remember { androidPath.asComposePath() }
    // L'échelle de police est plafonnée dans les tuiles : la hauteur d'une tuile est fixée par l'anneau.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, ModuleDims.MaxFontScale))) {
        Row(
            modifier.clip(RoundedCornerShape(ModuleDims.TileRadius))
                .drawBehind {
                    drawRect(background.value)
                    drawRect(light.value, size = size.copy(width = size.width * fill.value))
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "${tile.label} : ${tile.value}"
                    if (rewarded) stateDescription = "Objectif atteint"
                }
                .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
                .padding(horizontal = 5.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.fillMaxHeight().aspectRatio(1f).drawBehind {
                    PillToSeal.toPath(seal.value, androidPath)
                    val half = size.minDimension / 2f
                    withTransform({
                        translate(size.width / 2f, size.height / 2f)
                        rotate(spin.value, Offset.Zero)
                        scale(half, half, Offset.Zero)
                    }) { drawPath(composePath, shapeColor.value) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(tile.icon.vector(), null, Modifier.fillMaxSize(0.5f), tint = iconColor.value)
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 6.dp)) {
                TileText(tile.value, palette.value, 20.sp, 9.sp, FontWeight.SemiBold, Modifier.weight(0.58f))
                TileText(tile.label, palette.label, 12.sp, 8.sp, FontWeight.Medium, Modifier.weight(0.42f))
            }
        }
    }
}

/** Une ligne qui rétrécit (auto-size) plutôt que de déborder. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileText(text: String, color: androidx.compose.ui.graphics.Color, max: androidx.compose.ui.unit.TextUnit, min: androidx.compose.ui.unit.TextUnit, weight: FontWeight, modifier: Modifier) {
    BasicText(
        text, modifier.fillMaxWidth(), style = TextStyle(color = color, fontWeight = weight),
        overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = 0.5.sp),
    )
}
