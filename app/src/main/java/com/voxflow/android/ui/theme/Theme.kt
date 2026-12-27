package com.voxflow.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object VoxColors {
    val Background = Color(0xFF090C12)
    val Surface = Color(0xFF111622)
    val SurfaceElevated = Color(0xFF182032)
    val SurfaceHighlight = Color(0xFF212B42)
    val Outline = Color(0xFF232E45)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val Cyan = Color(0xFF38BDF8)
    val CyanGlow = Color(0xFF0EA5E9)
    val Violet = Color(0xFFA78BFA)
    val Emerald = Color(0xFF10B981)
    val Rose = Color(0xFFF43F5E)
    val Amber = Color(0xFFF59E0B)
}

private val VoxDarkScheme = darkColorScheme(
    primary = VoxColors.Cyan,
    onPrimary = Color(0xFF03131F),
    secondary = VoxColors.Violet,
    onSecondary = Color(0xFF130B29),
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
