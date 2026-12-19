package com.sentinelledigital.autoflip.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TerminalDarkColorScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = TerminalObsidian,
    primaryContainer = SignalOrangeContainer,
    onPrimaryContainer = SignalOrangeGlow,
    secondary = MarketCyan,
    onSecondary = TerminalObsidian,
    secondaryContainer = MarketCyanContainer,
    onSecondaryContainer = MarketCyan,
    tertiary = BullishGreen,
    onTertiary = TerminalObsidian,
    tertiaryContainer = BullishGreenContainer,
    onTertiaryContainer = BullishGreen,
    background = TerminalObsidian,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = TerminalObsidian,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = TerminalCard,
    surfaceContainerHigh = TerminalElevated,
    surfaceContainerHighest = TerminalElevated,
    outline = TerminalBorder,
    outlineVariant = TerminalBorderBright,
    error = AlertRed,
    onError = TextPrimary,
    errorContainer = AlertRedContainer,
    onErrorContainer = AlertRed
)

val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun AutoFlipTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TerminalDarkColorScheme,
        typography = Typography,
        shapes = TerminalShapes,
        content = content
    )
}
