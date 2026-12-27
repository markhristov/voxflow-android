package com.voxflow.android.models

enum class AsrEngineType {
    PARAKEET_MULTILINGUAL,
    ZIPFORMER_STREAMING
}

data class DirectModelFile(
    val fileName: String,
    val url: String,
    val approxSizeBytes: Long
)

data class AsrModelInfo(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val badge: String,
    val engineType: AsrEngineType,
    val archiveUrl: String? = null,
    val directFiles: List<DirectModelFile> = emptyList(),
    val approxSizeBytes: Long,
    val approxSizeLabel: String,
    val recommended: Boolean = false
)

data class LlmModelInfo(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeBytes: Long,
    val approxSizeLabel: String,
    val recommended: Boolean = false
)

object ModelCatalog {

    private const val BG_STREAMING_BASE =
        "https://huggingface.co/preslaff/bulgarian-asr-zipformer-streaming/resolve/main"

    /**
     * Verified official Sherpa-ONNX models (HTTP 200, ungated).
     * Default: NVIDIA Parakeet TDT 0.6B v3 (auto-detects EN, BG & 23 other European languages in one stream).
     */
    val asrModels: List<AsrModelInfo> = listOf(
        AsrModelInfo(
            id = "sherpa-parakeet-tdt-v3-int8",
            displayName = "Parakeet TDT v3 (Auto 25 Langs)",
            subtitle = "Auto EN + BG + 23 EU languages • Seamless mixing, no toggle needed",
            badge = "AUTO",
            engineType = AsrEngineType.PARAKEET_MULTILINGUAL,
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2",
            approxSizeBytes = 488_112_128L,
            approxSizeLabel = "466 MB",
            recommended = true
        ),
        AsrModelInfo(
            id = "sherpa-zipformer-kroko-en",
            displayName = "Zipformer Kroko EN (Ultra-Light)",
            subtitle = "English-only ultra-fast streaming • Minimal storage",
            badge = "EN",
            engineType = AsrEngineType.ZIPFORMER_STREAMING,
            archiveUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06.tar.bz2",
            approxSizeBytes = 57_252_249L,
            approxSizeLabel = "55 MB"
        ),
        AsrModelInfo(
            id = "sherpa-zipformer-bg-int8",
            displayName = "Bulgarian Zipformer (Ultra-Light)",
            subtitle = "Bulgarian-only streaming • 5.3% WER • Minimal storage",
            badge = "BG",
            engineType = AsrEngineType.ZIPFORMER_STREAMING,
            directFiles = listOf(
                DirectModelFile(
                    fileName = "encoder-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    url = "$BG_STREAMING_BASE/encoder-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    approxSizeBytes = 70_485_278L
                ),
                DirectModelFile(
                    fileName = "decoder-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    url = "$BG_STREAMING_BASE/decoder-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    approxSizeBytes = 545_259L
                ),
                DirectModelFile(
                    fileName = "joiner-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    url = "$BG_STREAMING_BASE/joiner-epoch-40-avg-6-chunk-32-left-128.int8.onnx",
                    approxSizeBytes = 262_144L
                ),
                DirectModelFile(
                    fileName = "tokens.txt",
                    url = "$BG_STREAMING_BASE/tokens.txt",
                    approxSizeBytes = 10_240L
                )
            ),
            approxSizeBytes = 71_302_921L,
            approxSizeLabel = "68 MB"
        )
    )

    /**
     * All URLs verified ungated (HTTP 200/302) on Hugging Face litert-community.
     */
    val llmModels: List<LlmModelInfo> = listOf(
        LlmModelInfo(
            id = "qwen3-1.7b-litertlm",
            displayName = "Qwen3 1.7B (INT4)",
            subtitle = "Multilingual EN + BG • Fast & accurate self-corrections",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            approxSizeBytes = 977_177_804L,
            approxSizeLabel = "932 MB",
            recommended = true
        ),
        LlmModelInfo(
            id = "qwen3-0.6b-litertlm",
            displayName = "Qwen3 0.6B (INT4)",
            subtitle = "Multilingual EN + BG • Ultra-light & snappy",
            fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            approxSizeBytes = 343_513_497L,
            approxSizeLabel = "328 MB"
        ),
        LlmModelInfo(
            id = "qwen2.5-1.5b-litertlm",
            displayName = "Qwen2.5 1.5B Instruct (Q8)",
            subtitle = "Multilingual EN + BG • Rock-solid instruction following",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            approxSizeBytes = 1_597_924_966L,
            approxSizeLabel = "1.5 GB"
        ),
        LlmModelInfo(
            id = "gemma4-e2b-gpu-litertlm",
            displayName = "Gemma 4 E2B-it (GPU)",
            subtitle = "Multilingual EN + BG • Flagship edge quality on Adreno 840",
            fileName = "gemma-4-E2B-it-gpu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-gpu.litertlm",
            approxSizeBytes = 2_386_876_825L,
            approxSizeLabel = "2.28 GB"
        )
    )

    fun findAsr(id: String): AsrModelInfo =
        asrModels.firstOrNull { it.id == id } ?: asrModels.first()

    fun findLlm(id: String): LlmModelInfo? =
        llmModels.firstOrNull { it.id == id }
}
