package com.pulsestream.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val PulseBg = Color(0xFF0C1016)
val PulseSurface = Color(0xFF141A22)
val PulseSurfaceVariant = Color(0xFF1C2430)
val PulseTeal = Color(0xFF22C5D6)
val PulseTealContainer = Color(0xFF103740)
val PulseTextPrimary = Color(0xFFF0F4F8)
val PulseTextSecondary = Color(0xFF9AA7B8)
val PulseBorder = Color(0xFF283242)
val PulseError = Color(0xFFF87171)
val PulseSuccess = Color(0xFF34D399)
val PulseWarning = Color(0xFFFBBF24)

private val DarkColors = darkColorScheme(
    primary = PulseTeal,
    onPrimary = Color(0xFF041E24),
    primaryContainer = PulseTealContainer,
    onPrimaryContainer = PulseTeal,
    background = PulseBg,
    onBackground = PulseTextPrimary,
    surface = PulseSurface,
    onSurface = PulseTextPrimary,
    surfaceVariant = PulseSurfaceVariant,
    onSurfaceVariant = PulseTextSecondary,
    outline = PulseBorder,
    error = PulseError,
    onError = Color(0xFF2D0A0A)
)

private val PulseTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun PulseStreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = PulseTypography,
        content = content
    )
}
