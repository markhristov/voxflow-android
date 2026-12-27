package com.voxflow.android.llm

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.LlmBackendPreference
import com.voxflow.android.domain.RefinementMode
import com.voxflow.android.domain.RefinementPrompts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device Pass 2 LLM refinement engine powered by Google AI Edge LiteRT-LM 0.19.0.
 *
 * Designed for Samsung Galaxy S26 Ultra (Snapdragon 8 Elite Gen 5 / Adreno 840 GPU):
 * - Attempts GPU backend when preferred, automatically falling back to CPU if delegate init fails.
 * - Uses ThinkingConfig(enableThinking = false) for low-latency single-pass cleanup.
 * - Creates a fresh Conversation per dictation so earlier utterances never pollute context.
 */
class LiteRtLmRefiner(
    private val context: Context
) : TranscriptRefiner {

    companion object {
        private const val TAG = "LiteRtLmRefiner"
    }

    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var activeBackendName: String = ""
    private var activeModelLabel: String = ""

    override val isLoaded: Boolean
        get() = engine?.isInitialized() == true

    override val engineLabel: String
        get() = if (isLoaded) "$activeModelLabel ($activeBackendName)" else "LiteRT-LM (not loaded)"

    suspend fun loadModel(
        modelFile: File,
        displayName: String,
        preferredBackend: LlmBackendPreference
    ): Result<String> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!modelFile.exists() || modelFile.length() < 1_000_000L) {
                return@withContext Result.failure(IllegalArgumentException("Model file missing or incomplete: ${modelFile.name}"))
            }

            val desiredBackendTag = if (preferredBackend == LlmBackendPreference.GPU) "GPU" else "CPU"
            if (
                engine?.isInitialized() == true &&
                loadedModelPath == modelFile.absolutePath &&
                activeBackendName == desiredBackendTag
            ) {
                return@withContext Result.success(engineLabel)
            }

            releaseInternal()

            runCatching { Engine.setNativeMinLogSeverity(LogSeverity.ERROR) }

            val cacheDir = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }
            val candidates = if (preferredBackend == LlmBackendPreference.GPU) {
                listOf("GPU" to Backend.GPU(), "CPU" to Backend.CPU())
            } else {
                listOf("CPU" to Backend.CPU())
            }

            var lastError: Throwable? = null
            for ((tag, backend) in candidates) {
                try {
                    Log.i(TAG, "Initializing LiteRT-LM '$displayName' on $tag backend...")
                    val config = EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = backend,
                        cacheDir = cacheDir.absolutePath
                    )
                    val newEngine = Engine(config)
                    newEngine.initialize()
                    engine = newEngine
                    loadedModelPath = modelFile.absolutePath
                    activeBackendName = tag
                    activeModelLabel = displayName
                    Log.i(TAG, "LiteRT-LM ready: $engineLabel")
                    return@withContext Result.success(engineLabel)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to init LiteRT-LM on $tag: ${t.message}", t)
                    lastError = t
                }
            }

            Result.failure(lastError ?: IllegalStateException("Failed to initialize LiteRT-LM"))
        }
    }

    override suspend fun refine(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String>,
        language: DictationLanguage,
        onToken: (String) -> Unit
    ): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val activeEngine = engine
                ?: throw IllegalStateException("LiteRT-LM engine is not initialized.")

            val hasCyrillic = rawTranscript.any { it in '\u0400'..'\u04FF' }
            val hasLatin = rawTranscript.any { it in 'A'..'Z' || it in 'a'..'z' }
            val isBilingual = hasCyrillic && hasLatin
            val detectedLang = if (hasCyrillic && !hasLatin) DictationLanguage.BULGARIAN else DictationLanguage.ENGLISH
            val systemPrompt = RefinementPrompts.buildSystemInstruction(mode, glossary, detectedLang, isBilingual)
            val userPrompt = RefinementPrompts.buildUserPrompt(rawTranscript)

            val conversationConfig = ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                samplerConfig = SamplerConfig(
                    topK = 20,
                    topP = 0.9,
                    temperature = 0.15,
                    seed = 42
                ),
                maxOutputToken = 512,
                thinkingConfig = ThinkingConfig(enableThinking = false)
            )

            val buffer = StringBuilder()
            activeEngine.createConversation(conversationConfig).use { conversation ->
                conversation.sendMessageAsync(userPrompt).collect { message ->
                    val chunk = message.toString()
                    if (chunk.isNotEmpty()) {
                        buffer.append(chunk)
                        onToken(RefinementPrompts.stripArtifacts(buffer.toString()))
                    }
                }
            }

            val finalCleaned = RefinementPrompts.stripArtifacts(buffer.toString())
            if (finalCleaned.isBlank()) rawTranscript.trim() else finalCleaned
        }
    }

    override fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
        activeBackendName = ""
        activeModelLabel = ""
    }
}
