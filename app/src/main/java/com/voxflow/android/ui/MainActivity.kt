package com.voxflow.android.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.voxflow.android.VoxFlowApplication
import com.voxflow.android.models.ModelCatalog
import com.voxflow.android.overlay.FloatingVoiceOverlayService
import com.voxflow.android.ui.theme.VoxColors
import com.voxflow.android.ui.theme.VoxFlowTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as VoxFlowApplication
        val pipeline = app.pipelineController
        val downloader = app.downloadManager
        val settingsRepo = app.settingsRepository
        val historyRepo = app.historyRepository

        setContent {
            VoxFlowTheme {
                val scope = rememberCoroutineScope()
                val state by pipeline.state.collectAsState()
                val settings by pipeline.settings.collectAsState()
                val installedIds by downloader.installedIds.collectAsState()
                val downloads by downloader.downloads.collectAsState()
                val history by historyRepo.records.collectAsState()
                val llmStatusLabel by pipeline.llmStatusLabel.collectAsState()

                var selectedTab by remember { mutableIntStateOf(0) }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        pipeline.startListening()
                    } else {
                        Toast.makeText(this, "Microphone permission is required for dictation", Toast.LENGTH_SHORT).show()
                    }
                }

                val overlayMicPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (micOk && Settings.canDrawOverlays(this)) {
                        FloatingVoiceOverlayService.start(this)
                    } else {
                        Toast.makeText(this, "Grant mic permission to start floating overlay", Toast.LENGTH_SHORT).show()
                    }
                }

                val importLlmLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        scope.launch {
                            Toast.makeText(this@MainActivity, "Importing model...", Toast.LENGTH_SHORT).show()
                            val res = downloader.importLocalLlm(uri)
                            res.fold(
                                onSuccess = { file ->
                                    settingsRepo.setImportedLlmPath(file.absolutePath)
                                    pipeline.reloadLlmAsync()
                                    Toast.makeText(this@MainActivity, "Imported custom .litertlm model!", Toast.LENGTH_SHORT).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(this@MainActivity, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = VoxColors.Background,
                    bottomBar = {
                        NavigationBar(containerColor = VoxColors.Surface) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VoxColors.Cyan,
                                selectedTextColor = VoxColors.Cyan,
                                unselectedIconColor = VoxColors.TextSecondary,
                                unselectedTextColor = VoxColors.TextSecondary,
                                indicatorColor = VoxColors.Cyan.copy(alpha = 0.14f)
                            )
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Mic, contentDescription = "Dictate") },
                                label = { Text("Dictate") },
                                colors = navColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.CloudDownload, contentDescription = "Models") },
                                label = { Text("Models") },
                                colors = navColors
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "System") },
                                label = { Text("System") },
                                colors = navColors
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        when (selectedTab) {
                            0 -> DictateScreen(
                                state = state,
                                settings = settings,
                                history = history,
                                asrReady = installedIds.contains(settings.activeAsrModelId),
                                asrName = ModelCatalog.findAsr(settings.activeAsrModelId).displayName,
                                llmStatusLabel = llmStatusLabel,
                                onRequestMicAndStart = {
                                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        pipeline.startListening()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onContinueListening = {
                                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                        pipeline.continueListening()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onStop = { pipeline.stopAndRefine() },
                                onModeSelected = { mode ->
                                    if (state.rawFinalText.isNotBlank() && state.stage == com.voxflow.android.domain.PipelineStage.DONE) {
                                        pipeline.reRefineWithMode(mode)
                                    } else {
                                        pipeline.setMode(mode)
                                    }
                                },
                                onLanguageSelected = { lang -> pipeline.setLanguage(lang) },
                                onUpdateRefinedText = { edited -> pipeline.updateRefinedText(edited) },
                                onDeleteRecord = { id -> scope.launch { historyRepo.deleteRecord(id) } },
                                onRunSampleDemo = { pipeline.runSampleDemo() },
                                onClear = { pipeline.clear() },
                                onNavigateToModels = { selectedTab = 1 }
                            )

                            1 -> ModelsScreen(
                                settings = settings,
                                installedIds = installedIds,
                                downloads = downloads,
                                onDownloadAsr = { id ->
                                    val info = ModelCatalog.findAsr(id)
                                    downloader.downloadAsrModel(info) {
                                        scope.launch { settingsRepo.setActiveLanguage(info.language, id) }
                                    }
                                },
                                onSelectAsr = { id ->
                                    val info = ModelCatalog.findAsr(id)
                                    scope.launch { settingsRepo.setActiveLanguage(info.language, id) }
                                },
                                onDeleteAsr = { id -> downloader.deleteAsrModel(ModelCatalog.findAsr(id)) },
                                onDownloadLlm = { id ->
                                    val info = ModelCatalog.findLlm(id) ?: return@ModelsScreen
                                    downloader.downloadLlmModel(info) {
                                        scope.launch {
                                            settingsRepo.setActiveLlmModel(id)
                                            pipeline.reloadLlmAsync()
                                        }
                                    }
                                },
                                onSelectLlm = { id ->
                                    scope.launch {
                                        settingsRepo.setActiveLlmModel(id)
                                        pipeline.reloadLlmAsync()
                                    }
                                },
                                onDeleteLlm = { id ->
                                    ModelCatalog.findLlm(id)?.let { downloader.deleteLlmModel(it) }
                                    pipeline.reloadLlmAsync()
                                },
                                onCancelDownload = { id -> downloader.cancelDownload(id) },
                                onImportLocalLlm = { importLlmLauncher.launch(arrayOf("*/*")) }
                            )

                            2 -> SettingsScreen(
                                settings = settings,
                                onBackendSelected = { backend ->
                                    scope.launch {
                                        settingsRepo.setLlmBackend(backend)
                                        pipeline.reloadLlmAsync()
                                    }
                                },
                                onAutoRefineChanged = { enabled ->
                                    scope.launch { settingsRepo.setAutoRefineOnStop(enabled) }
                                },
                                onShowHudChanged = { show ->
                                    scope.launch { settingsRepo.setShowLatencyHud(show) }
                                },
                                onUpdateGlossary = { terms ->
                                    scope.launch { settingsRepo.setGlossary(terms) }
                                },
                                onStartOverlayRequested = {
                                    val permsNeeded = buildList {
                                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                            add(Manifest.permission.RECORD_AUDIO)
                                        }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    if (permsNeeded.isEmpty()) {
                                        FloatingVoiceOverlayService.start(this@MainActivity)
                                    } else {
                                        overlayMicPermissionLauncher.launch(permsNeeded.toTypedArray())
                                    }
                                },
                                onStopOverlayRequested = {
                                    stopService(Intent(this@MainActivity, FloatingVoiceOverlayService::class.java))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
