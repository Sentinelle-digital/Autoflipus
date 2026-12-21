package com.sentinelledigital.autoflip.ui.theme

import androidx.compose.ui.graphics.Color

// AutoFlip Design System — dark premium palette (fintech / marketplace).
// Single accent: vivid green. Amber and red are reserved for risk and warnings.

val Background = Color(0xFF0F1115)
val Surface = Color(0xFF1A1D23)
val SurfaceElevated = Color(0xFF22262E)

val Primary = Color(0xFF00C853)
val PrimaryHover = Color(0xFF00E676)
val PrimaryMuted = Color(0x2600C853)

val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA0A7B5)
val TextTertiary = Color(0xFF6B7280)

val Success = Color(0xFF00C853)
val Warning = Color(0xFFFFB300)
val Danger = Color(0xFFFF5252)
val DangerMuted = Color(0x26FF5252)
val WarningMuted = Color(0x26FFB300)

val Border = Color(0x14FFFFFF)
val BorderStrong = Color(0x1FFFFFFF)

// Historical names kept so every screen picks up the new palette automatically.
val TerminalObsidian = Background
val TerminalSurface = Surface
val TerminalCard = Surface
val TerminalElevated = SurfaceElevated
val TerminalBorder = Border
val TerminalBorderBright = BorderStrong

val MojitoGreen = Primary
val MojitoLime = PrimaryHover
val MojitoContainer = PrimaryMuted

val BrandOrange = Color(0xFFFF6A13)
val BrandOrangeLight = Color(0xFFFFB23E)

val SignalOrange = Primary
val SignalOrangeGlow = PrimaryHover
val SignalOrangeContainer = PrimaryMuted

val BullishGreen = Success
val BullishGreenContainer = PrimaryMuted

val CautionAmber = Warning
val CautionAmberContainer = WarningMuted

val AlertRed = Danger
val AlertRedContainer = DangerMuted

// Secondary accents collapse to neutral greys so badges never shout louder than the vehicle.
val MarketCyan = TextSecondary
val MarketCyanContainer = SurfaceElevated

val TextMuted = TextTertiary
