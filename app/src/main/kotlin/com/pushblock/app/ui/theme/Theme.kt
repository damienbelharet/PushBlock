package com.pushblock.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Formes et dimensions de docs/DESIGN.md. */
object PbDims {
    val CardRadius = 28.dp
    val CardPadding = 18.dp
    val PillHeight = 48.dp
    val PillRadius = 24.dp
    val BadgeRadius = 10.dp
    val FabHeight = 56.dp
    val FabRadius = 18.dp
    val BarHeight = 8.dp
    val BarRadius = 4.dp
    val ScreenMargin = 16.dp
    val BlockSpacing = 20.dp
    val NavBarHeight = 80.dp
    val TintHeight = 520.dp
}

/** Schéma sombre : pas de couleurs dynamiques (Material You), pas de thème clair. */
private val PushBlockDarkColorScheme = darkColorScheme(
    primary = PbColors.AccentBlue,
    onPrimary = PbColors.OnFab,
    primaryContainer = PbColors.ButtonFill,
    onPrimaryContainer = PbColors.OnButtonFill,
    secondary = PbColors.UsageGreen,
    onSecondary = PbColors.OnFab,
    secondaryContainer = PbColors.BadgeSuccess,
    onSecondaryContainer = PbColors.OnBadgeSuccess,
    tertiaryContainer = PbColors.BadgeWarning,
    onTertiaryContainer = PbColors.OnBadgeWarning,
    background = PbColors.Background,
    onBackground = PbColors.TextPrimary,
    surface = PbColors.Background,
    onSurface = PbColors.TextPrimary,
    surfaceVariant = PbColors.SurfaceHigh,
    onSurfaceVariant = PbColors.TextSecondary,
    surfaceContainerLowest = PbColors.Background,
    surfaceContainerLow = PbColors.Card,
    surfaceContainer = PbColors.Card,
    surfaceContainerHigh = PbColors.SurfaceHigh,
    surfaceContainerHighest = PbColors.SurfaceHigh,
    error = PbColors.UsageRed,
    onError = PbColors.OnFab,
    errorContainer = PbColors.BadgeError,
    onErrorContainer = PbColors.OnBadgeError,
    outline = PbColors.Outline,
    outlineVariant = PbColors.Track,
)

private val PushBlockShapes = Shapes(
    extraSmall = RoundedCornerShape(PbDims.BadgeRadius),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(PbDims.FabRadius),
    large = RoundedCornerShape(PbDims.CardRadius),
    extraLarge = RoundedCornerShape(PbDims.CardRadius),
)

/** Thème de PushBlock : toujours sombre, polices du système. */
@Composable
fun PushBlockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PushBlockDarkColorScheme,
        shapes = PushBlockShapes,
        typography = PushBlockTypography,
        content = content,
    )
}
