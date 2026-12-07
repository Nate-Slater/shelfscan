package com.roaringbear.shelfscan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Forest = Color(0xFF1F3D2E)
private val ForestLight = Color(0xFF355E48)
private val Brass = Color(0xFFB07D2B)
private val BrassLight = Color(0xFFE0B063)
private val Paper = Color(0xFFF6F1E7)
private val Ink = Color(0xFF131A17)

private val LightScheme = lightColorScheme(
    primary = Forest,
    onPrimary = Paper,
    primaryContainer = Color(0xFFD5E3D8),
    onPrimaryContainer = Forest,
    secondary = Brass,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0DFC2),
    onSecondaryContainer = Color(0xFF4A3310),
    background = Paper,
    onBackground = Ink,
    surface = Color(0xFFFCF9F2),
    onSurface = Ink,
    surfaceVariant = Color(0xFFE8E1D3),
    onSurfaceVariant = Color(0xFF4B4A44),
    outline = Color(0xFF7A7568)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9CC7A9),
    onPrimary = Color(0xFF10281C),
    primaryContainer = ForestLight,
    onPrimaryContainer = Color(0xFFD7EBDD),
    secondary = BrassLight,
    onSecondary = Color(0xFF3A2A0B),
    secondaryContainer = Color(0xFF58401A),
    onSecondaryContainer = Color(0xFFF5E2C4),
    background = Color(0xFF121512),
    onBackground = Color(0xFFE8E4DA),
    surface = Color(0xFF1A1E1A),
    onSurface = Color(0xFFE8E4DA),
    surfaceVariant = Color(0xFF2A2F2A),
    onSurfaceVariant = Color(0xFFC4C0B6),
    outline = Color(0xFF8E8A7F)
)

/**
 * A serif display face for titles against the platform sans for UI text, so the
 * app reads like a catalogue card rather than a generic Material exercise.
 */
private val ShelfTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.6.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun ShelfScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = ShelfTypography,
        content = content
    )
}
