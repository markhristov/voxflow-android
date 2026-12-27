package com.voxflow.android.llm

import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.RefinementMode

interface TranscriptRefiner {
    val engineLabel: String
    val isLoaded: Boolean

    suspend fun refine(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String>,
        language: DictationLanguage = DictationLanguage.ENGLISH,
        onToken: (String) -> Unit = {}
    ): String

    fun release()
}
