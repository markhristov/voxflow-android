package com.voxflow.android.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.voxflow.android.data.UserSettings
import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.models.DownloadState
import com.voxflow.android.models.ModelCatalog
import com.voxflow.android.ui.theme.VoxColors

@Composable
fun ModelsScreen(
    settings: UserSettings,
    installedIds: Set<String>,
    downloads: Map<String, DownloadState>,
    onDownloadAsr: (String) -> Unit,
    onSelectAsr: (String) -> Unit,
    onDeleteAsr: (String) -> Unit,
    onDownloadLlm: (String) -> Unit,
    onSelectLlm: (String) -> Unit,
    onDeleteLlm: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onImportLocalLlm: () -> Unit
) {
    val context = LocalContext.current
    val deviceRamGb = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        String.format("%.1f GB", info.totalMem / (1024.0 * 1024.0 * 1024.0))
    }
    val primaryAbi = remember { Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown" }
    var langFilter by remember { mutableStateOf<DictationLanguage?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Models",
            style = MaterialTheme.typography.headlineMedium,
            color = VoxColors.TextPrimary
        )

        // Device Hardware Summary Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = VoxColors.Surface,
            border = BorderStroke(1.dp, VoxColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = VoxColors.Cyan, modifier = Modifier.size(26.dp))
                Column {
                    Text(
                        text = "${Build.MANUFACTURER} ${Build.MODEL}",
                        style = MaterialTheme.typography.labelLarge,
                        color = VoxColors.TextPrimary
                    )
                    Text(
                        text = "$deviceRamGb RAM  •  $primaryAbi  •  ${settings.llmBackend.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = VoxColors.TextSecondary
                    )
                }
            }
        }

        // Speech Recognition Section + Language Filter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Speech Recognition",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = VoxColors.Cyan
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterPill("All", langFilter == null) { langFilter = null }
                FilterPill("EN", langFilter == DictationLanguage.ENGLISH) { langFilter = DictationLanguage.ENGLISH }
                FilterPill("BG", langFilter == DictationLanguage.BULGARIAN) { langFilter = DictationLanguage.BULGARIAN }
            }
        }

        val visibleAsr = remember(langFilter) {
            if (langFilter == null) ModelCatalog.asrModels
            else ModelCatalog.asrModels.filter { it.language == langFilter }
        }

        visibleAsr.forEach { model ->
            ModelCard(
                title = model.displayName,
                subtitle = model.subtitle,
                badge = model.language.nativeLabel,
                sizeLabel = model.approxSizeLabel,
                recommended = model.recommended,
                installed = installedIds.contains(model.id),
                active = settings.activeAsrModelId == model.id,
                downloadState = downloads[model.id],
                accentColor = VoxColors.Cyan,
                onDownload = { onDownloadAsr(model.id) },
                onSelect = { onSelectAsr(model.id) },
                onDelete = { onDeleteAsr(model.id) },
                onCancel = { onCancelDownload(model.id) }
            )
        }

        Spacer(Modifier.height(4.dp))

        // AI Polish LLM Section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI Polish (Optional LLM)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = VoxColors.Violet
            )
            TextButton(onClick = onImportLocalLlm) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = VoxColors.Violet)
                Spacer(Modifier.size(4.dp))
                Text("Import", color = VoxColors.Violet, style = MaterialTheme.typography.labelMedium)
            }
        }

        if (settings.activeLlmModelId == "imported-local" && settings.importedLlmPath != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = VoxColors.Violet.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, VoxColors.Violet.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoxColors.Violet, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Active custom model: imported_custom.litertlm",
                        style = MaterialTheme.typography.bodySmall,
                        color = VoxColors.TextPrimary
                    )
                }
            }
        }

        ModelCatalog.llmModels.forEach { model ->
            ModelCard(
                title = model.displayName,
                subtitle = model.subtitle,
                badge = "EN+BG",
                sizeLabel = model.approxSizeLabel,
                recommended = model.recommended,
                installed = installedIds.contains(model.id),
                active = settings.activeLlmModelId == model.id,
                downloadState = downloads[model.id],
                accentColor = VoxColors.Violet,
                onDownload = { onDownloadLlm(model.id) },
                onSelect = { onSelectLlm(model.id) },
                onDelete = { onDeleteLlm(model.id) },
                onCancel = { onCancelDownload(model.id) }
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) VoxColors.Cyan.copy(alpha = 0.18f) else VoxColors.Surface,
        border = BorderStroke(1.dp, if (selected) VoxColors.Cyan.copy(alpha = 0.6f) else VoxColors.Outline),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) VoxColors.Cyan else VoxColors.TextMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ModelCard(
    title: String,
    subtitle: String,
    badge: String,
    sizeLabel: String,
    recommended: Boolean,
    installed: Boolean,
    active: Boolean,
    downloadState: DownloadState?,
    accentColor: Color,
    onDownload: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = VoxColors.Surface,
        border = BorderStroke(
            width = if (active && installed) 1.5.dp else 1.dp,
            color = if (active && installed) accentColor.copy(alpha = 0.65f) else VoxColors.Outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = VoxColors.SurfaceHighlight
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = VoxColors.TextPrimary
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = VoxColors.TextSecondary
                    )
                }
                Text(
                    text = sizeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = VoxColors.TextMuted,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (downloadState?.isDownloading == true) {
                LinearProgressIndicator(
                    progress = { downloadState.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = accentColor,
                    trackColor = VoxColors.SurfaceElevated
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${downloadState.statusLabel} (${(downloadState.progress * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = VoxColors.Rose, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                downloadState?.error?.let { err ->
                    Text(
                        text = "Error: $err",
                        style = MaterialTheme.typography.labelSmall,
                        color = VoxColors.Rose
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (installed) {
                        if (active) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = VoxColors.Emerald, modifier = Modifier.size(18.dp))
                                Text("Active", color = VoxColors.Emerald, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSelect,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Use Model", color = accentColor)
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = VoxColors.TextMuted)
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color(0xFF04101A))
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (recommended) "Download • Recommended" else "Download", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
