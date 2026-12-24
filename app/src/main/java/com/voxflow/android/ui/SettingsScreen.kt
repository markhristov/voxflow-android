package com.voxflow.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voxflow.android.data.UserSettings
import com.voxflow.android.domain.DictationRecord
import com.voxflow.android.domain.LlmBackendPreference
import com.voxflow.android.overlay.FloatingVoiceOverlayService
import com.voxflow.android.ui.theme.VoxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    history: List<DictationRecord>,
    onBackendSelected: (LlmBackendPreference) -> Unit,
    onAutoRefineChanged: (Boolean) -> Unit,
    onShowHudChanged: (Boolean) -> Unit,
    onUpdateGlossary: (List<String>) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onStartOverlayRequested: () -> Unit,
    onStopOverlayRequested: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isImeEnabled by remember { mutableStateOf(checkImeEnabled(context)) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var overlayRunning by remember { mutableStateOf(FloatingVoiceOverlayService.isRunning) }
    var newTerm by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isImeEnabled = checkImeEnabled(context)
                canDrawOverlays = Settings.canDrawOverlays(context)
                overlayRunning = FloatingVoiceOverlayService.isRunning
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "System & Settings",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = VoxColors.TextPrimary
        )

        // System-Wide Voice Keyboard (IME) Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, if (isImeEnabled) VoxColors.Emerald.copy(alpha = 0.5f) else VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, tint = VoxColors.Cyan)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("System-Wide Voice Keyboard", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)
                        Text(
                            text = if (isImeEnabled) "Enabled • Stream live into WhatsApp, Gmail, any app" else "Enable VoxFlow Voice Keyboard in Android settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isImeEnabled) VoxColors.Emerald else VoxColors.TextSecondary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        colors = ButtonDefaults.buttonColors(containerColor = VoxColors.Cyan, contentColor = Color(0xFF04101A))
                    ) {
                        Text(if (isImeEnabled) "Keyboard Settings" else "Enable Keyboard", fontWeight = FontWeight.SemiBold)
                    }
                    if (isImeEnabled) {
                        OutlinedButton(
                            onClick = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showInputMethodPicker()
                            }
                        ) {
                            Text("Switch", color = VoxColors.Cyan)
                        }
                    }
                }
            }
        }

        // Floating Overlay Bubble Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, if (overlayRunning) VoxColors.Violet.copy(alpha = 0.6f) else VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, tint = VoxColors.Violet)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Overlay Bubble", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)
                        Text(
                            text = if (canDrawOverlays) "Draggable dictation pill over any app & keyboard" else "Requires 'Display over other apps' permission",
                            style = MaterialTheme.typography.bodySmall,
                            color = VoxColors.TextSecondary
                        )
                    }
                }
                if (!canDrawOverlays) {
                    Button(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VoxColors.Violet, contentColor = Color(0xFF120B24))
                    ) {
                        Text("Grant Overlay Permission", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (overlayRunning) "Bubble is active" else "Bubble is stopped",
                            color = if (overlayRunning) VoxColors.Violet else VoxColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = overlayRunning,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    onStartOverlayRequested()
                                    overlayRunning = true
                                } else {
                                    onStopOverlayRequested()
                                    overlayRunning = false
                                }
                            }
                        )
                    }
                }
            }
        }

        // Engine Settings Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Inference & Pipeline", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LLM Hardware Backend", style = MaterialTheme.typography.bodySmall, color = VoxColors.TextSecondary)
                    val backends = LlmBackendPreference.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        backends.forEachIndexed { idx, backend ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(idx, backends.size),
                                selected = settings.llmBackend == backend,
                                onClick = { onBackendSelected(backend) },
                                label = { Text(backend.label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-refine on Stop", color = VoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text("Run Pass 2 cleanup automatically after speaking", color = VoxColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoRefineOnStop, onCheckedChange = onAutoRefineChanged)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Latency HUD", color = VoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text("Display TTFW, duration & refinement timings", color = VoxColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.showLatencyHud, onCheckedChange = onShowHudChanged)
                }
            }
        }

        // Custom Glossary Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Custom Glossary / Keyterms", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)
                Text(
                    text = "Injected into Moonshine ASR keyterms & LiteRT-LM refinement prompt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VoxColors.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newTerm,
                        onValueChange = { newTerm = it },
                        placeholder = { Text("Add term (e.g. FastAPI)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val trimmed = newTerm.trim()
                            if (trimmed.isNotEmpty() && settings.customGlossary.none { it.equals(trimmed, ignoreCase = true) }) {
                                onUpdateGlossary(settings.customGlossary + trimmed)
                                newTerm = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add term", tint = VoxColors.Cyan)
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    settings.customGlossary.forEach { term ->
                        InputChip(
                            selected = false,
                            onClick = { onUpdateGlossary(settings.customGlossary - term) },
                            label = { Text(term) },
                            trailingIcon = {
                                Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                }
            }
        }

        // Recent Dictations
        if (history.isNotEmpty()) {
            Text(
                text = "Recent Dictations (${history.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = VoxColors.TextSecondary
            )
            history.take(10).forEach { record ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = VoxColors.Surface,
                    border = BorderStroke(1.dp, VoxColors.Outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = record.refinedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VoxColors.TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${record.mode.label} • ${record.metrics.refinementTotalMs ?: 0}ms refine",
                                style = MaterialTheme.typography.labelSmall,
                                color = VoxColors.TextSecondary
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("VoxFlow", record.refinedText))
                                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp), tint = VoxColors.TextSecondary)
                                }
                                IconButton(
                                    onClick = { onDeleteRecord(record.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp), tint = VoxColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

private fun checkImeEnabled(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    return imm.enabledInputMethodList.any { it.packageName == context.packageName }
}
