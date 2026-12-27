package com.voxflow.android.asr

import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

/**
 * Automatic 25-language (English, Bulgarian & more) real-time streaming ASR powered by
 * NVIDIA Parakeet TDT 0.6B v3 (INT8) via Sherpa-ONNX 2.0.4.
 *
 * Uses a windowed-redecode + energy-endpointing architecture:
 * - While speaking, re-decodes the active utterance every ~450 ms so words appear and
 *   self-correct live in whatever language(s) you speak (no language toggle required).
 * - On natural pause (~900 ms silence) or after 12 s of continuous speech, locks the
 *   utterance into [committedSegments] and resets the active buffer so latency stays low.
 */
class ParakeetWindowedStreamingEngine : StreamingAsrEngine {

    companion object {
        private const val TAG = "ParakeetASR"
        private const val SAMPLE_RATE = 16_000
        private const val MIN_DECODE_SAMPLES = 6_400       // 0.4 s
        private const val MAX_WINDOW_SAMPLES = 192_000     // 12.0 s max before auto-commit
        private const val DECODE_INTERVAL_MS = 450L
        private const val SILENCE_COMMIT_MS = 900L
        private const val SPEECH_RMS_THRESHOLD = 0.015f
    }

    private val decodeLock = Any()
    private val bufferLock = Any()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var decodeJob: Job? = null

    private var recognizer: OfflineRecognizer? = null
    private var loadedDirPath: String? = null

    // Primitive float array ring to avoid Float boxing overhead
    private var pcmBuffer = FloatArray(32_000)
    private var pcmLength = 0
    private var lastDecodedLength = 0
    private var hasSpeechInBuffer = false
    private var consecutiveSilenceMs = 0L

    private val committedSegments = mutableListOf<String>()
    private var currentInterim = ""

    @Volatile
    private var isStreaming = false

    override var isLoaded: Boolean = false
        private set

    override var loadedModelName: String = ""
        private set

    override suspend fun loadModel(modelDir: File, modelArch: Int, displayName: String) {
        withContext(Dispatchers.IO) {
            synchronized(decodeLock) {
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

                val modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        joiner = joiner.absolutePath
                    ),
                    tokens = tokens.absolutePath,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                    modelType = "nemo_transducer"
                )

                val config = OfflineRecognizerConfig(
                    // Parakeet TDT 0.6B v3 requires 128-dim mel features
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 128),
                    modelConfig = modelConfig,
                    decodingMethod = "greedy_search",
                    maxActivePaths = 4
                )

                val instance = OfflineRecognizer(assetManager = null, config = config)
                recognizer = instance
                loadedDirPath = modelDir.absolutePath
                loadedModelName = displayName
                isLoaded = true
                Log.i(TAG, "Loaded Parakeet TDT v3 '$displayName' (${encoder.name})")
            }
        }
    }

    private fun pickModelFile(files: List<File>, prefix: String): File? {
        val matching = files.filter {
            it.name.startsWith(prefix, ignoreCase = true) && it.name.endsWith(".onnx", ignoreCase = true)
        }
        return matching.firstOrNull { it.name.contains("int8", ignoreCase = true) }
            ?: matching.firstOrNull()
    }

    override fun setKeyterms(terms: List<String>) = Unit

    override fun startStream(
        onTranscript: (committed: String, interim: String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isLoaded || recognizer == null) {
            onError("Multilingual ASR model is not loaded yet.")
            return
        }

        decodeJob?.cancel()
        synchronized(bufferLock) {
            pcmLength = 0
            lastDecodedLength = 0
            hasSpeechInBuffer = false
            consecutiveSilenceMs = 0L
            committedSegments.clear()
            currentInterim = ""
        }
        isStreaming = true

        decodeJob = scope.launch {
            while (isActive && isStreaming) {
                delay(DECODE_INTERVAL_MS)
                if (!isStreaming) break

                val snapshot: FloatArray?
                val shouldCommit: Boolean

                synchronized(bufferLock) {
                    val hasNewAudio = pcmLength > lastDecodedLength
                    val longEnough = pcmLength >= MIN_DECODE_SAMPLES
                    val silenceTriggered = hasSpeechInBuffer && consecutiveSilenceMs >= SILENCE_COMMIT_MS && longEnough
                    val maxLenTriggered = pcmLength >= MAX_WINDOW_SAMPLES

                    shouldCommit = silenceTriggered || maxLenTriggered
                    if (shouldCommit || (hasSpeechInBuffer && hasNewAudio && longEnough)) {
                        snapshot = pcmBuffer.copyOf(pcmLength)
                        lastDecodedLength = pcmLength
                        if (shouldCommit) {
                            pcmLength = 0
                            lastDecodedLength = 0
                            hasSpeechInBuffer = false
                            consecutiveSilenceMs = 0L
                        }
                    } else {
                        snapshot = null
                    }
                }

                if (snapshot != null) {
                    val text = decodeChunk(snapshot)
                    val committed: String
                    val interim: String
                    synchronized(bufferLock) {
                        if (shouldCommit) {
                            if (text.isNotEmpty()) {
                                committedSegments.add(text)
                            }
                            currentInterim = ""
                        } else {
                            currentInterim = text
                        }
                        committed = committedSegments.joinToString(" ").trim()
                        interim = currentInterim
                    }
                    onTranscript(committed, interim)
                }
            }
        }
    }

    override fun feedAudio(samples: FloatArray, sampleRate: Int) {
        if (!isStreaming || samples.isEmpty()) return

        var sumSq = 0.0
        for (s in samples) sumSq += s * s
        val rms = sqrt(sumSq / samples.size).toFloat()
        val chunkMs = (samples.size * 1000L) / sampleRate.coerceAtLeast(1)

        synchronized(bufferLock) {
            if (rms >= SPEECH_RMS_THRESHOLD) {
                hasSpeechInBuffer = true
                consecutiveSilenceMs = 0L
            } else if (hasSpeechInBuffer) {
                consecutiveSilenceMs += chunkMs
            }

            // Avoid accumulating unbounded leading silence before the user starts speaking
            if (!hasSpeechInBuffer && pcmLength >= SAMPLE_RATE / 2) {
                // Keep only the last 0.3s pre-roll so the first syllable isn't clipped
                val keep = 4_800
                System.arraycopy(pcmBuffer, pcmLength - keep, pcmBuffer, 0, keep)
                pcmLength = keep
                lastDecodedLength = 0
            }

            ensureCapacity(pcmLength + samples.size)
            System.arraycopy(samples, 0, pcmBuffer, pcmLength, samples.size)
            pcmLength += samples.size
        }
    }

    override fun stopStream(): String {
        isStreaming = false
        decodeJob?.cancel()
        decodeJob = null

        val tailSnapshot: FloatArray?
        synchronized(bufferLock) {
            tailSnapshot = if (hasSpeechInBuffer && pcmLength >= 3_200) {
                pcmBuffer.copyOf(pcmLength)
            } else {
                null
            }
            pcmLength = 0
            lastDecodedLength = 0
            hasSpeechInBuffer = false
            consecutiveSilenceMs = 0L
        }

        val tailText = if (tailSnapshot != null) decodeChunk(tailSnapshot) else ""
        synchronized(bufferLock) {
            if (tailText.isNotEmpty()) {
                committedSegments.add(tailText)
            } else if (currentInterim.isNotEmpty()) {
                committedSegments.add(currentInterim)
            }
            currentInterim = ""
            val result = committedSegments.joinToString(" ").trim()
            committedSegments.clear()
            return result
        }
    }

    private fun decodeChunk(samples: FloatArray): String {
        synchronized(decodeLock) {
            val rec = recognizer ?: return ""
            return runCatching {
                val stream = rec.createStream()
                try {
                    stream.acceptWaveform(samples, SAMPLE_RATE)
                    rec.decode(stream)
                    rec.getResult(stream).text.trim()
                } finally {
                    stream.release()
                }
            }.onFailure {
                Log.w(TAG, "Parakeet decode failed: ${it.message}")
            }.getOrDefault("")
        }
    }

    private fun ensureCapacity(needed: Int) {
        if (needed <= pcmBuffer.size) return
        val newCap = maxOf(pcmBuffer.size * 2, needed)
        pcmBuffer = pcmBuffer.copyOf(newCap)
    }

    override fun release() {
        isStreaming = false
        decodeJob?.cancel()
        decodeJob = null
        synchronized(decodeLock) {
            releaseLocked()
        }
    }

    private fun releaseLocked() {
        runCatching { recognizer?.release() }
        recognizer = null
        loadedDirPath = null
        loadedModelName = ""
        isLoaded = false
    }
}
