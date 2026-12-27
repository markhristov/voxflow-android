package com.voxflow.android.domain

import kotlinx.serialization.Serializable

@Serializable
enum class DictationLanguage(
    val code: String,
    val label: String,
    val nativeLabel: String
) {
    ENGLISH(code = "en", label = "English", nativeLabel = "EN"),
    BULGARIAN(code = "bg", label = "Bulgarian", nativeLabel = "BG")
}

@Serializable
enum class RefinementMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    CLEAN(
        label = "Clean",
        shortLabel = "Clean",
        description = "Removes fillers & fixes self-corrections, preserves natural tone"
    ),
    PROFESSIONAL(
        label = "Professional",
        shortLabel = "Pro",
        description = "Polished, concise prose ready for emails & Slack"
    ),
    BULLETS(
        label = "Bullets",
        shortLabel = "List",
        description = "Extracts structured bullet points for notes & tasks"
    ),
    DEVELOPER(
        label = "Developer",
        shortLabel = "Dev",
        description = "Preserves code identifiers, CLI flags, APIs & exact technical terms"
    )
}

@Serializable
enum class LlmBackendPreference(val label: String) {
    GPU("GPU (Adreno)"),
    CPU("CPU")
}

enum class PipelineStage {
    IDLE,
    LOADING_ASR,
    LISTENING,
    REFINING,
    DONE,
    ERROR
}

@Serializable
data class LatencyMetrics(
    val timeToFirstWordMs: Long? = null,
    val audioDurationMs: Long = 0L,
    val refinementTtftMs: Long? = null,
    val refinementTotalMs: Long? = null,
    val asrEngineName: String = "",
    val refinerEngineName: String = ""
)

data class TranscriptState(
    val stage: PipelineStage = PipelineStage.IDLE,
    val committedText: String = "",
    val interimText: String = "",
    val rawFinalText: String = "",
    val refinedText: String = "",
    val streamingRefinedPreview: String = "",
    val amplitude: Float = 0f,
    val metrics: LatencyMetrics = LatencyMetrics(),
    val errorMessage: String? = null,
    val showingRaw: Boolean = false,
    val activeMode: RefinementMode = RefinementMode.CLEAN,
    val activeLanguage: DictationLanguage = DictationLanguage.ENGLISH
) {
    val liveCombinedText: String
        get() = listOf(committedText.trim(), interimText.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    val displayFinalText: String
        get() = if (showingRaw) rawFinalText else refinedText.ifBlank { rawFinalText }
}

@Serializable
data class DictationRecord(
    val id: String,
    val timestampMs: Long,
    val rawText: String,
    val refinedText: String,
    val mode: RefinementMode,
    val metrics: LatencyMetrics
)
