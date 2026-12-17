package com.koanoto.app.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight, zero-dependency fuzzy search and Damerau-Levenshtein similarity engine.
 * Powers both typo-tolerant Discover fallback ranking and offline in-show episode search.
 */
object FuzzySearch {

    private val NON_ALNUM = Regex("[^\\p{L}\\p{Nd}\\s]+")
    private val WHITESPACE = Regex("\\s+")

    fun normalize(text: String): String = text
        .lowercase(Locale.US)
        .replace(NON_ALNUM, " ")
        .replace(WHITESPACE, " ")
        .trim()

    /**
     * Optimal String Alignment (Damerau-Levenshtein) edit distance supporting single-character
     * insertions, deletions, substitutions, and adjacent transpositions (e.g. "kawsaki" <-> "kawasaki").
     */
    fun editDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m
        if (a == b) return 0

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        for (i in 1..m) {
            val ca = a[i - 1]
            for (j in 1..n) {
                val cb = b[j - 1]
                val cost = if (ca == cb) 0 else 1
                var best = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[m][n]
    }

    private fun maxAllowedEdits(len: Int): Int = when {
        len <= 2 -> 0
        len <= 5 -> 1
        len <= 9 -> 2
        else -> 3
    }

    /**
     * Scores how closely [query] matches candidate [primaryField] (e.g. title) and optional
     * [secondaryFields] (e.g. author, genre, summary). Returns 0.0 (no match) to 1.0 (exact).
     */
    fun scoreMatch(query: String, primaryField: String, vararg secondaryFields: String): Double {
        val nq = normalize(query)
        if (nq.isBlank()) return 0.0

        val nPrimary = normalize(primaryField)
        if (nPrimary == nq) return 1.0
        if (nPrimary.startsWith(nq)) return 0.97
        if (nPrimary.contains(nq)) return 0.94

        val nSecondaries = secondaryFields.map(::normalize).filter { it.isNotBlank() }
        if (nSecondaries.any { it.contains(nq) }) return 0.86

        val qTokens = nq.split(' ').filter { it.isNotBlank() }
        if (qTokens.isEmpty()) return 0.0

        val primaryWords = nPrimary.split(' ').filter { it.isNotBlank() }
        val secondaryWords = nSecondaries.flatMap { it.split(' ') }.filter { it.isNotBlank() }

        var totalScore = 0.0
        var matchedTokens = 0

        for (qt in qTokens) {
            val bestPrimary = bestTokenSimilarity(qt, primaryWords)
            val bestSecondary = if (bestPrimary >= 0.9) 0.0 else bestTokenSimilarity(qt, secondaryWords) * 0.88
            val best = max(bestPrimary, bestSecondary)
            if (best >= 0.5) {
                matchedTokens++
                totalScore += best
            }
        }

        if (matchedTokens == 0) {
            // Check full-string edit distance for single-word merged typos (e.g. "darknetdiaries" vs "darknet diaries")
            val compactQ = nq.replace(" ", "")
            val compactP = nPrimary.replace(" ", "")
            if (compactQ.length >= 4 && compactP.isNotBlank()) {
                val dist = editDistance(compactQ, compactP.take(compactQ.length + 2))
                if (dist <= maxAllowedEdits(compactQ.length)) {
                    return (1.0 - dist.toDouble() / max(compactQ.length, 1)).coerceIn(0.0, 0.85)
                }
            }
            return 0.0
        }

        val coverage = matchedTokens.toDouble() / qTokens.size.toDouble()
        return (totalScore / qTokens.size.toDouble()) * (0.55 + 0.45 * coverage)
    }

    private fun bestTokenSimilarity(queryToken: String, words: List<String>): Double {
        if (words.isEmpty()) return 0.0
        var best = 0.0
        val maxEdits = maxAllowedEdits(queryToken.length)
        for (w in words) {
            if (w == queryToken) return 1.0
            if (w.startsWith(queryToken)) {
                best = max(best, 0.93)
                continue
            }
            if (queryToken.length >= 3 && w.contains(queryToken)) {
                best = max(best, 0.86)
                continue
            }
            if (maxEdits > 0 && kotlin.math.abs(w.length - queryToken.length) <= maxEdits + 1) {
                val dist = editDistance(queryToken, w)
                if (dist <= maxEdits) {
                    val sim = 1.0 - (dist.toDouble() / max(queryToken.length, w.length).toDouble()) * 0.85
                    best = max(best, sim)
                } else if (w.length > queryToken.length + 1) {
                    // Prefix fuzzy match: e.g. "kawaski" vs "kawasakimotorcycles"
                    val pDist = editDistance(queryToken, w.take(queryToken.length + 1))
                    if (pDist <= maxEdits) {
                        val sim = 0.85 - (pDist.toDouble() / queryToken.length.toDouble()) * 0.75
                        best = max(best, sim)
                    }
                }
            }
        }
        return best
    }

    /** Offline typo-tolerant filter for searching episodes within a followed podcast. */
    fun matchesEpisode(query: String, title: String, summary: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return true
        return scoreMatch(trimmed, title, summary) >= 0.56
    }

    /**
     * Generates up to 3 relaxed fallback queries to recover from misspellings when Apple's strict
     * iTunes endpoint returns zero or very few results.
     */
    fun generateRelaxedQueries(query: String): List<String> {
        val norm = normalize(query)
        if (norm.length < 3) return emptyList()
        val out = LinkedHashSet<String>()
        val words = norm.split(' ').filter { it.isNotBlank() }

        if (words.size >= 2) {
            // Try longest individual words (often one word is spelled right while another has a typo)
            val byLen = words.filter { it.length >= 3 }.sortedByDescending { it.length }
            byLen.take(2).forEach { out.add(it) }
            // Also try dropping the last word if 3+ words
            if (words.size >= 3) {
                out.add(words.dropLast(1).joinToString(" "))
            }
        } else {
            val w = words.first()
            // Prefix trim catches typos in the second half (e.g. "kawaski" -> "kawas", "acqired" -> "acqi")
            if (w.length >= 6) out.add(w.take(4))
            else if (w.length == 5) out.add(w.take(3))
            // Suffix trim catches typos in the first 1-2 characters (e.g. "zuzuki" -> "zuki")
            if (w.length >= 5) out.add(w.takeLast(min(4, w.length - 1)))
        }

        out.remove(norm)
        return out.filter { it.length >= 3 }.take(3)
    }
}
