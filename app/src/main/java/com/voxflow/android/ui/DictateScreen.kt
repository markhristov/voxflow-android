package com.voxflow.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.voxflow.android.domain.DictationRecord
import com.voxflow.android.domain.DiffOp
import com.voxflow.android.domain.PipelineStage
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.domain.TranscriptState
import com.voxflow.android.domain.WordDiff
import com.voxflow.android.ui.components.WaveformView
import com.voxflow.android.ui.theme.VoxColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictateScreen(
    state: TranscriptState,
    settings: UserSettings,
    history: List<DictationRecord>,
    asrReady: Boolean,
    asrName: String,
    llmStatusLabel: String,
    onRequestMicAndStart: () -> Unit,
    onContinueListening: () -> Unit,
    onStop: () -> Unit,
    onModeSelected: (RefinementMode) -> Unit,
    onLanguageSelected: (DictationLanguage) -> Unit,
    onUpdateRefinedText: (String) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onRunSampleDemo: () -> Unit,
    onClear: () -> Unit,
    onNavigateToModels: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    // 0 = Refined, 1 = Diff, 2 = Raw
    var viewTab by remember { mutableIntStateOf(0) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var justCopied by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    val isListening = state.stage == PipelineStage.LISTENING
    val isRefining = state.stage == PipelineStage.REFINING
    val isLoading = state.stage == PipelineStage.LOADING_ASR

    // Live recording timer
    LaunchedEffect(isListening) {
        if (isListening) {
            elapsedSec = 0L
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    // Reset copied checkmark feedback after 1.6s
    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1600L)
            justCopied = false
        }
    }

    // Auto-scroll transcript to bottom as live words stream in
    LaunchedEffect(state.committedText, state.interimText, state.streamingRefinedPreview) {
        if (isListening || isRefining) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Clean Consumer Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clickable { onNavigateToModels() }
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isListening -> VoxColors.Rose
                                isRefining -> VoxColors.Violet
                                asrReady -> VoxColors.Emerald
                                else -> VoxColors.Amber
                            }
                        )
                )
                Text(
                    text = "VoxFlow",
                    style = MaterialTheme.typography.headlineMedium,
                    color = VoxColors.TextPrimary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Segmented EN | BG Language Switcher
                LanguageSegmentedPill(
                    active = settings.activeLanguage,
                    onSelect = { lang ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLanguageSelected(lang)
                    }
                )

                // History Sheet Button
                Surface(
                    shape = CircleShape,
                    color = VoxColors.Surface,
                    border = BorderStroke(1.dp, VoxColors.Outline),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { showHistorySheet = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "History",
                            tint = if (history.isNotEmpty()) VoxColors.TextPrimary else VoxColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Missing ASR Model Banner (only shown when needed!)
        AnimatedVisibility(visible = !asrReady && state.stage == PipelineStage.IDLE) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VoxColors.Amber.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, VoxColors.Amber.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToModels() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) {
                            "Изтегли българския модел (68 MB) за офлайн диктовка"
                        } else {
                            "Download ${asrName} to enable offline voice"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = VoxColors.Amber,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Models →",
                        style = MaterialTheme.typography.labelMedium,
                        color = VoxColors.Amber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. Main Editorial Transcript Canvas
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = VoxColors.Surface,
            border = BorderStroke(
                width = if (isListening || isRefining) 1.5.dp else 1.dp,
                color = when {
                    isListening -> VoxColors.Cyan.copy(alpha = 0.55f)
                    isRefining -> VoxColors.Violet.copy(alpha = 0.6f)
                    state.stage == PipelineStage.ERROR -> VoxColors.Rose.copy(alpha = 0.5f)
                    else -> VoxColors.Outline
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Status / View Switcher Header inside card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (state.stage) {
                        PipelineStage.LISTENING -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(VoxColors.Rose)
                                )
                                Text(
                                    text = formatTimer(elapsedSec),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = VoxColors.TextPrimary
                                )
                                Text(
                                    text = "• Live (${state.activeLanguage.nativeLabel})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VoxColors.Cyan
                                )
                            }
                        }

                        PipelineStage.REFINING, PipelineStage.LOADING_ASR -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = if (isRefining) VoxColors.Violet else VoxColors.Cyan
                                )
                                Text(
                                    text = if (isRefining) "Polishing..." else "Warming up...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isRefining) VoxColors.Violet else VoxColors.Cyan
                                )
                            }
                        }

                        PipelineStage.DONE -> {
                            // Sleek Compact Pill Tabs: Refined / Diff / Raw
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(VoxColors.SurfaceElevated)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf("Refined", "Diff", "Raw").forEachIndexed { idx, label ->
                                    val selected = viewTab == idx
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (selected) VoxColors.SurfaceHighlight else Color.Transparent)
                                            .clickable { viewTab = idx }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) VoxColors.TextPrimary else VoxColors.TextMuted,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        PipelineStage.ERROR -> {
                            Text(
                                text = "Could not transcribe",
                                style = MaterialTheme.typography.labelLarge,
                                color = VoxColors.Rose
                            )
                        }

                        PipelineStage.IDLE -> {
                            Text(
                                text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) "Български • Офлайн" else "English • Offline",
                                style = MaterialTheme.typography.labelMedium,
                                color = VoxColors.TextMuted
                            )
                        }
                    }

                    // Quick Clear button when there's content
                    if (state.stage == PipelineStage.DONE || state.stage == PipelineStage.ERROR) {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Clear",
                                tint = VoxColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                    // Live language-switch hint if the other language's model isn't downloaded yet
                    AnimatedVisibility(visible = isListening && state.errorMessage != null) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = VoxColors.Amber
                        )
                    }

                    // Transcript Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                ) {
                    when (state.stage) {
                        PipelineStage.IDLE -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) {
                                        "Натисни микрофона и говори"
                                    } else {
                                        "Tap the mic and start speaking"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = VoxColors.TextSecondary
                                )
                                Text(
                                    text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) {
                                        "Думите се изписват на живо и се изчистват при стоп."
                                    } else {
                                        "Words stream live and polish cleanly when you stop."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VoxColors.TextMuted
                                )
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = VoxColors.SurfaceElevated,
                                    border = BorderStroke(1.dp, VoxColors.Outline),
                                    modifier = Modifier.clickable { onRunSampleDemo() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = VoxColors.Cyan, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) "Тест с пример" else "Try sample",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = VoxColors.Cyan
                                        )
                                    }
                                }
                            }
                        }

                        PipelineStage.LOADING_ASR -> {
                            Text(
                                text = "Preparing speech engine...",
                                style = MaterialTheme.typography.titleMedium,
                                color = VoxColors.TextMuted
                            )
                        }

                        PipelineStage.LISTENING -> {
                            if (state.committedText.isBlank() && state.interimText.isBlank()) {
                                Text(
                                    text = if (settings.activeLanguage == DictationLanguage.BULGARIAN) "Слушам..." else "Listening...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = VoxColors.Cyan.copy(alpha = 0.75f),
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
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        PipelineStage.REFINING -> {
                            val preview = state.streamingRefinedPreview
                            Text(
                                text = if (preview.isNotBlank()) preview else state.rawFinalText,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (preview.isNotBlank()) VoxColors.Violet else VoxColors.TextSecondary
                            )
                        }

                        PipelineStage.DONE -> {
                            when (viewTab) {
                                // Inline-Editable Refined Transcript!
                                0 -> BasicTextField(
                                    value = state.refinedText,
                                    onValueChange = onUpdateRefinedText,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = VoxColors.TextPrimary
                                    ),
                                    cursorBrush = SolidColor(VoxColors.Cyan),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Word-level Before / After Diff View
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
                                                            background = VoxColors.Rose.copy(alpha = 0.15f)
                                                        )
                                                    ) { append(token.text) }
                                                    DiffOp.INSERT -> withStyle(
                                                        SpanStyle(
                                                            color = VoxColors.Emerald,
                                                            fontWeight = FontWeight.SemiBold,
                                                            background = VoxColors.Emerald.copy(alpha = 0.15f)
                                                        )
                                                    ) { append(token.text) }
                                                }
                                            }
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }

                                else -> Text(
                                    text = state.rawFinalText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = VoxColors.TextSecondary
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
                                        Text("Open Models →", color = VoxColors.Cyan)
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Copy & Share Action Row when Done
                AnimatedVisibility(
                    visible = state.stage == PipelineStage.DONE && state.refinedText.isNotBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val activeText = if (viewTab == 2) state.rawFinalText else state.refinedText
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (justCopied) VoxColors.Emerald.copy(alpha = 0.18f) else VoxColors.SurfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (justCopied) VoxColors.Emerald.copy(alpha = 0.5f) else VoxColors.Outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        copyToClipboard(context, activeText)
                                        justCopied = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (justCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        tint = if (justCopied) VoxColors.Emerald else VoxColors.TextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (justCopied) "Copied" else "Copy",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (justCopied) VoxColors.Emerald else VoxColors.TextPrimary
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = VoxColors.SurfaceElevated,
                                border = BorderStroke(1.dp, VoxColors.Outline),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        shareText(context, activeText)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = null,
                                        tint = VoxColors.Cyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Share",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = VoxColors.Cyan
                                    )
                                }
                            }
                        }

                        // Subtle compact telemetry footer
                        if (settings.showLatencyHud && state.metrics.refinementTotalMs != null) {
                            val parts = buildList {
                                state.metrics.timeToFirstWordMs?.let { add("${it}ms live") }
                                state.metrics.refinementTotalMs?.let { add("${it}ms polish") }
                                add(llmStatusLabel.substringBefore(" ("))
                            }
                            Text(
                                text = parts.joinToString("  •  "),
                                style = MaterialTheme.typography.labelSmall,
                                color = VoxColors.TextMuted,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }
        }

        // 3. Bottom Thumb-Zone Studio Dock
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Style Selector Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                RefinementMode.entries.forEach { mode ->
                    val selected = state.activeMode == mode
                    StylePill(
                        label = mode.label,
                        icon = modeIcon(mode),
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onModeSelected(mode)
                        }
                    )
                }
            }

            // Symmetrical Live Waveform
            WaveformView(
                amplitude = state.amplitude,
                isActive = isListening,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
            )

            // Centered Hero Shape-Morphing Record/Stop Control
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                contentAlignment = Alignment.Center
            ) {
                // Left Cancel button while listening
                androidx.compose.animation.AnimatedVisibility(
                    visible = isListening,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = VoxColors.SurfaceElevated,
                        border = BorderStroke(1.dp, VoxColors.Outline),
                        modifier = Modifier
                            .size(46.dp)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClear()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = VoxColors.TextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                HeroRecordButton(
                    isListening = isListening,
                    isBusy = isLoading || isRefining,
                    amplitude = state.amplitude,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isListening) onStop() else onRequestMicAndStart()
                    }
                )

                // Right "+ Continue" button when Done so user can switch EN/BG and append to the same transcript
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.stage == PipelineStage.DONE && state.refinedText.isNotBlank(),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = VoxColors.SurfaceElevated,
                        border = BorderStroke(1.dp, VoxColors.Cyan.copy(alpha = 0.45f)),
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onContinueListening()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Continue", tint = VoxColors.Cyan, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Append",
                                style = MaterialTheme.typography.labelMedium,
                                color = VoxColors.Cyan,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    // Recent Dictations Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = VoxColors.Surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Recent Notes",
                    style = MaterialTheme.typography.titleLarge,
                    color = VoxColors.TextPrimary
                )
                if (history.isEmpty()) {
                    Text(
                        text = "Your recent dictations will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VoxColors.TextMuted,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.height(360.dp)
                    ) {
                        items(history, key = { it.id }) { record ->
                            HistoryItemCard(
                                record = record,
                                onCopy = {
                                    copyToClipboard(context, record.refinedText)
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                },
                                onShare = { shareText(context, record.refinedText) },
                                onDelete = { onDeleteRecord(record.id) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun HeroRecordButton(
    isListening: Boolean,
    isBusy: Boolean,
    amplitude: Float,
    onClick: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "heroPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isListening) 1.24f else 1.0f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "ringScale"
    )
    val outerCorner by animateDpAsState(
        targetValue = if (isListening) 24.dp else 36.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "outerCorner"
    )
    val buttonColor by animateColorAsState(
        targetValue = when {
            isListening -> VoxColors.Rose
            isBusy -> VoxColors.Violet
            else -> VoxColors.Cyan
        },
        label = "buttonColor"
    )
    val voiceHaloScale = if (isListening) (1.08f + amplitude * 0.25f) else 1.0f

    Box(contentAlignment = Alignment.Center) {
        if (isListening) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .scale(ringScale * voiceHaloScale)
                    .clip(CircleShape)
                    .background(VoxColors.Rose.copy(alpha = 0.18f))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(VoxColors.Cyan.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
            )
        }

        Surface(
            shape = RoundedCornerShape(outerCorner),
            color = buttonColor,
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(68.dp)
                .clickable(enabled = !isBusy) { onClick() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    isBusy -> CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = Color(0xFF04101A)
                    )
                    isListening -> Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                    )
                    else -> Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Start Dictation",
                        tint = Color(0xFF03131F),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageSegmentedPill(
    active: DictationLanguage,
    onSelect: (DictationLanguage) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(VoxColors.Surface)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        DictationLanguage.entries.forEach { lang ->
            val selected = lang == active
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) VoxColors.Cyan.copy(alpha = 0.2f) else Color.Transparent)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = lang.nativeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) VoxColors.Cyan else VoxColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun StylePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) VoxColors.Violet.copy(alpha = 0.2f) else VoxColors.Surface,
        border = BorderStroke(
            1.dp,
            if (selected) VoxColors.Violet.copy(alpha = 0.65f) else VoxColors.Outline
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) VoxColors.Violet else VoxColors.TextMuted,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) VoxColors.Violet else VoxColors.TextSecondary
            )
        }
    }
}

@Composable
private fun HistoryItemCard(
    record: DictationRecord,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val timeLabel = remember(record.timestampMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(record.timestampMs))
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VoxColors.SurfaceElevated,
        border = BorderStroke(1.dp, VoxColors.Outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = record.refinedText,
                style = MaterialTheme.typography.bodyLarge,
                color = VoxColors.TextPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$timeLabel  •  ${record.mode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VoxColors.TextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp), tint = VoxColors.TextSecondary)
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(16.dp), tint = VoxColors.Cyan)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = VoxColors.TextMuted)
                    }
                }
            }
        }
    }
}

private fun modeIcon(mode: RefinementMode): ImageVector = when (mode) {
    RefinementMode.CLEAN -> Icons.Default.AutoAwesome
    RefinementMode.PROFESSIONAL -> Icons.Default.WorkOutline
    RefinementMode.BULLETS -> Icons.Default.FormatListBulleted
    RefinementMode.DEVELOPER -> Icons.Default.Code
}

private fun formatTimer(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("VoxFlow Transcript", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share dictation"))
}
