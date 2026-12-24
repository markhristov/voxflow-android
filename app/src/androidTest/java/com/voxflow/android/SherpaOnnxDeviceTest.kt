package com.voxflow.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.voxflow.android.asr.SherpaOnnxStreamingEngine
import com.voxflow.android.models.ModelCatalog
import com.voxflow.android.models.ModelDownloadManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class SherpaOnnxDeviceTest {

    @Test
    fun downloadLoadAndStreamAudioOnDeviceWithoutSigill() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dm = ModelDownloadManager(context)
        val model = ModelCatalog.findAsr("sherpa-zipformer-kroko-en")

        if (!dm.isAsrInstalled(model)) {
            dm.downloadAsrModel(model)
            var waited = 0
            while (!dm.isAsrInstalled(model) && waited < 180) {
                val err = dm.downloads.value[model.id]?.error
                if (err != null) {
                    throw AssertionError("Download failed: $err")
                }
                delay(1000)
                waited++
            }
        }
        assertTrue("Expected ${model.id} to be installed", dm.isAsrInstalled(model))

        val engine = SherpaOnnxStreamingEngine()
        engine.loadModel(dm.getAsrDirectory(model), 0, model.displayName)
        assertTrue("Expected Sherpa-ONNX engine to load", engine.isLoaded)

        var errorMsg: String? = null
        engine.startStream(
            onTranscript = { _, _ -> },
            onError = { errorMsg = it }
        )

        // Stream 1.6 seconds of synthetic 16 kHz audio in 40 ms chunks to exercise ORT 1.28.2 on Snapdragon 8 Elite
        val chunk = FloatArray(640) { i -> (0.05 * sin(2.0 * Math.PI * 440.0 * i / 16000.0)).toFloat() }
        repeat(40) {
            engine.feedAudio(chunk, 16000)
        }
        engine.stopStream()
        engine.release()

        assertTrue("Unexpected stream error: $errorMsg", errorMsg == null)
    }
}
