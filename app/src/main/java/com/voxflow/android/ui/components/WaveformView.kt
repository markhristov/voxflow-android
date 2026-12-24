package com.voxflow.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.voxflow.android.ui.theme.VoxColors
import kotlinx.coroutines.delay

@Composable
fun WaveformView(
    amplitude: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 36,
    activeColor: Color = VoxColors.Cyan,
    secondaryColor: Color = VoxColors.Violet
) {
    val samples = remember(barCount) {
        mutableStateListOf<Float>().apply {
            repeat(barCount) { add(0.06f) }
        }
    }

    LaunchedEffect(isActive, amplitude) {
        if (isActive) {
            while (true) {
                samples.removeAt(0)
                val target = amplitude.coerceIn(0.05f, 1f)
                samples.add(target)
                delay(42L)
            }
        } else {
            for (i in samples.indices) {
                samples[i] = 0.06f
            }
        }
    }

    Canvas(modifier = modifier) {
        val totalWidth = size.width
        val height = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.52f).coerceAtLeast(3f)
        val brush = Brush.horizontalGradient(listOf(activeColor, secondaryColor))

        for (i in 0 until barCount) {
            val value = samples.getOrElse(i) { 0.06f }
            val barHeight = (value * height * 0.9f).coerceAtLeast(6f)
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            val y = (height - barHeight) / 2f
            drawRoundRect(
                brush = if (isActive) brush else Brush.horizontalGradient(listOf(VoxColors.Outline, VoxColors.Outline)),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
