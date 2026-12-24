package com.voxflow.android.asr

import java.io.File

interface StreamingAsrEngine {
    val isLoaded: Boolean
    val loadedModelName: String

    suspend fun loadModel(modelDir: File, modelArch: Int, displayName: String)

    fun setKeyterms(terms: List<String>)

    fun startStream(
        onTranscript: (committed: String, interim: String) -> Unit,
        onError: (String) -> Unit
    )

    fun feedAudio(samples: FloatArray, sampleRate: Int)

    fun stopStream(): String

    fun release()
}
