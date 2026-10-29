package com.pushblock.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Schéma de couleurs sombre personnalisé pour PushBlock.
 */
private val PushBlockDarkColorScheme = darkColorScheme(
    primary = PrimaryPurple,
    onPrimary = TextPrimary,
    primaryContainer = PrimaryPurpleLight,
    secondary = SuccessGreen,
    onSecondary = TextPrimary,
    secondaryContainer = SuccessGreenLight,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed,
    onError = TextPrimary,
    outline = TextDisabled,
)

/**
 * Thème principal de l'application PushBlock.
 * Toujours en mode sombre pour un look sportif et immersif.
 */
@Composable
fun PushBlockTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PushBlockDarkColorScheme,
        typography = PushBlockTypography,
        content = content
    )
}
