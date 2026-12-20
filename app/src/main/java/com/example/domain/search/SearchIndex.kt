package com.example.domain.search

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * Pliage de texte pour la recherche : minuscules, accents latins retirés, formes pleine largeur
 * ramenées en ASCII (NFKD), ponctuation → espace. Contrairement à `NameSimilarity.normalize`
 * (réservé à la reconnaissance), les scripts CJK/kana/hangul sont CONSERVÉS.
 */
object SearchFold {
    fun fold(raw: String): String {
        if (raw.isEmpty()) return ""
        val src = Normalizer.normalize(raw, Normalizer.Form.NFKD)
        val sb = StringBuilder(src.length)
        var lastWasLatin = false
        var pendingSpace = false
        for (ch in src) {
            val type = Character.getType(ch)
            if (type == Character.NON_SPACING_MARK.toInt()) {
                // Accent sur lettre latine : ignoré. Voyelle sonore kana / hangul : conservée.
                if (!lastWasLatin) sb.append(ch)
                continue
            }
            if (Character.isLetterOrDigit(ch)) {
                if (pendingSpace && sb.isNotEmpty()) sb.append(' ')
                pendingSpace = false
                sb.append(Character.toLowerCase(ch))
                lastWasLatin = ch.code < 0x250
            } else {
                pendingSpace = true
                lastWasLatin = false
            }
        }
        return sb.toString()
    }
}

class SearchField(rawText: String, val weight: Int) {
    val text: String = SearchFold.fold(rawText)
    val tokens: Array<String> = if (text.isEmpty()) emptyArray() else text.split(' ').toTypedArray()
}

data class SearchHit<T>(val item: T, val score: Int)

/**
 * Index de recherche pré-calculé : on plie chaque champ UNE fois à la construction ; une requête
 * ne fait ensuite que des comparaisons de chaînes (aucune regex, aucune allocation par candidat).
 *
 * Score (0–100) : exact 100 · préfixe 94 · début de mot 90 · sous-chaîne 82 ·
 * tous les mots retrouvés (même sur des champs différents) ≤ 78 · faute de frappe tolérée ≈ 60.
 */
class SearchIndex<T>(
    val items: List<T>,
    private val docs: List<Array<SearchField>>
) {
    fun search(query: String, minScore: Int = DEFAULT_MIN_SCORE, limit: Int = Int.MAX_VALUE): List<SearchHit<T>> {
        val scores = scoreAll(query, minScore) ?: return emptyList()
        val hits = ArrayList<SearchHit<T>>()
        for (i in scores.indices) if (scores[i] >= minScore) hits.add(SearchHit(items[i], scores[i]))
        hits.sortByDescending { it.score }
        return if (hits.size > limit) hits.subList(0, limit) else hits
    }

    /** Filtre en conservant l'ordre d'origine (listes triées par l'utilisateur). */
    fun filterKeepOrder(query: String, minScore: Int = DEFAULT_MIN_SCORE): List<T> {
        val scores = scoreAll(query, minScore) ?: return items
        val out = ArrayList<T>()
        for (i in scores.indices) if (scores[i] >= minScore) out.add(items[i])
        return out
    }

    /** `null` = requête vide (tout passe). */
    private fun scoreAll(query: String, minScore: Int): IntArray? {
        val q = SearchFold.fold(query)
        if (q.isEmpty()) return null
        val qTokens = q.split(' ').toTypedArray()
        val out = IntArray(docs.size)
        for (i in docs.indices) out[i] = scoreDoc(docs[i], q, qTokens)
        return out
    }

    private fun scoreDoc(fields: Array<SearchField>, q: String, qTokens: Array<String>): Int {
        var best = 0
        for (f in fields) {
            val t = f.text
            if (t.isEmpty()) continue
            val s = when {
                t == q -> 100
                t.startsWith(q) -> 94
                t.contains(" $q") -> 90
                t.contains(q) -> 82
                else -> 0
            }
            if (s > 0) best = maxOf(best, s * f.weight / 100)
        }
        if (best >= 90) return best

        // Tous les mots de la requête doivent être retrouvés (champs éventuellement différents).
        var sum = 0
        for (qt in qTokens) {
            val ts = tokenScore(fields, qt)
            if (ts == 0) return best
            sum += ts
        }
        val cross = sum / qTokens.size * 78 / 100
        return maxOf(best, cross)
    }

    private fun tokenScore(fields: Array<SearchField>, qt: String): Int {
        var best = 0
        for (f in fields) {
            val w = f.weight
            for (tok in f.tokens) {
                val s = when {
                    tok == qt -> 100
                    tok.startsWith(qt) -> 92
                    else -> 0
                }
                if (s > 0) best = maxOf(best, s * w / 100)
            }
            if (best < 78 && qt.length >= 3 && f.text.contains(qt)) best = maxOf(best, 78 * w / 100)
        }
        if (best > 0) return best
        if (qt.length < 4) return 0
        val maxDist = if (qt.length <= 7) 1 else 2
        for (f in fields) {
            for (tok in f.tokens) {
                if (abs(tok.length - qt.length) > maxDist || tok[0] != qt[0]) continue
                if (boundedEdit(qt, tok, maxDist) <= maxDist) best = maxOf(best, 60 * f.weight / 100)
            }
        }
        return best
    }

    companion object {
        const val DEFAULT_MIN_SCORE = 45

        fun <T> build(items: List<T>, fields: (T) -> List<Pair<String?, Int>>): SearchIndex<T> {
            val docs = ArrayList<Array<SearchField>>(items.size)
            for (item in items) {
                val raw = fields(item)
                val arr = ArrayList<SearchField>(raw.size)
                for ((text, weight) in raw) if (!text.isNullOrBlank()) arr.add(SearchField(text, weight))
                docs.add(arr.toTypedArray())
            }
            return SearchIndex(items, docs)
        }

        /** Distance d'édition (OSA, transpositions incluses) avec abandon dès que `max` est dépassé. */
        internal fun boundedEdit(a: String, b: String, max: Int): Int {
            val n = a.length
            val m = b.length
            if (abs(n - m) > max) return max + 1
            var prev2 = IntArray(m + 1)
            var prev = IntArray(m + 1) { it }
            var cur = IntArray(m + 1)
            for (i in 1..n) {
                cur[0] = i
                var rowMin = cur[0]
                for (j in 1..m) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var v = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = min(v, prev2[j - 2] + 1)
                    cur[j] = v
                    if (v < rowMin) rowMin = v
                }
                if (rowMin > max) return max + 1
                val t = prev2; prev2 = prev; prev = cur; cur = t
            }
            return prev[m]
        }
    }
}

/** Réutilise l'index tant que la liste source est la même instance (évite de le reconstruire à chaque frappe). */
class SearchIndexCache<T> {
    private var source: List<T>? = null
    private var index: SearchIndex<T>? = null

    @Synchronized
    fun get(items: List<T>, builder: (List<T>) -> SearchIndex<T>): SearchIndex<T> {
        val cached = index
        if (cached != null && source === items) return cached
        return builder(items).also { source = items; index = it }
    }
}
