package com.sentinelledigital.autoflip.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AutoFlipDarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = Background,
    primaryContainer = PrimaryMuted,
    onPrimaryContainer = Primary,
    secondary = TextSecondary,
    onSecondary = Background,
    secondaryContainer = SurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = PrimaryHover,
    onTertiary = Background,
    tertiaryContainer = PrimaryMuted,
    onTertiaryContainer = PrimaryHover,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Background,
    surfaceContainerLow = Background,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceElevated,
    outline = BorderStrong,
    outlineVariant = Border,
    error = Danger,
    onError = TextPrimary,
    errorContainer = DangerMuted,
    onErrorContainer = Danger
)

val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AutoFlipTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AutoFlipDarkColorScheme,
        typography = Typography,
        shapes = TerminalShapes,
        content = content
    )
}
