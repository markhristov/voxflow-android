package com.voxflow.android.llm

import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.RefinementMode

/**
 * Deterministic 0 ms offline fallback refiner.
 * Uses Android ICU-safe Unicode word boundaries (no (?U) flag, which Android's ICU rejects).
 */
class RuleBasedRefiner : TranscriptRefiner {

    companion object {
        // Works identically on both Android ICU regex and Desktop JVM regex for Latin + Cyrillic
        private const val WB_START = "(?<![\\p{L}\\p{N}])"
        private const val WB_END = "(?![\\p{L}\\p{N}])"
    }

    override val engineLabel: String = "Heuristic Refiner (instant)"
    override val isLoaded: Boolean = true

    override suspend fun refine(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String>,
        language: DictationLanguage,
        onToken: (String) -> Unit
    ): String {
        val result = refineSync(rawTranscript, mode, glossary, language)
        if (result.isNotEmpty()) {
            onToken(result)
        }
        return result
    }

    fun refineSync(
        rawTranscript: String,
        mode: RefinementMode,
        glossary: List<String> = emptyList(),
        language: DictationLanguage = DictationLanguage.ENGLISH
    ): String {
        var text = rawTranscript.trim()
        if (text.isEmpty()) return ""

        text = text.replace(Regex("\\s+"), " ")
        text = text.replace("—", ", ").replace("–", ", ")

        val hasCyrillic = text.any { it in '\u0400'..'\u04FF' }
        val hasLatin = text.any { it in 'A'..'Z' || it in 'a'..'z' }
        val effectiveLang = when {
            hasCyrillic && !hasLatin -> DictationLanguage.BULGARIAN
            hasLatin && !hasCyrillic -> DictationLanguage.ENGLISH
            else -> language
        }
        val runBgRules = effectiveLang == DictationLanguage.BULGARIAN || hasCyrillic

        // 1. Resolve spoken self-corrections (EN & BG)
        text = resolveSelfCorrections(text, runBgRules)

        // 2. Remove standalone filler words and filler phrases
        text = removeFillers(text, runBgRules)

        // 3. Remove immediate word stuttering ("the the" -> "the", "и и" -> "и")
        text = text.replace(
            Regex("$WB_START([\\p{L}\\p{N}]+)(\\s+\\1$WB_END)+", RegexOption.IGNORE_CASE),
            "$1"
        )

        // 4. Clean punctuation spacing
        text = cleanupSpacingAndPunctuation(text)

        // 5. Apply mode-specific formatting
        text = when (mode) {
            RefinementMode.CLEAN -> finalizeSentences(text, effectiveLang)
            RefinementMode.PROFESSIONAL -> polishProfessional(finalizeSentences(text, effectiveLang), effectiveLang)
            RefinementMode.BULLETS -> formatBullets(text, effectiveLang)
            RefinementMode.DEVELOPER -> applyDevFormatting(finalizeSentences(text, effectiveLang))
        }

        // 6. Enforce exact custom glossary casing
        text = applyGlossary(text, glossary)

        return text.trim()
    }

    private fun resolveSelfCorrections(input: String, includeBulgarian: Boolean): String {
        var text = input

        if (includeBulgarian) {
            val bgScratch = Regex(
                "(?:^|[.!?]\\s+)[^.!?]*?${WB_START}забрави това$WB_END[,\\s]*",
                RegexOption.IGNORE_CASE
            )
            text = bgScratch.replace(text) { match ->
                match.value.takeWhile { it == '.' || it == '!' || it == '?' || it == ' ' }
            }

            // "във вторник, всъщност не, в четвъртък" -> "в четвъртък"
            val bgPrepWordCorr = Regex(
                "(?:$WB_START(?:в|във|на|за|от|до|с|със)\\s+)?([\\p{L}\\p{N}:]+)\\s*[,;]?\\s+(?:всъщност не|чакай не|не не|по-скоро|искам да кажа)\\s*[,;:]?\\s+((?:(?:в|във|на|за|от|до|с|със)\\s+)?[\\p{L}\\p{N}:]+)",
                RegexOption.IGNORE_CASE
            )
            text = bgPrepWordCorr.replace(text) { m -> m.groupValues[2] }

            text = text.replace(
                Regex("$WB_START(?:всъщност не|чакай не|не не|искам да кажа)$WB_END\\s*[,;:]?\\s*", RegexOption.IGNORE_CASE),
                ""
            )
        }

        val scratchRegex = Regex(
            "(?:^|[.!?]\\s+)[^.!?]*?\\bscratch that\\b[,\\s]*",
            RegexOption.IGNORE_CASE
        )
        text = scratchRegex.replace(text) { match ->
            match.value.takeWhile { it == '.' || it == '!' || it == '?' || it == ' ' }
        }

        val markerWordCorrection = Regex(
            "\\b([A-Za-z0-9:]+)\\s*[,;]?\\s+(?:actually no|wait no|sorry no|no wait|or rather|i mean)\\s*[,;:]?\\s+([A-Za-z0-9:]+)",
            RegexOption.IGNORE_CASE
        )
        text = markerWordCorrection.replace(text) { m -> m.groupValues[2] }

        text = text.replace(
            Regex("\\b(?:actually no|wait no|sorry no|no wait|i mean)\\s*[,;:]?\\s*", RegexOption.IGNORE_CASE),
            ""
        )

        return text.trim()
    }

    private fun removeFillers(input: String, includeBulgarian: Boolean): String {
        var text = input

        if (includeBulgarian) {
            val bgPhrases = listOf("в смисъл", "как да кажа", "така да се каже")
            for (phrase in bgPhrases) {
                text = text.replace(
                    Regex("[,\\s]*$WB_START${Regex.escape(phrase)}$WB_END[,\\s]*", RegexOption.IGNORE_CASE),
                    " "
                )
            }
            text = text.replace(
                Regex("[,\\s]*$WB_START(?:ъ+|мм+|ам+|ее+|хмм+)$WB_END[,\\s]*", RegexOption.IGNORE_CASE),
                " "
            )
            text = text.replace(
                Regex(",\\s*(?:значи|нали|ами|такова)$WB_END\\s*(?=[,.!?]|$)", RegexOption.IGNORE_CASE),
                ""
            )
            text = text.replace(
                Regex("(^|[.!?]\\s+)(?:ами|значи|такова)$WB_END[,\\s]+", RegexOption.IGNORE_CASE),
                "$1"
            )
        }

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

        text = text.replace(
            Regex("[,\\s]*\\b(?:uh+|um+|er+|ah+|hmm+|erm+)\\b[,\\s]*", RegexOption.IGNORE_CASE),
            " "
        )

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

    private fun finalizeSentences(input: String, language: DictationLanguage): String {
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
        if (language == DictationLanguage.ENGLISH) {
            out = out.replace(Regex("\\bi\\b"), "I")
            out = out.replace(Regex("\\bi'"), "I'")
        }
        if (out.isNotEmpty() && out.last() !in listOf('.', '!', '?', ':')) {
            val isQuestion = if (language == DictationLanguage.BULGARIAN) {
                Regex(
                    "(?:^(?:какво|къде|кога|защо|как|кой|коя|кое|кои|дали|може ли|искаш ли|ще може ли)$WB_END|${WB_START}ли$WB_END)",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(out)
            } else {
                Regex(
                    "^(?:can|could|would|should|will|do|does|did|is|are|was|were|what|where|when|why|how|who)\\b",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(out)
            }
            out += if (isQuestion) "?" else "."
        }
        return out
    }

    private fun polishProfessional(input: String, language: DictationLanguage): String {
        if (language == DictationLanguage.BULGARIAN) return input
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

    private fun formatBullets(input: String, language: DictationLanguage): String {
        val splitRegex = if (language == DictationLanguage.BULGARIAN) {
            Regex("(?:[.!?]+\\s+|$WB_START(?:първо|второ|трето|също така|след това|после|накрая)$WB_END[,\\s]*)", RegexOption.IGNORE_CASE)
        } else {
            Regex("(?:[.!?]+\\s+|\\b(?:first|second|third|also|next|then|finally|and then)\\b[,\\s]*)", RegexOption.IGNORE_CASE)
        }
        val clauses = input
            .split(splitRegex)
            .map { cleanupSpacingAndPunctuation(it) }
            .filter { it.length > 2 }

        if (clauses.isEmpty()) return ""
        return clauses.joinToString("\n") { clause ->
            var capitalized = clause.replaceFirstChar { it.uppercaseChar() }
            if (language == DictationLanguage.ENGLISH) {
                capitalized = capitalized.replace(Regex("\\bi\\b"), "I")
            }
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
            text = text.replace(Regex("$WB_START${Regex.escape(clean)}$WB_END", RegexOption.IGNORE_CASE), clean)
        }
        return text
    }

    override fun release() = Unit
}
