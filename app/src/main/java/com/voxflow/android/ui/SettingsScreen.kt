package com.voxflow.android.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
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
import com.voxflow.android.domain.LlmBackendPreference
import com.voxflow.android.overlay.FloatingVoiceOverlayService
import com.voxflow.android.ui.theme.VoxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onBackendSelected: (LlmBackendPreference) -> Unit,
    onAutoRefineChanged: (Boolean) -> Unit,
    onShowHudChanged: (Boolean) -> Unit,
    onUpdateGlossary: (List<String>) -> Unit,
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
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = VoxColors.TextPrimary
        )

        Text(
            text = "System-Wide Dictation",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = VoxColors.Cyan
        )

        // System-Wide Voice Keyboard (IME) Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, if (isImeEnabled) VoxColors.Emerald.copy(alpha = 0.5f) else VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, tint = VoxColors.Cyan)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice Keyboard", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)
                        Text(
                            text = if (isImeEnabled) "Enabled • Dictate live in WhatsApp, Gmail & any app" else "Enable VoxFlow in Android keyboard settings",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isImeEnabled) VoxColors.Emerald else VoxColors.TextSecondary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VoxColors.Cyan, contentColor = Color(0xFF04101A))
                    ) {
                        Text(if (isImeEnabled) "Keyboard Settings" else "Enable Keyboard", fontWeight = FontWeight.SemiBold)
                    }
                    if (isImeEnabled) {
                        OutlinedButton(
                            onClick = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showInputMethodPicker()
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Switch", color = VoxColors.Cyan)
                        }
                    }
                }
            }
        }

        // Floating Overlay Bubble Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, if (overlayRunning) VoxColors.Violet.copy(alpha = 0.6f) else VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Layers, contentDescription = null, tint = VoxColors.Violet)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Overlay Bubble", fontWeight = FontWeight.Bold, color = VoxColors.TextPrimary)
                        Text(
                            text = if (canDrawOverlays) "Draggable mic pill that floats over any keyboard" else "Requires 'Display over other apps' permission",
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
                        shape = RoundedCornerShape(12.dp),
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
                            text = if (overlayRunning) "Bubble is active" else "Bubble is off",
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

        Spacer(Modifier.height(2.dp))
        Text(
            text = "AI Engine",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = VoxColors.Violet
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("LLM Accelerator", style = MaterialTheme.typography.bodySmall, color = VoxColors.TextSecondary)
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
                        Text("Auto-polish on Stop", color = VoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text("Clean fillers & fix self-corrections automatically", color = VoxColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.autoRefineOnStop, onCheckedChange = onAutoRefineChanged)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Timing Metrics", color = VoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text("Display live word & polish latency below transcript", color = VoxColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = settings.showLatencyHud, onCheckedChange = onShowHudChanged)
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = "Custom Vocabulary",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = VoxColors.TextSecondary
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Names, brands, or technical terms preserved during AI polish.",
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
                        shape = RoundedCornerShape(12.dp),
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

        Spacer(Modifier.height(12.dp))
    }
}

private fun checkImeEnabled(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    return imm.enabledInputMethodList.any { it.packageName == context.packageName }
}
