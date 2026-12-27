package com.voxflow.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxflow.android.data.UserSettings
import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.DiffOp
import com.voxflow.android.domain.PipelineStage
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.domain.TranscriptState
import com.voxflow.android.domain.WordDiff
import com.voxflow.android.ui.components.WaveformView
import com.voxflow.android.ui.theme.VoxColors

@Composable
fun DictateScreen(
    state: TranscriptState,
    settings: UserSettings,
    asrReady: Boolean,
    asrName: String,
    llmStatusLabel: String,
    onRequestMicAndStart: () -> Unit,
    onStop: () -> Unit,
    onModeSelected: (RefinementMode) -> Unit,
    onLanguageSelected: (DictationLanguage) -> Unit,
    onRunSampleDemo: () -> Unit,
    onClear: () -> Unit,
    onNavigateToModels: () -> Unit
) {
    val context = LocalContext.current
    // 0 = Refined, 1 = Diff, 2 = Raw
    var viewTab by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Engine Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "VoxFlow",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = VoxColors.TextPrimary
                )
                Text(
                    text = "100% On-Device • Two-Pass AI Dictation",
                    style = MaterialTheme.typography.labelMedium,
                    color = VoxColors.TextSecondary
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // EN / BG Language Toggle Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = VoxColors.SurfaceElevated,
                    border = BorderStroke(1.dp, VoxColors.Cyan.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable {
                        val next = if (settings.activeLanguage == DictationLanguage.ENGLISH) {
                            DictationLanguage.BULGARIAN
                        } else {
                            DictationLanguage.ENGLISH
                        }
                        onLanguageSelected(next)
                    }
                ) {
                    Text(
                        text = settings.activeLanguage.nativeLabel,
                        color = VoxColors.Cyan,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (asrReady) VoxColors.Emerald.copy(alpha = 0.14f) else VoxColors.Amber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, if (asrReady) VoxColors.Emerald.copy(alpha = 0.45f) else VoxColors.Amber.copy(alpha = 0.5f)),
                    modifier = Modifier.clickable { onNavigateToModels() }
                ) {
                    Text(
                        text = if (asrReady) "Offline Ready" else "Get Models →",
                        color = if (asrReady) VoxColors.Emerald else VoxColors.Amber,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Active engine badge row
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (state.stage) {
                                PipelineStage.LISTENING -> VoxColors.Cyan
                                PipelineStage.REFINING -> VoxColors.Violet
                                PipelineStage.ERROR -> VoxColors.Rose
                                else -> if (asrReady) VoxColors.Emerald else VoxColors.Amber
                            }
                        )
                )
                Text(
                    text = "P1: $asrName  •  P2: $llmStatusLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = VoxColors.TextSecondary,
                    maxLines = 1
                )
            }
        }

        // Refinement Mode Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RefinementMode.entries.forEach { mode ->
                val selected = state.activeMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VoxColors.Violet.copy(alpha = 0.22f),
                        selectedLabelColor = VoxColors.Violet,
                        containerColor = VoxColors.Surface,
                        labelColor = VoxColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = VoxColors.Outline,
                        selectedBorderColor = VoxColors.Violet.copy(alpha = 0.6f)
                    )
                )
            }
        }

        // Main Live Transcript / Refinement Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = VoxColors.Surface,
            border = BorderStroke(
                width = if (state.stage == PipelineStage.LISTENING || state.stage == PipelineStage.REFINING) 1.5.dp else 1.dp,
                color = when (state.stage) {
                    PipelineStage.LISTENING -> VoxColors.Cyan.copy(alpha = 0.65f)
                    PipelineStage.REFINING -> VoxColors.Violet.copy(alpha = 0.65f)
                    else -> VoxColors.Outline
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Card Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stageBadgeText = when (state.stage) {
                        PipelineStage.IDLE -> "Ready"
                        PipelineStage.LOADING_ASR -> "Loading Streaming Model..."
                        PipelineStage.LISTENING -> "Pass 1 • Live Streaming"
                        PipelineStage.REFINING -> "Pass 2 • Refining..."
                        PipelineStage.DONE -> "Refined (${state.activeMode.label})"
                        PipelineStage.ERROR -> "Error"
                    }
                    val stageColor = when (state.stage) {
                        PipelineStage.LISTENING -> VoxColors.Cyan
                        PipelineStage.REFINING -> VoxColors.Violet
                        PipelineStage.DONE -> VoxColors.Emerald
                        PipelineStage.ERROR -> VoxColors.Rose
                        else -> VoxColors.TextSecondary
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (state.stage == PipelineStage.REFINING || state.stage == PipelineStage.LOADING_ASR) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = stageColor
                            )
                        } else if (state.stage == PipelineStage.DONE) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = stageColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = stageBadgeText,
                            style = MaterialTheme.typography.labelLarge,
                            color = stageColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row {
                        val copyText = if (viewTab == 2) state.rawFinalText else state.refinedText.ifBlank { state.liveCombinedText }
                        if (copyText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    copyToClipboard(context, copyText)
                                    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = VoxColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear", tint = VoxColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Segmented Toggle when Done (Refined / Diff / Raw)
                if (state.stage == PipelineStage.DONE && state.rawFinalText.isNotBlank()) {
                    val labels = listOf("Refined", "Diff", "Raw")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        labels.forEachIndexed { index, label ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                                selected = viewTab == index,
                                onClick = { viewTab = index },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }

                // Transcript Content
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                ) {
                    when (state.stage) {
                        PipelineStage.IDLE -> {
                            Column(
                                modifier = Modifier.align(Alignment.CenterStart),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (asrReady) {
                                        "Tap the microphone and speak naturally.\n\nWords appear live in Pass 1 and self-correct as context arrives. Tap Stop to run Pass 2 refinement."
                                    } else {
                                        "Download a Sherpa-ONNX streaming model in the Models tab to enable live mic dictation.\n\nYou can also preview Pass 2 refinement & Diff view right now:"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = VoxColors.TextSecondary,
                                    lineHeight = 24.sp
                                )
                                TextButton(onClick = onRunSampleDemo) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = VoxColors.Cyan)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Try Sample Dictation Demo", color = VoxColors.Cyan)
                                }
                            }
                        }

                        PipelineStage.LOADING_ASR -> {
                            Text(
                                text = "Initializing Sherpa-ONNX streaming engine on-device...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = VoxColors.TextSecondary
                            )
                        }

                        PipelineStage.LISTENING -> {
                            if (state.committedText.isBlank() && state.interimText.isBlank()) {
                                Text(
                                    text = "Listening... speak now",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = VoxColors.Cyan.copy(alpha = 0.7f),
                                    fontStyle = FontStyle.Italic
                                )
                            } else {
                                Text(
                                    text = buildAnnotatedString {
                                        if (state.committedText.isNotBlank()) {
                                            withStyle(SpanStyle(color = VoxColors.TextPrimary)) {
                                                append(state.committedText)
                                            }
                                            if (state.interimText.isNotBlank()) append(" ")
                                        }
                                        if (state.interimText.isNotBlank()) {
                                            withStyle(
                                                SpanStyle(
                                                    color = VoxColors.Cyan,
                                                    fontStyle = FontStyle.Italic
                                                )
                                            ) {
                                                append(state.interimText)
                                            }
                                        }
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    lineHeight = 28.sp
                                )
                            }
                        }

                        PipelineStage.REFINING -> {
                            val preview = state.streamingRefinedPreview
                            Text(
                                text = if (preview.isNotBlank()) preview else state.rawFinalText,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (preview.isNotBlank()) VoxColors.Violet else VoxColors.TextSecondary,
                                lineHeight = 28.sp
                            )
                        }

                        PipelineStage.DONE -> {
                            when (viewTab) {
                                0 -> Text(
                                    text = state.refinedText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = VoxColors.TextPrimary,
                                    lineHeight = 28.sp
                                )

                                1 -> {
                                    val tokens = remember(state.rawFinalText, state.refinedText) {
                                        WordDiff.diff(state.rawFinalText, state.refinedText)
                                    }
                                    Text(
                                        text = buildAnnotatedString {
                                            tokens.forEachIndexed { idx, token ->
                                                if (idx > 0) append(" ")
                                                when (token.op) {
                                                    DiffOp.EQUAL -> withStyle(SpanStyle(color = VoxColors.TextPrimary)) {
                                                        append(token.text)
                                                    }
                                                    DiffOp.DELETE -> withStyle(
                                                        SpanStyle(
                                                            color = VoxColors.Rose,
                                                            textDecoration = TextDecoration.LineThrough,
                                                            background = VoxColors.Rose.copy(alpha = 0.14f)
                                                        )
                                                    ) { append(token.text) }
                                                    DiffOp.INSERT -> withStyle(
                                                        SpanStyle(
                                                            color = VoxColors.Emerald,
                                                            fontWeight = FontWeight.SemiBold,
                                                            background = VoxColors.Emerald.copy(alpha = 0.14f)
                                                        )
                                                    ) { append(token.text) }
                                                }
                                            }
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        lineHeight = 28.sp
                                    )
                                }

                                else -> Text(
                                    text = state.rawFinalText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = VoxColors.TextSecondary,
                                    lineHeight = 26.sp
                                )
                            }
                        }

                        PipelineStage.ERROR -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = state.errorMessage ?: "An unexpected error occurred.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = VoxColors.Rose
                                )
                                if (!asrReady) {
                                    TextButton(onClick = onNavigateToModels) {
                                        Text("Open Models Manager →", color = VoxColors.Cyan)
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Latency HUD
                if (settings.showLatencyHud && (state.metrics.timeToFirstWordMs != null || state.metrics.refinementTotalMs != null)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(VoxColors.SurfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricChip("TTFW", state.metrics.timeToFirstWordMs?.let { "${it}ms" } ?: "—", VoxColors.Cyan)
                        MetricChip("Audio", if (state.metrics.audioDurationMs > 0) String.format("%.1fs", state.metrics.audioDurationMs / 1000f) else "—", VoxColors.TextPrimary)
                        MetricChip("Ref TTFT", state.metrics.refinementTtftMs?.let { "${it}ms" } ?: "—", VoxColors.Violet)
                        MetricChip("Refine", state.metrics.refinementTotalMs?.let { "${it}ms" } ?: "—", VoxColors.Emerald)
                    }
                }
            }
        }

        // Bottom Waveform + Record/Stop Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WaveformView(
                amplitude = state.amplitude,
                isActive = state.stage == PipelineStage.LISTENING,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
            )

            val isListening = state.stage == PipelineStage.LISTENING
            val pulse = rememberInfiniteTransition(label = "micPulse")
            val pulseScale by pulse.animateFloat(
                initialValue = 1f,
                targetValue = if (isListening) 1.14f else 1f,
                animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
                label = "pulseScale"
            )

            Box(contentAlignment = Alignment.Center) {
                if (isListening) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(VoxColors.Rose.copy(alpha = 0.22f))
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (isListening) VoxColors.Rose else VoxColors.Cyan,
                    modifier = Modifier
                        .size(64.dp)
                        .clickable {
                            if (isListening) onStop() else onRequestMicAndStart()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isListening) "Stop" else "Start Dictation",
                            tint = Color(0xFF04101A),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = VoxColors.TextSecondary, fontSize = 10.sp)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("VoxFlow Transcript", text))
}
