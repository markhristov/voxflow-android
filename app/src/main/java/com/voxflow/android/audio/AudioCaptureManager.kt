package com.voxflow.android.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Low-latency 16 kHz, 16-bit mono PCM microphone capture tuned for streaming ASR.
 * Emits 40 ms chunks (640 samples) normalized to [-1f, 1f] plus smoothed RMS amplitude.
 */
class AudioCaptureManager {

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 640 // 40 ms at 16 kHz
    }

    @Volatile
    private var isCapturing = false
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        onAudioChunk: (FloatArray, Int) -> Unit,
        onAmplitude: (Float) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isCapturing) return

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            onError("Microphone buffer initialization failed ($minBuffer).")
            return
        }

        val bufferSize = maxOf(minBuffer * 2, CHUNK_SAMPLES * 4)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (e: SecurityException) {
            onError("Microphone permission is required.")
            return
        } catch (e: Exception) {
            onError("Failed to open microphone: ${e.message}")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("AudioRecord failed to initialize.")
            return
        }

        audioRecord = recorder
        isCapturing = true
        recorder.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val shortBuf = ShortArray(CHUNK_SAMPLES)
            var smoothedAmp = 0f

            try {
                while (isActive && isCapturing) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        val floatBuf = FloatArray(read)
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val normalized = shortBuf[i] / 32768.0f
                            floatBuf[i] = normalized
                            sumSquares += normalized * normalized
                        }
                        val rms = sqrt(sumSquares / read).toFloat()
                        val scaled = (rms * 4.5f).coerceIn(0f, 1f)
                        smoothedAmp = smoothedAmp * 0.65f + scaled * 0.35f
                        onAmplitude(smoothedAmp)
                        onAudioChunk(floatBuf, SAMPLE_RATE)
                    } else if (read < 0) {
                        onError("AudioRecord read error: $read")
                        break
                    }
                }
            } finally {
                onAmplitude(0f)
                stopRecorderSafely(recorder)
            }
        }
    }

    fun stop() {
        isCapturing = false
        captureJob?.cancel()
        captureJob = null
        audioRecord?.let { stopRecorderSafely(it) }
        audioRecord = null
    }

    private fun stopRecorderSafely(recorder: AudioRecord) {
        try {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recorder.stop()
            }
        } catch (_: Exception) {
        }
        try {
            recorder.release()
        } catch (_: Exception) {
        }
    }
}
