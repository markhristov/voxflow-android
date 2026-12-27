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
import kotlin.math.PI
import kotlin.math.sin

/**
 * Symmetrical studio-style audio visualizer with center-weighted envelope.
 */
@Composable
fun WaveformView(
    amplitude: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    barCount: Int = 41,
    activeColor: Color = VoxColors.Cyan,
    secondaryColor: Color = VoxColors.Violet
) {
    val samples = remember(barCount) {
        mutableStateListOf<Float>().apply {
            repeat(barCount) { add(0.08f) }
        }
    }

    LaunchedEffect(isActive, amplitude) {
        if (isActive) {
            var tick = 0
            while (true) {
                tick++
                // Shift outward from center for an organic radiating wave
                val center = barCount / 2
                for (i in 0 until center) {
                    samples[i] = samples[i + 1]
                }
                for (i in barCount - 1 downTo center + 1) {
                    samples[i] = samples[i - 1]
                }
                val subtleRipple = (0.04f * sin(tick * 0.55f)).toFloat()
                samples[center] = (amplitude + subtleRipple).coerceIn(0.08f, 1f)
                delay(38L)
            }
        } else {
            for (i in samples.indices) {
                samples[i] = 0.08f
            }
        }
    }

    Canvas(modifier = modifier) {
        val totalWidth = size.width
        val height = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.48f).coerceIn(3f, 7f)
        val activeBrush = Brush.horizontalGradient(
            listOf(secondaryColor.copy(alpha = 0.7f), activeColor, secondaryColor.copy(alpha = 0.7f))
        )
        val idleBrush = Brush.horizontalGradient(
            listOf(VoxColors.Outline.copy(alpha = 0.4f), VoxColors.Outline, VoxColors.Outline.copy(alpha = 0.4f))
        )

        for (i in 0 until barCount) {
            // Smooth Hann window envelope so edges taper gracefully
            val normPos = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = (0.28 + 0.72 * sin(PI * normPos)).toFloat()
            val value = samples.getOrElse(i) { 0.08f } * envelope
            val barHeight = (value * height * 0.92f).coerceAtLeast(5f)
            val x = i * slotWidth + (slotWidth - barWidth) / 2f
            val y = (height - barHeight) / 2f
            drawRoundRect(
                brush = if (isActive) activeBrush else idleBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
