package com.voxflow.android.models

data class AsrModelInfo(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val downloadUrl: String,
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

    /**
     * Verified official k2-fsa/sherpa-onnx streaming English Zipformer releases (HTTP 200).
     */
    val asrModels: List<AsrModelInfo> = listOf(
        AsrModelInfo(
            id = "sherpa-zipformer-kroko-en",
            displayName = "Zipformer Kroko EN (2025)",
            subtitle = "Ultra-fast streaming • Modern 2025 English model • Best balance",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06.tar.bz2",
            approxSizeBytes = 57_252_249L,
            approxSizeLabel = "55 MB",
            recommended = true
        ),
        AsrModelInfo(
            id = "sherpa-zipformer-en-20m",
            displayName = "Zipformer EN 20M (Streaming)",
            subtitle = "Compact classic transducer • Low CPU & RAM usage",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17.tar.bz2",
            approxSizeBytes = 127_926_272L,
            approxSizeLabel = "122 MB"
        ),
        AsrModelInfo(
            id = "sherpa-zipformer-en-large",
            displayName = "Zipformer EN Full (Streaming)",
            subtitle = "Highest accuracy streaming Zipformer • Great on S26 Ultra",
            downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-2023-06-26.tar.bz2",
            approxSizeBytes = 310_378_496L,
            approxSizeLabel = "296 MB"
        )
    )

    /**
     * All URLs verified ungated (HTTP 200/302) on Hugging Face litert-community.
     */
    val llmModels: List<LlmModelInfo> = listOf(
        LlmModelInfo(
            id = "qwen3-1.7b-litertlm",
            displayName = "Qwen3 1.7B (INT4)",
            subtitle = "Fast & accurate self-corrections • Ideal for S26 Ultra",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            approxSizeBytes = 977_177_804L,
            approxSizeLabel = "932 MB",
            recommended = true
        ),
        LlmModelInfo(
            id = "qwen3-0.6b-litertlm",
            displayName = "Qwen3 0.6B (INT4)",
            subtitle = "Ultra-light & snappy • Lowest latency",
            fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            approxSizeBytes = 343_513_497L,
            approxSizeLabel = "328 MB"
        ),
        LlmModelInfo(
            id = "qwen2.5-1.5b-litertlm",
            displayName = "Qwen2.5 1.5B Instruct (Q8)",
            subtitle = "Rock-solid instruction following • Zero thinking overhead",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            approxSizeBytes = 1_597_924_966L,
            approxSizeLabel = "1.5 GB"
        ),
        LlmModelInfo(
            id = "gemma4-e2b-gpu-litertlm",
            displayName = "Gemma 4 E2B-it (GPU)",
            subtitle = "Flagship edge quality • Tuned for Adreno 840 GPU",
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
