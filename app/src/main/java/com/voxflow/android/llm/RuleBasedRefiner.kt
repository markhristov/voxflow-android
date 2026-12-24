package com.voxflow.android.llm

import com.voxflow.android.domain.RefinementMode

/**
 * Deterministic 0 ms offline fallback refiner.
 * Used when no LiteRT-LM model is downloaded yet or if LLM inference fails.
 */
class RuleBasedRefiner : TranscriptRefiner {

    override val engineLabel: String = "Heuristic Refiner (instant)"
    override val isLoaded: Boolean = true

    override suspend fun refine(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String>,
        onToken: (String) -> Unit
    ): String {
        val result = refineSync(rawTranscript, mode, glossary)
        if (result.isNotEmpty()) {
            onToken(result)
        }
        return result
    }

    fun refineSync(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String> = emptyList()
    ): String {
        var text = rawTranscript.trim()
        if (text.isEmpty()) return ""

        // Normalize whitespace and em-dashes
        text = text.replace(Regex("\\s+"), " ")
        text = text.replace("—", ", ").replace("–", ", ")

        // 1. Resolve spoken self-corrections (e.g., "Tuesday, actually no, Thursday")
        text = resolveSelfCorrections(text)

        // 2. Remove standalone filler words and filler phrases
        text = removeFillers(text)

        // 3. Remove immediate word stuttering ("the the" -> "the", "I I" -> "I")
        text = text.replace(Regex("\\b(\\w+)(\\s+\\1\\b)+", RegexOption.IGNORE_CASE), "$1")

        // 4. Clean punctuation spacing
        text = cleanupSpacingAndPunctuation(text)

        // 5. Apply mode-specific formatting
        text = when (mode) {
            RefinementMode.CLEAN -> finalizeSentences(text)
            RefinementMode.PROFESSIONAL -> polishProfessional(finalizeSentences(text))
            RefinementMode.BULLETS -> formatBullets(text)
            RefinementMode.DEVELOPER -> applyDevFormatting(finalizeSentences(text))
        }

        // 6. Enforce exact custom glossary casing
        text = applyGlossary(text, glossary)

        return text.trim()
    }

    private fun resolveSelfCorrections(input: String): String {
        var text = input

        // "scratch that" discards the clause immediately before it
        val scratchRegex = Regex(
            "(?:^|[.!?]\\s+)[^.!?]*?\\bscratch that\\b[,\\s]*",
            RegexOption.IGNORE_CASE
        )
        text = scratchRegex.replace(text) { match ->
            val prefix = match.value.takeWhile { it == '.' || it == '!' || it == '?' || it == ' ' }
            prefix
        }

        // Replace "<old word(s)> actually no / wait no / I mean / sorry no <new>"
        // Handles: "meet Tuesday, actually no, Thursday at 3" -> "meet Thursday at 3"
        val markerWordCorrection = Regex(
            "\\b([A-Za-z0-9:]+)\\s*[,;]?\\s+(?:actually no|wait no|sorry no|no wait|or rather|i mean)\\s*[,;:]?\\s+([A-Za-z0-9:]+)",
            RegexOption.IGNORE_CASE
        )
        text = markerWordCorrection.replace(text) { m -> m.groupValues[2] }

        // Remove leftover standalone correction cue if no matched word preceded it
        text = text.replace(
            Regex("\\b(?:actually no|wait no|sorry no|no wait|i mean)\\s*[,;:]?\\s*", RegexOption.IGNORE_CASE),
            ""
        )

        return text.trim()
    }

    private fun removeFillers(input: String): String {
        var text = input
        val multiWordFillers = listOf(
            "you know",
            "kind of like",
            "sort of like",
            "at the end of the day"
        )
        for (phrase in multiWordFillers) {
            text = text.replace(
                Regex("[,\\s]*\\b${Regex.escape(phrase)}\\b[,\\s]*", RegexOption.IGNORE_CASE),
                " "
            )
        }

        // Always-safe hesitation fillers
        text = text.replace(
            Regex("[,\\s]*\\b(?:uh+|um+|er+|ah+|hmm+|erm+)\\b[,\\s]*", RegexOption.IGNORE_CASE),
            " "
        )

        // Comma-bracketed discourse fillers like ", like," or "basically,"
        text = text.replace(
            Regex(",\\s*(?:like|basically|literally)\\s*,", RegexOption.IGNORE_CASE),
            ","
        )
        text = text.replace(
            Regex("(^|[.!?]\\s+)(?:so\\s+|well\\s+|okay\\s+|ok\\s+)?(?:basically|literally|actually)[,\\s]+", RegexOption.IGNORE_CASE),
            "$1"
        )
        text = text.replace(
            Regex("(?<=\\s)\\blike\\b(?=\\s+(?:the|a|an|this|that|to|for|in|on|we|i|it|really|very)\\b)", RegexOption.IGNORE_CASE),
            ""
        )

        return text
    }

    private fun cleanupSpacingAndPunctuation(input: String): String {
        var text = input
        text = text.replace(Regex("\\s+"), " ")
        text = text.replace(Regex("\\s+([,.!?;:])"), "$1")
        text = text.replace(Regex(",{2,}"), ",")
        text = text.replace(Regex(",\\s*([.!?])"), "$1")
        text = text.replace(Regex("^[,;:\\s]+"), "")
        text = text.replace(Regex("[,;:\\s]+$"), "")
        return text.trim()
    }

    private fun finalizeSentences(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder()
        var capitalizeNext = true
        for (ch in input) {
            if (capitalizeNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '!' || ch == '?') {
                    capitalizeNext = true
                }
            }
        }
        var out = sb.toString().trim()
        // Fix standalone lowercase "i"
        out = out.replace(Regex("\\bi\\b"), "I")
        out = out.replace(Regex("\\bi'"), "I'")
        if (out.isNotEmpty() && out.last() !in listOf('.', '!', '?', ':')) {
            val isQuestion = Regex(
                "^(?:can|could|would|should|will|do|does|did|is|are|was|were|what|where|when|why|how|who)\\b",
                RegexOption.IGNORE_CASE
            ).containsMatchIn(out)
            out += if (isQuestion) "?" else "."
        }
        return out
    }

    private fun polishProfessional(input: String): String {
        var text = input
        val replacements = listOf(
            "gonna" to "going to",
            "wanna" to "want to",
            "gotta" to "have to",
            "kinda" to "somewhat",
            "sorta" to "somewhat",
            "don't" to "do not",
            "can't" to "cannot",
            "won't" to "will not",
            "i'm" to "I am",
            "we're" to "we are",
            "it's" to "it is"
        )
        for ((from, to) in replacements) {
            text = text.replace(Regex("\\b${Regex.escape(from)}\\b", RegexOption.IGNORE_CASE)) { m ->
                val raw = m.value
                if (raw.first().isUpperCase() && !to.first().isUpperCase()) {
                    to.replaceFirstChar { it.uppercaseChar() }
                } else {
                    to
                }
            }
        }
        return text
    }

    private fun formatBullets(input: String): String {
        val clauses = input
            .split(Regex("(?:[.!?]+\\s+|\\b(?:first|second|third|also|next|then|finally|and then)\\b[,\\s]*)", RegexOption.IGNORE_CASE))
            .map { cleanupSpacingAndPunctuation(it) }
            .filter { it.length > 2 }

        if (clauses.isEmpty()) return ""
        return clauses.joinToString("\n") { clause ->
            val capitalized = clause.replaceFirstChar { it.uppercaseChar() }
                .replace(Regex("\\bi\\b"), "I")
            "- $capitalized"
        }
    }

    private fun applyDevFormatting(input: String): String {
        var text = input
        val techReplacements = listOf(
            "fast api" to "FastAPI",
            "pie torch" to "PyTorch",
            "lite rt" to "LiteRT",
            "light rt" to "LiteRT",
            "jetpack compose" to "Jetpack Compose",
            "kotlin" to "Kotlin",
            "github" to "GitHub",
            "json" to "JSON",
            "sql" to "SQL",
            "api" to "API",
            "llm" to "LLM",
            "asr" to "ASR",
            "onnx" to "ONNX",
            "gpu" to "GPU",
            "cpu" to "CPU",
            "npu" to "NPU"
        )
        for ((spoken, formatted) in techReplacements) {
            text = text.replace(Regex("\\b${Regex.escape(spoken)}\\b", RegexOption.IGNORE_CASE), formatted)
        }
        return text
    }

    private fun applyGlossary(input: String, glossary: List<String>): String {
        var text = input
        for (term in glossary) {
            val clean = term.trim()
            if (clean.length < 2) continue
            text = text.replace(Regex("\\b${Regex.escape(clean)}\\b", RegexOption.IGNORE_CASE), clean)
        }
        return text
    }

    override fun release() = Unit
}
