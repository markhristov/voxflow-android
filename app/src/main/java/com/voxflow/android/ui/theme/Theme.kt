package com.voxflow.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object VoxColors {
    val Background = Color(0xFF0B0F17)
    val Surface = Color(0xFF131926)
    val SurfaceElevated = Color(0xFF1B2335)
    val Outline = Color(0xFF28334A)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFFA78BFA)
    val Emerald = Color(0xFF34D399)
    val Rose = Color(0xFFFB7185)
    val Amber = Color(0xFFFBBF24)
}

private val VoxDarkScheme = darkColorScheme(
    primary = VoxColors.Cyan,
    onPrimary = Color(0xFF04101A),
    secondary = VoxColors.Violet,
    onSecondary = Color(0xFF120B24),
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

@Composable
fun VoxFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoxDarkScheme,
        content = content
    )
}
