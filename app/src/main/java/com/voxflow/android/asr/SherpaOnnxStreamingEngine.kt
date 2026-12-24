package com.voxflow.android.asr

import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real-time 100% on-device streaming ASR powered by Sherpa-ONNX 2.0.4 (ONNX Runtime 1.28.2).
 *
 * Uses OnlineRecognizer + OnlineStream with automatic endpointing:
 * - While you speak, interim text updates live on every audio chunk.
 * - When an utterance endpoint is detected (natural pause), that sentence locks into
 *   [committedSegments] and the stream resets cleanly for the next sentence.
 */
class SherpaOnnxStreamingEngine : StreamingAsrEngine {

    companion object {
        private const val TAG = "SherpaOnnxASR"
    }

    private val lock = Any()
    private var recognizer: OnlineRecognizer? = null
    private var activeStream: OnlineStream? = null
    private var loadedDirPath: String? = null
    private var onTranscriptCallback: ((committed: String, interim: String) -> Unit)? = null

    private val committedSegments = mutableListOf<String>()
    private var currentInterim: String = ""

    override var isLoaded: Boolean = false
        private set

    override var loadedModelName: String = ""
        private set

    override suspend fun loadModel(modelDir: File, modelArch: Int, displayName: String) {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (isLoaded && loadedDirPath == modelDir.absolutePath && recognizer != null) {
                    loadedModelName = displayName
                    return@withContext
                }

                releaseLocked()

                val allFiles = modelDir.walkTopDown().filter { it.isFile }.toList()
                val encoder = pickModelFile(allFiles, "encoder")
                    ?: throw IllegalStateException("Missing encoder*.onnx in ${modelDir.absolutePath}")
                val decoder = pickModelFile(allFiles, "decoder")
                    ?: throw IllegalStateException("Missing decoder*.onnx in ${modelDir.absolutePath}")
                val joiner = pickModelFile(allFiles, "joiner")
                    ?: throw IllegalStateException("Missing joiner*.onnx in ${modelDir.absolutePath}")
                val tokens = allFiles.firstOrNull { it.name == "tokens.txt" }
                    ?: throw IllegalStateException("Missing tokens.txt in ${modelDir.absolutePath}")

                val modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        joiner = joiner.absolutePath
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                    modelType = "" // auto-detect zipformer / zipformer2 from ONNX metadata
                )

                val endpointConfig = EndpointConfig(
                    rule1 = EndpointRule(false, 2.4f, 0.0f),
                    rule2 = EndpointRule(true, 1.2f, 0.0f),
                    rule3 = EndpointRule(false, 0.0f, 20.0f)
                )

                val config = OnlineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                    modelConfig = modelConfig,
                    endpointConfig = endpointConfig,
                    enableEndpoint = true,
                    decodingMethod = "greedy_search",
                    maxActivePaths = 4
                )

                // Passing assetManager = null loads models directly from absolute filesystem paths
                val instance = OnlineRecognizer(assetManager = null, config = config)
                recognizer = instance
                loadedDirPath = modelDir.absolutePath
                loadedModelName = displayName
                isLoaded = true
                Log.i(TAG, "Loaded Sherpa-ONNX model '$displayName' (${encoder.name})")
            }
        }
    }

    private fun pickModelFile(files: List<File>, prefix: String): File? {
        val matching = files.filter {
            it.name.startsWith(prefix, ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true)
        }
        // Prefer int8 quantized model when both fp32 and int8 exist (faster & lighter on mobile)
        return matching.firstOrNull { it.name.contains("int8", ignoreCase = true) }
            ?: matching.firstOrNull()
    }

    override fun setKeyterms(terms: List<String>) {
        // Hotwords are handled in Pass 2 LLM refinement & glossary post-processing
    }

    override fun startStream(
        onTranscript: (committed: String, interim: String) -> Unit,
        onError: (String) -> Unit
    ) {
        synchronized(lock) {
            val rec = recognizer ?: run {
                onError("ASR model is not loaded yet.")
                return
            }
            activeStream?.release()
            committedSegments.clear()
            currentInterim = ""
            onTranscriptCallback = onTranscript
            activeStream = rec.createStream()
        }
    }

    override fun feedAudio(samples: FloatArray, sampleRate: Int) {
        val committed: String
        val interim: String
        val cb: ((String, String) -> Unit)?

        synchronized(lock) {
            val rec = recognizer ?: return
            val stream = activeStream ?: return
            cb = onTranscriptCallback

            stream.acceptWaveform(samples, sampleRate)
            while (rec.isReady(stream)) {
                rec.decode(stream)
            }

            val text = rec.getResult(stream).text.trim()
            if (rec.isEndpoint(stream)) {
                if (text.isNotEmpty()) {
                    committedSegments.add(text)
                }
                currentInterim = ""
                rec.reset(stream)
            } else {
                currentInterim = text
            }

            committed = committedSegments.joinToString(" ").trim()
            interim = currentInterim
        }

        cb?.invoke(committed, interim)
    }

    override fun stopStream(): String {
        synchronized(lock) {
            val rec = recognizer
            val stream = activeStream
            if (rec != null && stream != null) {
                runCatching {
                    // Pad 0.4s trailing silence so final syllables flush cleanly
                    stream.acceptWaveform(FloatArray(6400), 16000)
                    stream.inputFinished()
                    while (rec.isReady(stream)) {
                        rec.decode(stream)
                    }
                    val tail = rec.getResult(stream).text.trim()
                    if (tail.isNotEmpty()) {
                        committedSegments.add(tail)
                    }
                }.onFailure {
                    Log.w(TAG, "Error flushing Sherpa-ONNX stream: ${it.message}")
                }
                runCatching { stream.release() }
            }
            activeStream = null
            onTranscriptCallback = null
            currentInterim = ""
            val result = committedSegments.joinToString(" ").trim()
            committedSegments.clear()
            return result
        }
    }

    override fun release() {
        synchronized(lock) {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        runCatching { activeStream?.release() }
        activeStream = null
        runCatching { recognizer?.release() }
        recognizer = null
        loadedDirPath = null
        loadedModelName = ""
        isLoaded = false
        committedSegments.clear()
        currentInterim = ""
    }
}
