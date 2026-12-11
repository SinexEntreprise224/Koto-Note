package com.example.domain.model

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class NameSimilarityMatch(
    val existingName: String,
    val similarityPercent: Int,
    val editDistance: Int,
    val isExactDuplicate: Boolean
)

object NameSimilarity {

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonAlphaNumRegex = Regex("[^a-z0-9\\s]")
    private val roman2Regex = Regex("\\bii\\b")
    private val roman3Regex = Regex("\\biii\\b")
    private val roman4Regex = Regex("\\biv\\b")
    private val multiSpaceRegex = Regex("\\s+")

    fun normalize(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        return nfd
            .replace(combiningMarksRegex, "")
            .replace("&", " and ")
            .replace("+", " ")
            .replace(nonAlphaNumRegex, " ")
            .replace(roman2Regex, "2")
            .replace(roman3Regex, "3")
            .replace(roman4Regex, "4")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    private fun consonantSkeleton(normalized: String): String {
        val collapsed = normalized.replace(" ", "")
        if (collapsed.length <= 3) return collapsed
        return buildString {
            var prev = '\u0000'
            for (ch in collapsed) {
                val mapped = when (ch) {
                    'y' -> 'i'
                    'k', 'q' -> 'c'
                    'z' -> 's'
                    'w' -> 'v'
                    else -> ch
                }
                if (mapped != prev) {
                    append(mapped)
                    prev = mapped
                }
            }
        }
    }

    fun damerauLevenshtein(aRaw: String, bRaw: String): Int {
        val a = if (aRaw.length > 80) aRaw.substring(0, 80) else aRaw
        val b = if (bRaw.length > 80) bRaw.substring(0, 80) else bRaw
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[n][m]
    }

    fun jaroWinkler(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        if (s1.isEmpty() || s2.isEmpty()) return 0.0

        val matchDist = max(s1.length, s2.length) / 2 - 1
        val s1Matches = BooleanArray(s1.length)
        val s2Matches = BooleanArray(s2.length)
        var matches = 0

        for (i in s1.indices) {
            val start = max(0, i - matchDist)
            val end = min(i + matchDist + 1, s2.length)
            for (j in start until end) {
                if (s2Matches[j] || s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0

        var t = 0
        var k = 0
        for (i in s1.indices) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) t++
            k++
        }
        val m = matches.toDouble()
        val jaro = ((m / s1.length) + (m / s2.length) + ((m - t / 2.0) / m)) / 3.0

        var prefix = 0
        for (i in 0 until min(4, min(s1.length, s2.length))) {
            if (s1[i] == s2[i]) prefix++ else break
        }
        return jaro + prefix * 0.1 * (1.0 - jaro)
    }

    fun evaluatePair(candidateRaw: String, existingRaw: String): NameSimilarityMatch? {
        val normA = normalize(candidateRaw)
        val normB = normalize(existingRaw)
        if (normA.isBlank() || normB.isBlank()) return null

        if (normA == normB) {
            return NameSimilarityMatch(
                existingName = existingRaw,
                similarityPercent = 100,
                editDistance = 0,
                isExactDuplicate = true
            )
        }

        val compactA = normA.replace(" ", "")
        val compactB = normB.replace(" ", "")
        if (compactA == compactB) {
            return NameSimilarityMatch(
                existingName = existingRaw,
                similarityPercent = 98,
                editDistance = 1,
                isExactDuplicate = true
            )
        }

        val editDist = damerauLevenshtein(normA, normB)
        val maxLen = max(normA.length, normB.length).coerceAtLeast(1)
        val minLen = min(normA.length, normB.length)
        val editSim = (1.0 - editDist.toDouble() / maxLen).coerceIn(0.0, 1.0)

        val skelA = consonantSkeleton(normA)
        val skelB = consonantSkeleton(normB)
        val skelDist = damerauLevenshtein(skelA, skelB)
        val skelSim = (1.0 - skelDist.toDouble() / max(skelA.length, skelB.length).coerceAtLeast(1)).coerceIn(0.0, 1.0)

        val jwSim = jaroWinkler(normA, normB)

        val stopWords = setOf("the", "le", "la", "les", "de", "du", "no", "of", "and", "et", "a")
        val tokensA = normA.split(' ').filter { it.isNotBlank() && it !in stopWords }.toSet()
        val tokensB = normB.split(' ').filter { it.isNotBlank() && it !in stopWords }.toSet()
        val tokenSim = if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            val inter = tokensA.intersect(tokensB).size.toDouble()
            val jaccard = inter / tokensA.union(tokensB).size.toDouble()
            val containment = inter / min(tokensA.size, tokensB.size).toDouble()
            if (containment >= 0.99 && min(tokensA.size, tokensB.size) >= 1 && abs(tokensA.size - tokensB.size) <= 2) {
                max(jaccard, 0.82)
            } else {
                jaccard * 0.7 + containment * 0.3
            }
        } else 0.0

        val combined = max(
            editSim * 0.42 + jwSim * 0.33 + max(tokenSim, skelSim) * 0.25,
            max(skelSim * 0.92, tokenSim * 0.95)
        ).coerceIn(0.0, 0.99)

        val pct = (combined * 100.0).roundToInt()

        val closeByEdits = (minLen >= 4 && editDist <= 2) || (minLen >= 8 && editDist <= 3)
        val closeByScore = pct >= 72
        if (!closeByScore && !closeByEdits) return null

        return NameSimilarityMatch(
            existingName = existingRaw,
            similarityPercent = pct.coerceAtLeast(if (closeByEdits) 75 else pct),
            editDistance = editDist,
            isExactDuplicate = false
        )
    }

    fun tokenOverlap(aRaw: String, bRaw: String): Double {
        val normA = normalize(aRaw)
        val normB = normalize(bRaw)
        if (normA.isBlank() || normB.isBlank()) return 0.0
        val tokensA = normA.split(' ').filter { it.isNotBlank() }.toSet()
        val tokensB = normB.split(' ').filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val inter = tokensA.intersect(tokensB).size.toDouble()
        val union = tokensA.union(tokensB).size.toDouble()
        val jaccard = inter / union
        val containment = inter / min(tokensA.size, tokensB.size).toDouble()
        return max(jaccard, containment * 0.9)
    }

    fun findClosestMatch(
        query: String,
        existingNames: Collection<String>,
        ignoreExactKey: String? = null
    ): NameSimilarityMatch? {
        val normIgnore = ignoreExactKey?.let { normalize(it) }
        return existingNames
            .asSequence()
            .filter { name ->
                val normExisting = normalize(name)
                normExisting.isNotBlank() && (normIgnore == null || normExisting != normIgnore)
            }
            .mapNotNull { evaluatePair(query, it) }
            .maxWithOrNull(
                compareBy<NameSimilarityMatch> { it.isExactDuplicate }
                    .thenBy { it.similarityPercent }
                    .thenByDescending { -it.editDistance }
            )
    }
}
