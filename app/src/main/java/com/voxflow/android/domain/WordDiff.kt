package com.voxflow.android.domain

enum class DiffOp {
    EQUAL,
    DELETE,
    INSERT
}

data class DiffToken(
    val text: String,
    val op: DiffOp
)

object WordDiff {

    private val whitespaceRegex = Regex("\\s+")

    fun tokenize(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(whitespaceRegex)
    }

    /**
     * Computes a word-level diff using Longest Common Subsequence (LCS).
     * Caps DP matrix size for very long transcripts by diffing changed middle slices.
     */
    fun diff(original: String, refined: String): List<DiffToken> {
        val a = tokenize(original)
        val b = tokenize(refined)
        if (a.isEmpty() && b.isEmpty()) return emptyList()
        if (a.isEmpty()) return b.map { DiffToken(it, DiffOp.INSERT) }
        if (b.isEmpty()) return a.map { DiffToken(it, DiffOp.DELETE) }

        // Trim common prefix and suffix to keep DP matrix tiny on typical dictations
        var prefixLen = 0
        val minLen = minOf(a.size, b.size)
        while (prefixLen < minLen && a[prefixLen] == b[prefixLen]) {
            prefixLen++
        }

        var suffixLen = 0
        while (
            suffixLen < (minLen - prefixLen) &&
            a[a.size - 1 - suffixLen] == b[b.size - 1 - suffixLen]
        ) {
            suffixLen++
        }

        val prefixTokens = a.subList(0, prefixLen).map { DiffToken(it, DiffOp.EQUAL) }
        val suffixTokens = if (suffixLen > 0) {
            a.subList(a.size - suffixLen, a.size).map { DiffToken(it, DiffOp.EQUAL) }
        } else {
            emptyList()
        }

        val midA = a.subList(prefixLen, a.size - suffixLen)
        val midB = b.subList(prefixLen, b.size - suffixLen)

        if (midA.isEmpty() && midB.isEmpty()) {
            return prefixTokens + suffixTokens
        }

        // Guard memory if someone dictates an unusually huge monologue (> 400 changed words)
        if (midA.size.toLong() * midB.size.toLong() > 160_000L) {
            return prefixTokens +
                midA.map { DiffToken(it, DiffOp.DELETE) } +
                midB.map { DiffToken(it, DiffOp.INSERT) } +
                suffixTokens
        }

        val n = midA.size
        val m = midB.size
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (midA[i] == midB[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val middleTokens = mutableListOf<DiffToken>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                midA[i] == midB[j] -> {
                    middleTokens.add(DiffToken(midA[i], DiffOp.EQUAL))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    middleTokens.add(DiffToken(midA[i], DiffOp.DELETE))
                    i++
                }
                else -> {
                    middleTokens.add(DiffToken(midB[j], DiffOp.INSERT))
                    j++
                }
            }
        }
        while (i < n) {
            middleTokens.add(DiffToken(midA[i++], DiffOp.DELETE))
        }
        while (j < m) {
            middleTokens.add(DiffToken(midB[j++], DiffOp.INSERT))
        }

        return prefixTokens + middleTokens + suffixTokens
    }
}
