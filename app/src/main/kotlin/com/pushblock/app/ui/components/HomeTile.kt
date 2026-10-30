package com.pushblock.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.paddingFrom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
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
import com.pushblock.app.ui.theme.HealthLabel
import com.pushblock.app.ui.theme.HealthValue
import com.pushblock.app.ui.theme.PbTiles
import com.pushblock.app.ui.theme.TilePalette

fun TileTone.palette(): TilePalette = when (this) {
    TileTone.PURPLE -> PbTiles.Purple
    TileTone.GREEN -> PbTiles.Green
    TileTone.AMBER -> PbTiles.Amber
    TileTone.RED -> PbTiles.Red
    TileTone.BLUE -> PbTiles.Blue
    TileTone.TEAL -> PbTiles.Teal
    TileTone.GRAY -> PbTiles.Gray
    TileTone.SKY -> PbTiles.Sky
    TileTone.ORANGE -> PbTiles.Orange
    TileTone.AMBER_DARK -> PbTiles.AmberDark
}

private fun TileIcon.vector(): ImageVector = when (this) {
    TileIcon.SCREEN -> Icons.Filled.PhoneAndroid
    TileIcon.APP -> Icons.Filled.HourglassTop
    TileIcon.JOKER -> Icons.Filled.Style
    TileIcon.LEVEL -> Icons.Filled.Flag
    TileIcon.AVERAGE -> Icons.Filled.BarChart
    TileIcon.CHALLENGES -> Icons.Filled.Bolt
    TileIcon.PUSHUPS -> Icons.Filled.FitnessCenter
    TileIcon.FLAME -> Icons.Filled.LocalFireDepartment
    TileIcon.TROPHY -> Icons.Filled.EmojiEvents
}

/**
 * Proportions d'une tuile, toutes relatives à sa hauteur h (mesurées sur docs/ref/health_today.png) : coins 0,263 h, pilule
 * 0,385 h × 0,832 h (retrait 0,075 h à gauche, 0,084 h en haut), texte à 0,566 h, valeur sur la ligne de base 0,474 h
 * (corps 0,293 h), libellé sur 0,751 h (corps 0,187 h).
 */
private const val CORNER = 0.263f
private const val PILL_W = 0.385f
private const val PILL_H = 0.832f
private const val PILL_X = 0.075f
private const val PILL_Y = 0.084f
private const val TEXT_X = 0.566f
private const val VALUE_BASE = 0.474f
private const val LABEL_BASE = 0.751f
private const val VALUE_SIZE = 0.293f
private const val LABEL_SIZE = 0.187f
/** Glyphe de l'icône : ≈ 0,21 h de côté chez Health (pilule comme sceau), soit une boîte Material de 0,25 h. */
private const val ICON = 0.25f
/** Largeur de la pilule dans le repère unitaire (hauteur = 2) ; le sceau est ramené à ce diamètre moins un peu de marge. */
private const val PILL_RATIO = PILL_W / PILL_H
/** Sceau (docs/ref/health_tile_rewarded.jpeg) : 0,467 h pointe à pointe, plus grand que la pilule, centré à 0,319 h du bord gauche (la pilule l'est à 0,268 h). */
private const val SEAL_DIAMETER = 0.467f
private const val SEAL_CX = 0.319f
private const val SEAL_SHIFT = SEAL_CX - (PILL_X + PILL_W / 2f)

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

/** Demi-étendue réelle du sceau dans le repère unitaire (les arrondis rognent les pointes) : sert à viser exactement SEAL_DIAMETER. */
private val SealExtent: Float by lazy {
    val b = android.graphics.RectF()
    android.graphics.Path().also { PillToSeal.toPath(1f, it) }.computeBounds(b, true)
    maxOf(b.width(), b.height()) / 2f
}

/**
 * Tuile de l'Accueil : le fond est une barre de progression horizontale (clair = progression, foncé = reste), animée ;
 * à gauche une pilule verticale sombre (retrait et proportions de Health) avec l'icône, qui devient un sceau clair dentelé quand [TileUiState.rewarded].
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
    // Tailles fixes, proportionnelles à la hauteur (Dp -> sp sans échelle de police, comme Health) ; l'auto-size reste un garde-fou.
    BoxWithConstraints(modifier) {
        val h = maxHeight
        val density = LocalDensity.current
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(h * CORNER))
                .drawBehind {
                    drawRect(background.value)
                    drawRect(light.value, size = size.copy(width = size.width * fill.value))
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "${tile.label} : ${tile.value}"
                    if (rewarded) stateDescription = "Objectif atteint"
                }
                .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it },
        ) {
            Box(
                Modifier.offset(h * PILL_X, h * PILL_Y).size(h * PILL_W, h * PILL_H).drawBehind {
                    PillToSeal.toPath(seal.value, androidPath)
                    val half = size.height / 2f
                    val sealK = size.height / PILL_H * SEAL_DIAMETER / 2f / SealExtent
                    withTransform({
                        translate(size.width / 2f + size.height / PILL_H * SEAL_SHIFT * seal.value, size.height / 2f)
                        rotate(spin.value, Offset.Zero)
                        val k = half + (sealK - half) * seal.value
                        scale(k, k, Offset.Zero)
                    }) { drawPath(composePath, shapeColor.value) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(tile.icon.vector(), null, Modifier.offset(h * SEAL_SHIFT * seal.value).size(h * ICON), tint = iconColor.value)
            }
            Box(Modifier.fillMaxSize().padding(start = h * TEXT_X, end = h * 0.1f)) {
                with(density) {
                    TileText(tile.value, palette.value, (h * VALUE_SIZE).toSp(), HealthValue, h * VALUE_BASE)
                    TileText(tile.label, palette.label, (h * LABEL_SIZE).toSp(), HealthLabel, h * LABEL_BASE)
                }
            }
        }
    }
}

/** Une ligne dont la ligne de base est à [baseline] du haut ; elle rétrécit (auto-size) plutôt que de déborder. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileText(text: String, color: Color, size: TextUnit, family: FontFamily, baseline: Dp) {
    BasicText(
        text, Modifier.fillMaxWidth().paddingFrom(FirstBaseline, before = baseline),
        style = TextStyle(fontFamily = family, color = color),
        overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = size * 0.4f, maxFontSize = size, stepSize = 0.25.sp),
    )
}

/** Emplacement vide : tuile grise (gabarit et coins d'une tuile) avec un « + » ; un appui ouvre l'édition de l'Accueil. */
@Composable
fun EmptyTile(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = PbTiles.Gray
    BoxWithConstraints(modifier) {
        val h = maxHeight
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(h * CORNER)).background(palette.background)
                .semantics { contentDescription = "Emplacement vide, appuyer pour modifier l'accueil" }
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, null, Modifier.size(h * 0.36f), tint = palette.icon) }
    }
}

/** Anneau retiré : disque gris de la taille de l'anneau avec un « + » qui ouvre l'édition. */
@Composable
fun EmptyRing(diameter: Dp, disabled: Boolean = false, onClick: () -> Unit) {
    val palette = PbTiles.Gray
    Box(
        Modifier.size(diameter).clip(CircleShape).background(palette.background)
            .semantics { contentDescription = "Anneau vide, appuyer pour modifier l'accueil" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Add, null, Modifier.size(diameter * 0.3f), tint = if (disabled) palette.capsule else palette.icon) }
}
