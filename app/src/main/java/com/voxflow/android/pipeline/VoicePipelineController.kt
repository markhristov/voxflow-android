package com.voxflow.android.pipeline

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.voxflow.android.asr.SherpaOnnxStreamingEngine
import com.voxflow.android.audio.AudioCaptureManager
import com.voxflow.android.data.HistoryRepository
import com.voxflow.android.data.SettingsRepository
import com.voxflow.android.data.UserSettings
import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.DictationRecord
import com.voxflow.android.domain.LatencyMetrics
import com.voxflow.android.domain.PipelineStage
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.domain.TranscriptState
import com.voxflow.android.llm.LiteRtLmRefiner
import com.voxflow.android.llm.RuleBasedRefiner
import com.voxflow.android.models.ModelCatalog
import com.voxflow.android.models.ModelDownloadManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Shared application-scoped two-pass voice pipeline controller.
 *
 * Used simultaneously by:
 * 1. Standalone Jetpack Compose App
 * 2. System-Wide Voice Keyboard (VoxFlowImeService)
 * 3. Floating Overlay Bubble (FloatingVoiceOverlayService)
 *
 * Sharing this single instance guarantees ASR & LLM weights are loaded into RAM only once.
 */
class VoicePipelineController(
    private val context: Context,
    val settingsRepository: SettingsRepository,
    val historyRepository: HistoryRepository,
    val downloadManager: ModelDownloadManager
) {
    companion object {
        private const val TAG = "VoicePipeline"
        const val SAMPLE_RAW_DEMO =
            "Um, hey Sarah, so basically I wanted to check if we can meet Tuesday, actually no, Thursday at 3 pm? " +
                "Oh and uh please make sure the fast API endpoint and the jetpack compose UI are ready for the demo, you know."
        const val SAMPLE_RAW_DEMO_BG =
            "Ъъ, здравей Мария, значи исках да питам дали можем да се видим във вторник, всъщност не, в четвъртък в 3 часа, нали? " +
                "Ами и провери дали FastAPI сървърът е готов за демото."
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audioCapture = AudioCaptureManager()
    private val asrEngine = SherpaOnnxStreamingEngine()
    private val llmRefiner = LiteRtLmRefiner(context)
    private val fallbackRefiner = RuleBasedRefiner()

    private val _state = MutableStateFlow(TranscriptState())
    val state: StateFlow<TranscriptState> = _state.asStateFlow()

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _llmStatusLabel = MutableStateFlow("Heuristic Refiner (no LLM downloaded)")
    val llmStatusLabel: StateFlow<String> = _llmStatusLabel.asStateFlow()

    private val _isLlmLoading = MutableStateFlow(false)
    val isLlmLoading: StateFlow<Boolean> = _isLlmLoading.asStateFlow()

    private var streamStartMs: Long = 0L
    private var firstWordRecorded: Boolean = false
    private var activeRefinementJob: Job? = null
    private var preservedPrefix: String = ""
    private var activeLiveUpdateCallback: ((committed: String, interim: String) -> Unit)? = null
    @Volatile
    private var isHotSwapping: Boolean = false

    init {
        scope.launch {
            historyRepository.load()
        }
        scope.launch {
            settingsRepository.settingsFlow.collect { updated ->
                val prev = _settings.value
                _settings.value = updated
                _state.update {
                    it.copy(
                        activeMode = updated.refinementMode,
                        activeLanguage = updated.activeLanguage
                    )
                }
                if (asrEngine.isLoaded && prev.customGlossary != updated.customGlossary) {
                    asrEngine.setKeyterms(updated.customGlossary)
                }
            }
        }
    }

    fun isActiveAsrReady(): Boolean {
        val info = ModelCatalog.findAsr(_settings.value.activeAsrModelId)
        return downloadManager.isAsrInstalled(info)
    }

    fun activeAsrDisplayName(): String =
        ModelCatalog.findAsr(_settings.value.activeAsrModelId).displayName

    fun activeLlmFile(): File? {
        val s = _settings.value
        val imported = s.importedLlmPath
        if (s.activeLlmModelId == "imported-local" && imported != null) {
            return File(imported).takeIf { it.exists() }
        }
        val info = ModelCatalog.findLlm(s.activeLlmModelId) ?: return null
        val file = downloadManager.getLlmFile(info)
        return if (file.exists() && file.length() > 10_000_000L) file else null
    }

    fun activeLlmDisplayName(): String {
        val s = _settings.value
        if (s.activeLlmModelId == "imported-local") return "Custom .litertlm"
        return ModelCatalog.findLlm(s.activeLlmModelId)?.displayName ?: "Heuristic Refiner"
    }

    suspend fun warmupLlmIfAvailable() {
        val file = activeLlmFile()
        if (file == null) {
            _llmStatusLabel.value = "Heuristic Refiner (instant offline)"
            return
        }
        if (llmRefiner.isLoaded) {
            _llmStatusLabel.value = llmRefiner.engineLabel
            return
        }
        _isLlmLoading.value = true
        _llmStatusLabel.value = "Loading ${activeLlmDisplayName()}..."
        val result = llmRefiner.loadModel(
            modelFile = file,
            displayName = activeLlmDisplayName(),
            preferredBackend = _settings.value.llmBackend
        )
        _isLlmLoading.value = false
        result.fold(
            onSuccess = { label -> _llmStatusLabel.value = label },
            onFailure = { err ->
                Log.w(TAG, "LLM load failed, using fallback refiner", err)
                _llmStatusLabel.value = "Heuristic Refiner (LLM failed: ${err.message?.take(40)})"
            }
        )
    }

    fun reloadLlmAsync() {
        scope.launch {
            llmRefiner.release()
            warmupLlmIfAvailable()
        }
    }

    fun setMode(mode: RefinementMode) {
        scope.launch {
            settingsRepository.setRefinementMode(mode)
        }
        _state.update { it.copy(activeMode = mode) }
    }

    fun setLanguage(language: DictationLanguage) {
        val currentAsr = ModelCatalog.findAsr(_settings.value.activeAsrModelId)
        val targetAsr = if (currentAsr.language == language) {
            currentAsr
        } else {
            ModelCatalog.asrModels.firstOrNull {
                it.language == language && downloadManager.isAsrInstalled(it)
            } ?: ModelCatalog.defaultAsrForLanguage(language)
        }

        if (_state.value.stage == PipelineStage.LISTENING && currentAsr.id != targetAsr.id) {
            hotSwapLanguageWhileListening(language, targetAsr)
            return
        }

        scope.launch {
            settingsRepository.setActiveLanguage(language, targetAsr.id)
        }
        _state.update { it.copy(activeLanguage = language) }
    }

    private fun hotSwapLanguageWhileListening(
        language: DictationLanguage,
        targetAsr: com.voxflow.android.models.AsrModelInfo
    ) {
        if (isHotSwapping) return
        if (!downloadManager.isAsrInstalled(targetAsr)) {
            // Keep current recording running, just notify user via errorMessage hint without stopping
            _state.update {
                it.copy(errorMessage = "Download ${targetAsr.displayName} in Models to switch to ${language.nativeLabel}")
            }
            return
        }

        isHotSwapping = true
        scope.launch {
            try {
                // 1. Pause mic & flush current language segment, preserving all spoken text
                audioCapture.stop()
                delay(120)
                val flushedSegment = asrEngine.stopStream()
                val combinedSoFar = listOf(preservedPrefix.trim(), flushedSegment.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .ifBlank { _state.value.liveCombinedText }
                preservedPrefix = combinedSoFar

                settingsRepository.setActiveLanguage(language, targetAsr.id)
                _state.update {
                    it.copy(
                        activeLanguage = language,
                        committedText = preservedPrefix,
                        interimText = "",
                        errorMessage = null,
                        metrics = it.metrics.copy(asrEngineName = targetAsr.displayName)
                    )
                }

                // 2. Load the new language's streaming model & resume mic into the same transcript
                val modelDir = downloadManager.getAsrDirectory(targetAsr)
                asrEngine.loadModel(modelDir, 0, targetAsr.displayName)
                asrEngine.setKeyterms(_settings.value.customGlossary)

                startAsrAndAudio(activeLiveUpdateCallback)
            } catch (e: Throwable) {
                Log.e(TAG, "Language hot-swap failed", e)
                _state.update {
                    it.copy(
                        stage = PipelineStage.ERROR,
                        errorMessage = "Failed to switch to ${language.label}: ${e.message}",
                        amplitude = 0f
                    )
                }
            } finally {
                isHotSwapping = false
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_settings.value.activeLanguage == DictationLanguage.ENGLISH) {
            DictationLanguage.BULGARIAN
        } else {
            DictationLanguage.ENGLISH
        }
        setLanguage(next)
    }

    fun toggleShowRaw() {
        _state.update { it.copy(showingRaw = !it.showingRaw) }
    }

    fun updateRefinedText(edited: String) {
        _state.update { cur ->
            if (cur.stage == PipelineStage.DONE) cur.copy(refinedText = edited) else cur
        }
    }

    fun clear() {
        activeRefinementJob?.cancel()
        audioCapture.stop()
        if (_state.value.stage == PipelineStage.LISTENING) {
            asrEngine.stopStream()
        }
        preservedPrefix = ""
        activeLiveUpdateCallback = null
        _state.value = TranscriptState(
            activeMode = _settings.value.refinementMode,
            activeLanguage = _settings.value.activeLanguage
        )
    }

    fun continueListening(
        onLiveUpdate: ((committed: String, interim: String) -> Unit)? = null
    ) {
        val existing = _state.value.refinedText.ifBlank { _state.value.rawFinalText }.trim()
        startListeningInternal(initialPrefix = existing, onLiveUpdate = onLiveUpdate)
    }

    fun startListening(
        onLiveUpdate: ((committed: String, interim: String) -> Unit)? = null
    ) {
        startListeningInternal(initialPrefix = "", onLiveUpdate = onLiveUpdate)
    }

    private fun startListeningInternal(
        initialPrefix: String,
        onLiveUpdate: ((committed: String, interim: String) -> Unit)?
    ) {
        val currentStage = _state.value.stage
        if (currentStage == PipelineStage.LISTENING || currentStage == PipelineStage.LOADING_ASR) {
            return
        }
        activeRefinementJob?.cancel()
        activeLiveUpdateCallback = onLiveUpdate
        preservedPrefix = initialPrefix.trim()

        val asrInfo = ModelCatalog.findAsr(_settings.value.activeAsrModelId)
        if (!downloadManager.isAsrInstalled(asrInfo)) {
            _state.value = TranscriptState(
                stage = PipelineStage.ERROR,
                errorMessage = "Download ${asrInfo.displayName} in the Models tab to start live dictation.",
                activeMode = _settings.value.refinementMode,
                activeLanguage = _settings.value.activeLanguage
            )
            return
        }

        _state.value = TranscriptState(
            stage = PipelineStage.LOADING_ASR,
            committedText = preservedPrefix,
            activeMode = _settings.value.refinementMode,
            activeLanguage = _settings.value.activeLanguage,
            metrics = LatencyMetrics(asrEngineName = asrInfo.displayName)
        )

        scope.launch {
            try {
                val modelDir = downloadManager.getAsrDirectory(asrInfo)
                asrEngine.loadModel(modelDir, 0, asrInfo.displayName)
                asrEngine.setKeyterms(_settings.value.customGlossary)

                streamStartMs = SystemClock.elapsedRealtime()
                firstWordRecorded = false

                _state.update {
                    it.copy(
                        stage = PipelineStage.LISTENING,
                        committedText = preservedPrefix,
                        interimText = "",
                        errorMessage = null,
                        metrics = LatencyMetrics(asrEngineName = asrInfo.displayName)
                    )
                }

                startAsrAndAudio(onLiveUpdate)

                // Warm up LLM asynchronously while the user is speaking!
                if (_settings.value.autoRefineOnStop && !llmRefiner.isLoaded && activeLlmFile() != null) {
                    launch { warmupLlmIfAvailable() }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to start listening", e)
                _state.value = TranscriptState(
                    stage = PipelineStage.ERROR,
                    errorMessage = "Could not start ASR: ${e.message}",
                    activeMode = _settings.value.refinementMode,
                    activeLanguage = _settings.value.activeLanguage
                )
            }
        }
    }

    private fun startAsrAndAudio(
        onLiveUpdate: ((committed: String, interim: String) -> Unit)?
    ) {
        asrEngine.startStream(
            onTranscript = { committed, interim ->
                val fullCommitted = listOf(preservedPrefix, committed.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                val hasWords = fullCommitted.isNotBlank() || interim.isNotBlank()
                val ttfw = if (hasWords && !firstWordRecorded) {
                    firstWordRecorded = true
                    SystemClock.elapsedRealtime() - streamStartMs
                } else {
                    _state.value.metrics.timeToFirstWordMs
                }
                _state.update { cur ->
                    if (cur.stage != PipelineStage.LISTENING) cur
                    else cur.copy(
                        committedText = fullCommitted,
                        interimText = interim,
                        metrics = cur.metrics.copy(timeToFirstWordMs = ttfw)
                    )
                }
                onLiveUpdate?.invoke(fullCommitted, interim)
            },
            onError = { msg ->
                _state.update {
                    it.copy(stage = PipelineStage.ERROR, errorMessage = msg, amplitude = 0f)
                }
                audioCapture.stop()
            }
        )

        audioCapture.start(
            scope = scope,
            onAudioChunk = { samples, sampleRate ->
                asrEngine.feedAudio(samples, sampleRate)
            },
            onAmplitude = { amp ->
                _state.update { cur ->
                    if (cur.stage == PipelineStage.LISTENING) cur.copy(amplitude = amp) else cur
                }
            },
            onError = { msg ->
                _state.update {
                    it.copy(stage = PipelineStage.ERROR, errorMessage = msg, amplitude = 0f)
                }
            }
        )
    }

    fun stopAndRefine(
        onComplete: ((raw: String, refined: String) -> Unit)? = null
    ) {
        if (_state.value.stage != PipelineStage.LISTENING) return

        val audioDurationMs = (SystemClock.elapsedRealtime() - streamStartMs).coerceAtLeast(0L)
        audioCapture.stop()

        activeRefinementJob?.cancel()
        activeRefinementJob = scope.launch {
            // Brief flush so Sherpa-ONNX finishes decoding the trailing 180 ms
            delay(180)
            val fallbackCombined = _state.value.liveCombinedText
            val tail = asrEngine.stopStream().trim()
            val stoppedRaw = listOf(preservedPrefix, tail)
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .ifBlank { fallbackCombined }
            preservedPrefix = ""
            activeLiveUpdateCallback = null

            if (stoppedRaw.isBlank()) {
                _state.value = TranscriptState(
                    stage = PipelineStage.IDLE,
                    activeMode = _settings.value.refinementMode
                )
                onComplete?.invoke("", "")
                return@launch
            }

            if (!_settings.value.autoRefineOnStop) {
                val metrics = _state.value.metrics.copy(
                    audioDurationMs = audioDurationMs,
                    refinerEngineName = "Bypassed (Raw)"
                )
                _state.value = _state.value.copy(
                    stage = PipelineStage.DONE,
                    rawFinalText = stoppedRaw,
                    refinedText = stoppedRaw,
                    amplitude = 0f,
                    showingRaw = false,
                    metrics = metrics
                )
                onComplete?.invoke(stoppedRaw, stoppedRaw)
                return@launch
            }

            runRefinement(
                rawText = stoppedRaw,
                mode = _settings.value.refinementMode,
                audioDurationMs = audioDurationMs,
                onComplete = onComplete
            )
        }
    }

    fun reRefineWithMode(mode: RefinementMode) {
        setMode(mode)
        val raw = _state.value.rawFinalText
        if (raw.isBlank()) return
        activeRefinementJob?.cancel()
        activeRefinementJob = scope.launch {
            runRefinement(
                rawText = raw,
                mode = mode,
                audioDurationMs = _state.value.metrics.audioDurationMs,
                onComplete = null
            )
        }
    }

    fun runSampleDemo() {
        activeRefinementJob?.cancel()
        audioCapture.stop()
        val lang = _settings.value.activeLanguage
        val sample = if (lang == DictationLanguage.BULGARIAN) SAMPLE_RAW_DEMO_BG else SAMPLE_RAW_DEMO
        activeRefinementJob = scope.launch {
            _state.value = TranscriptState(
                stage = PipelineStage.REFINING,
                rawFinalText = sample,
                activeMode = _settings.value.refinementMode,
                activeLanguage = lang,
                metrics = LatencyMetrics(
                    timeToFirstWordMs = 185L,
                    audioDurationMs = 9_400L,
                    asrEngineName = "Sample (${lang.nativeLabel})"
                )
            )
            runRefinement(
                rawText = sample,
                mode = _settings.value.refinementMode,
                audioDurationMs = 9_400L,
                onComplete = null
            )
        }
    }

    private suspend fun runRefinement(
        rawText: String,
        mode: RefinementMode,
        audioDurationMs: Long,
        onComplete: ((raw: String, refined: String) -> Unit)?
    ) {
        _state.update {
            it.copy(
                stage = PipelineStage.REFINING,
                rawFinalText = rawText,
                streamingRefinedPreview = "",
                amplitude = 0f,
                showingRaw = false,
                errorMessage = null
            )
        }

        val startRefineMs = SystemClock.elapsedRealtime()
        var refineTtftMs: Long? = null
        var refinerName: String
        val activeLang = _settings.value.activeLanguage

        val refined = if (llmRefiner.isLoaded || activeLlmFile() != null) {
            if (!llmRefiner.isLoaded) {
                warmupLlmIfAvailable()
            }
            if (llmRefiner.isLoaded) {
                refinerName = llmRefiner.engineLabel
                try {
                    llmRefiner.refine(
                        rawTranscript = rawText,
                        mode = mode,
                        glossary = _settings.value.customGlossary,
                        language = activeLang
                    ) { partial ->
                        if (refineTtftMs == null && partial.isNotBlank()) {
                            refineTtftMs = SystemClock.elapsedRealtime() - startRefineMs
                        }
                        _state.update { it.copy(streamingRefinedPreview = partial) }
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "LiteRT-LM refinement failed, falling back to heuristic", e)
                    refinerName = "${fallbackRefiner.engineLabel} (fallback)"
                    fallbackRefiner.refine(rawText, mode, _settings.value.customGlossary, activeLang)
                }
            } else {
                refinerName = fallbackRefiner.engineLabel
                fallbackRefiner.refine(rawText, mode, _settings.value.customGlossary, activeLang)
            }
        } else {
            refinerName = fallbackRefiner.engineLabel
            fallbackRefiner.refine(rawText, mode, _settings.value.customGlossary, activeLang)
        }

        val totalRefineMs = (SystemClock.elapsedRealtime() - startRefineMs).coerceAtLeast(1L)
        val finalMetrics = _state.value.metrics.copy(
            audioDurationMs = audioDurationMs,
            refinementTtftMs = refineTtftMs ?: totalRefineMs,
            refinementTotalMs = totalRefineMs,
            refinerEngineName = refinerName
        )

        _state.update {
            it.copy(
                stage = PipelineStage.DONE,
                rawFinalText = rawText,
                refinedText = refined,
                streamingRefinedPreview = "",
                showingRaw = false,
                metrics = finalMetrics
            )
        }

        historyRepository.addRecord(
            DictationRecord(
                id = UUID.randomUUID().toString(),
                timestampMs = System.currentTimeMillis(),
                rawText = rawText,
                refinedText = refined,
                mode = mode,
                metrics = finalMetrics
            )
        )

        onComplete?.invoke(rawText, refined)
    }

    fun release() {
        audioCapture.stop()
        asrEngine.release()
        llmRefiner.release()
    }
}
