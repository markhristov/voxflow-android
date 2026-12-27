package com.voxflow.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Calm, eye-friendly warm-charcoal palette with soft sage-teal & muted lavender accents.
 */
object VoxColors {
    val Background = Color(0xFF13151A)
    val Surface = Color(0xFF1B1F27)
    val SurfaceElevated = Color(0xFF232833)
    val SurfaceHighlight = Color(0xFF2C3342)
    val Outline = Color(0xFF303847)
    val TextPrimary = Color(0xFFECEFF4)
    val TextSecondary = Color(0xFFA3ADB8)
    val TextMuted = Color(0xFF6E7887)
    val Cyan = Color(0xFF5EC4B6)       // Soft sage-teal (primary accent)
    val CyanGlow = Color(0xFF47A99C)
    val Violet = Color(0xFF9BA8E5)     // Gentle periwinkle lavender (AI polish)
    val Emerald = Color(0xFF6CC497)    // Calm meadow green (ready/additions)
    val Rose = Color(0xFFE86F68)       // Warm terracotta coral (recording/deletions)
    val Amber = Color(0xFFE5B567)      // Soft warm sand (notices)
}

private val VoxDarkScheme = darkColorScheme(
    primary = VoxColors.Cyan,
    onPrimary = Color(0xFF0A1D1B),
    secondary = VoxColors.Violet,
    onSecondary = Color(0xFF14182E),
    tertiary = VoxColors.Emerald,
    background = VoxColors.Background,
    onBackground = VoxColors.TextPrimary,
    surface = VoxColors.Surface,
    onSurface = VoxColors.TextPrimary,
    surfaceVariant = VoxColors.SurfaceElevated,
    onSurfaceVariant = VoxColors.TextSecondary,
    outline = VoxColors.Outline,
    error = VoxColors.Rose
)

private val VoxTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 19.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Composable
fun VoxFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoxDarkScheme,
        typography = VoxTypography,
        content = content
    )
}
