package com.example.data.recognition

import com.example.data.local.AnimeProfileEntity
import com.example.data.local.TrackEntity
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.NameSimilarity
import com.example.domain.model.WorkCategory

/**
 * Tracker silencieux (offscreen) empêchant tout animé ou œuvre enregistrée dans l'application
 * d'apparaître ou d'être enregistré comme artiste/chanteur, avec score probabiliste (seuil >= 75 %).
 */
object AnimeArtistExclusionTracker {

    const val DEFAULT_CONFIDENCE_THRESHOLD = 75

    private val workSuffixStripRegex = Regex(
        """(?i)\s*(?:[-:|~]\s*)?(?:original\s+soundtrack|soundtrack|ost|opening|ending|insert\s+song|themes?|music|season\s*\d+|saison\s*\d+|part\s*\d+|cour\s*\d+|final\s+season|the\s+final|the\s+movie|movie|film|ova|oad|special|s\d{1,2})\s*$"""
    )

    private val parenWorkTagRegex = Regex("""\([^)]*(?:season|saison|ost|opening|ending|tv|movie|film|ova|version)[^)]*\)""", RegexOption.IGNORE_CASE)
    private val bracketTagRegex = Regex("""\[[^]]*]""")
    private val multiSpaceRegex = Regex("""\s+""")
    private val trailingNumberOrPunctRegex = Regex("""[\s\-:~_]*\d{1,2}\s*$""")

    data class WorkMatchResult(
        val matchedDisplayName: String,
        val matchedCategory: WorkCategory,
        val confidencePercent: Int = 100,
        val reason: String = "exact"
    )

    internal fun letterHistogram(s: String): IntArray {
        val h = IntArray(64)
        for (ch in s) h[ch.code and 63]++
        return h
    }

    /** Vrai si les deux chaînes partagent assez de lettres pour qu'une similarité >= ~75 % reste possible. */
    private fun mayBeSimilar(a: IntArray, aLen: Int, b: IntArray, bLen: Int): Boolean {
        var common = 0
        for (i in 0 until 64) common += minOf(a[i], b[i])
        return common * 100 >= 60 * maxOf(aLen, bLen)
    }

    internal class WorkVariant(
        val text: String,
        val fold: String,
        val key: String,
        val tokens: List<String>,
        val compact: String
    ) {
        /** Histogramme de lettres (64 cases par hachage) pour écarter vite les noms sans lettres en commun. */
        val letters: IntArray = letterHistogram(compact)
    }

    internal class WorkIndexEntry(val name: String, val category: WorkCategory, val variants: List<WorkVariant>)

    data class WorkForbiddenCorpus(
        val exactLowerKeys: Set<String>,
        val normalizedKeys: Set<String>,
        val foldedKeys: Set<String>,
        val registeredWorks: List<Pair<String, WorkCategory>>
    ) {
        /**
         * Variantes (alias, forme repliée, jetons…) de chaque œuvre, calculées UNE fois par corpus au lieu d'être
         * recalculées pour chaque artiste testé : c'était ce qui rendait la liste des artistes très longue à apparaître.
         */
        internal val workIndex: List<WorkIndexEntry> by lazy(LazyThreadSafetyMode.PUBLICATION) {
            registeredWorks.map { (workName, category) ->
                val variants = (listOf(workName, stripWorkDecorations(workName)) +
                    V3NormalizationEngine.allKnownAliasesFor(workName))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .mapNotNull { wv ->
                        val wFold = V3NormalizationEngine.foldForComparison(wv)
                        val wNorm = NameSimilarity.normalize(wv)
                        val wKey = wFold.ifBlank { wNorm }
                        if (wKey.length < 3) return@mapNotNull null
                        WorkVariant(wv, wFold, wKey, tokenizeMeaningful(wKey), wKey.replace(" ", ""))
                    }
                WorkIndexEntry(workName, category, variants)
            }
        }

        companion object {
            val EMPTY = WorkForbiddenCorpus(
                exactLowerKeys = emptySet(),
                normalizedKeys = emptySet(),
                foldedKeys = emptySet(),
                registeredWorks = emptyList()
            )
        }
    }

    fun buildCorpus(
        workProfiles: List<AnimeProfileEntity>,
        tracks: List<TrackEntity> = emptyList(),
        extraWorkNames: Collection<String> = emptyList()
    ): WorkForbiddenCorpus {
        val exactLower = HashSet<String>(workProfiles.size * 4 + 16)
        val normalized = HashSet<String>(workProfiles.size * 4 + 16)
        val folded = HashSet<String>(workProfiles.size * 4 + 16)
        val canonicalList = linkedMapOf<String, Pair<String, WorkCategory>>()

        fun addWorkEntry(rawName: String?, category: WorkCategory) {
            val clean = rawName?.trim()?.takeIf { it.isNotBlank() } ?: return
            val lower = clean.lowercase()
            canonicalList.putIfAbsent(lower, clean to category)

            val variants = linkedSetOf<String>()
            variants.add(clean)
            variants.addAll(V3NormalizationEngine.allKnownAliasesFor(clean))
            val stripped = stripWorkDecorations(clean)
            if (stripped.length >= 3) {
                variants.add(stripped)
                variants.addAll(V3NormalizationEngine.allKnownAliasesFor(stripped))
            }

            variants.forEach { variant ->
                val vl = variant.trim().lowercase()
                if (vl.isNotBlank()) exactLower.add(vl)
                val norm = NameSimilarity.normalize(variant)
                if (norm.isNotBlank()) normalized.add(norm)
                val fold = V3NormalizationEngine.foldForComparison(variant)
                if (fold.isNotBlank()) folded.add(fold)
            }
        }

        workProfiles.forEach { profile ->
            addWorkEntry(profile.displayName, profile.workCategory)
            addWorkEntry(profile.normalizedKey, profile.workCategory)
        }
        tracks.forEach { track ->
            track.animeTitle?.takeIf { it.isNotBlank() }?.let {
                addWorkEntry(it, WorkCategory.ANIME)
            }
            track.ostWorkTitle?.takeIf { it.isNotBlank() }?.let {
                val cat = when {
                    track.ostWorkType.equals("Film", ignoreCase = true) -> WorkCategory.FILM
                    track.ostWorkType.equals("Série", ignoreCase = true) ||
                        track.ostWorkType.equals("Série TV", ignoreCase = true) -> WorkCategory.SERIES
                    else -> WorkCategory.ANIME
                }
                addWorkEntry(it, cat)
            }
        }
        extraWorkNames.forEach { name ->
            addWorkEntry(name, WorkCategory.ANIME)
        }

        return WorkForbiddenCorpus(
            exactLowerKeys = exactLower,
            normalizedKeys = normalized,
            foldedKeys = folded,
            registeredWorks = canonicalList.values.toList()
        )
    }

    /**
     * Évalue en pourcentage (0..100) la probabilité qu'un nom d'artiste corresponde à un animé ou une œuvre
     * déjà enregistrée dans l'application, en tenant compte des alias, variantes saisonnières, sous-titres et fautes.
     */
    fun scoreArtistAsWorkConfidence(
        candidateArtist: String?,
        corpus: WorkForbiddenCorpus,
        associatedTracks: List<TrackEntity> = emptyList()
    ): WorkMatchResult? {
        val clean = candidateArtist?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (corpus.registeredWorks.isEmpty()) return null

        val stripped = stripWorkDecorations(clean)
        val candForms = listOf(clean, stripped)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        // 1. Exact, normalized, folded, or known V3 alias hit -> 94..100%
        for ((idx, form) in candForms.withIndex()) {
            val lower = form.lowercase()
            val norm = NameSimilarity.normalize(form)
            val fold = V3NormalizationEngine.foldForComparison(form)

            if (lower in corpus.exactLowerKeys ||
                (norm.isNotBlank() && norm in corpus.normalizedKeys) ||
                (fold.isNotBlank() && fold in corpus.foldedKeys)
            ) {
                val matched = corpus.registeredWorks.firstOrNull { (workName, _) ->
                    val wVariants = (listOf(workName, stripWorkDecorations(workName)) +
                        V3NormalizationEngine.allKnownAliasesFor(workName)).distinct()
                    wVariants.any { wv ->
                        val wLower = wv.lowercase()
                        val wNorm = NameSimilarity.normalize(wv)
                        val wFold = V3NormalizationEngine.foldForComparison(wv)
                        lower == wLower ||
                            (norm.isNotBlank() && norm == wNorm) ||
                            (fold.isNotBlank() && fold == wFold)
                    }
                } ?: corpus.registeredWorks.first()
                val score = if (idx == 0) 100 else 94
                return WorkMatchResult(
                    matchedDisplayName = matched.first,
                    matchedCategory = matched.second,
                    confidencePercent = score,
                    reason = if (idx == 0) "exact_or_alias" else "suffix_stripped_exact"
                )
            }
        }

        val candBase = stripped.ifBlank { clean }
        val candNorm = NameSimilarity.normalize(candBase)
        val candFold = V3NormalizationEngine.foldForComparison(candBase)
        if (candFold.length < 3 && candNorm.length < 3) return null

        val candTokens = tokenizeMeaningful(candFold.ifBlank { candNorm })
        val candCompact = (candFold.ifBlank { candNorm }).replace(" ", "")
        val candLetters = letterHistogram(candCompact)

        // Contextual signal boost from tracks tied to this suspicious artist
        val hasAnimeContextOnTracks = associatedTracks.isNotEmpty() && associatedTracks.any { t ->
            t.animeThemeType == AnimeThemeType.OPENING ||
                t.animeThemeType == AnimeThemeType.ENDING ||
                !t.animeTitle.isNullOrBlank()
        }

        var bestResult: WorkMatchResult? = null

        for (entry in corpus.workIndex) {
            val workName = entry.name
            val category = entry.category

            for (variant in entry.variants) {
                val wv = variant.text
                val wFold = variant.fold
                val wTokens = variant.tokens
                val wCompact = variant.compact

                var score = 0
                var reason = ""

                // Compact equal ignoring spaces (e.g. "OnePiece" vs "One Piece")
                if (candCompact.length >= 5 && candCompact == wCompact) {
                    score = 96
                    reason = "compact_match"
                }

                // Prefix / super-title match (e.g. "Naruto" for "Naruto Shippuden", "Demon Slayer Kimetsu" for "Demon Slayer")
                if (score < 90 && candTokens.isNotEmpty() && wTokens.isNotEmpty()) {
                    val sharedTokens = candTokens.intersect(wTokens.toSet())
                    val minSize = minOf(candTokens.size, wTokens.size)
                    val maxSize = maxOf(candTokens.size, wTokens.size)

                    val workContainedInCand = wTokens.all { it in candTokens } &&
                        (wTokens.size >= 2 || wCompact.length >= 6)
                    val candContainedInWork = candTokens.all { it in wTokens } &&
                        (candTokens.size >= 2 || candCompact.length >= 6)

                    if (workContainedInCand) {
                        val ratioBonus = ((minSize.toDouble() / maxSize) * 14).toInt()
                        val computed = (78 + ratioBonus).coerceAtMost(93)
                        if (computed > score) {
                            score = computed
                            reason = "work_contained_in_artist"
                        }
                    } else if (candContainedInWork) {
                        val ratio = minSize.toDouble() / maxSize
                        // Avoid matching single generic 4-char token of a 3-word anime unless context confirms
                        if (ratio >= 0.49 || candCompact.length >= 6) {
                            val computed = (74 + (ratio * 16).toInt()).coerceAtMost(91)
                            if (computed > score) {
                                score = computed
                                reason = "artist_prefix_of_work"
                            }
                        }
                    } else if (sharedTokens.size >= 2) {
                        val jaccard = sharedTokens.size.toDouble() / candTokens.union(wTokens).size
                        val computed = (58 + (jaccard * 35).toInt()).coerceAtMost(89)
                        if (computed > score) {
                            score = computed
                            reason = "multi_token_overlap"
                        }
                    }
                }

                // Fuzzy orthographic similarity (catches typos like Shippuuden, Kiojin, Kimetsu no Yaba)
                // Élagage : une ressemblance orthographique >= 75 % exige des longueurs comparables ; on évite ainsi
                // des milliers de comparaisons Jaro-Winkler/Levenshtein inutiles (artiste × œuvre × alias).
                if (candCompact.length >= 5 && wCompact.length >= 5 &&
                    minOf(candCompact.length, wCompact.length) * 100 >= 55 * maxOf(candCompact.length, wCompact.length) &&
                    mayBeSimilar(candLetters, candCompact.length, variant.letters, wCompact.length)
                ) {
                    val eval = NameSimilarity.evaluatePair(candBase, wv)
                    if (eval != null && eval.similarityPercent > score) {
                        score = eval.similarityPercent
                        reason = "fuzzy_similarity"
                    }
                    val jw = (NameSimilarity.jaroWinkler(candFold, wFold) * 100).toInt()
                    val tOverlap = (NameSimilarity.tokenOverlap(candFold, wFold) * 100).toInt()
                    val blended = ((jw * 0.55) + (tOverlap * 0.45)).toInt()
                    if (blended > score && minOf(candTokens.size, wTokens.size) >= 1 &&
                        (candTokens.size == wTokens.size || minOf(candCompact.length, wCompact.length) >= 6)
                    ) {
                        score = blended
                        reason = "jw_token_blend"
                    }
                }

                if (score > 0 && hasAnimeContextOnTracks) {
                    val contextHit = associatedTracks.any { t ->
                        val tAnime = t.animeTitle?.trim().orEmpty()
                        tAnime.equals(workName, ignoreCase = true) ||
                            V3NormalizationEngine.foldForComparison("${t.fileName} ${t.folderPath}")
                                .contains(wFold.takeIf { it.length >= 4 } ?: "")
                    }
                    if (contextHit) {
                        score = (score + 10).coerceAtMost(98)
                    }
                }

                if (score > (bestResult?.confidencePercent ?: 0)) {
                    bestResult = WorkMatchResult(
                        matchedDisplayName = workName,
                        matchedCategory = category,
                        confidencePercent = score.coerceIn(0, 100),
                        reason = reason
                    )
                }
            }
        }

        return bestResult
    }

    fun findMatchingRegisteredWork(
        candidateArtist: String?,
        corpus: WorkForbiddenCorpus,
        minConfidencePercent: Int = DEFAULT_CONFIDENCE_THRESHOLD,
        associatedTracks: List<TrackEntity> = emptyList()
    ): WorkMatchResult? {
        val scored = scoreArtistAsWorkConfidence(candidateArtist, corpus, associatedTracks) ?: return null
        return scored.takeIf { it.confidencePercent >= minConfidencePercent }
    }

    fun isBlockedAnimeAsArtist(
        candidateArtist: String?,
        corpus: WorkForbiddenCorpus,
        minConfidencePercent: Int = DEFAULT_CONFIDENCE_THRESHOLD,
        associatedTracks: List<TrackEntity> = emptyList()
    ): Boolean = findMatchingRegisteredWork(
        candidateArtist = candidateArtist,
        corpus = corpus,
        minConfidencePercent = minConfidencePercent,
        associatedTracks = associatedTracks
    ) != null

    /**
     * If a track's artist field mistakenly holds a registered Anime/Work title (>= threshold%), clears `artist`
     * (and preserves/populates `animeTitle` or `ostWorkTitle` if missing). Returns null if clean.
     */
    fun sanitizeTrackIfArtistIsWork(
        track: TrackEntity,
        corpus: WorkForbiddenCorpus,
        minConfidencePercent: Int = DEFAULT_CONFIDENCE_THRESHOLD
    ): TrackEntity? {
        if (track.artist.isBlank()) return null
        val match = findMatchingRegisteredWork(
            candidateArtist = track.artist,
            corpus = corpus,
            minConfidencePercent = minConfidencePercent,
            associatedTracks = listOf(track)
        ) ?: return null
        val needsWorkFill = track.animeTitle.isNullOrBlank() && track.ostWorkTitle.isNullOrBlank()
        return when {
            needsWorkFill && match.matchedCategory == WorkCategory.ANIME -> track.copy(
                artist = "",
                animeTitle = match.matchedDisplayName
            )
            needsWorkFill -> track.copy(
                artist = "",
                ostWorkTitle = match.matchedDisplayName,
                ostWorkType = match.matchedCategory.singularFr
            )
            else -> track.copy(artist = "")
        }
    }

    private fun stripWorkDecorations(raw: String): String {
        var cur = raw.trim()
        repeat(3) {
            val next = cur
                .replace(parenWorkTagRegex, " ")
                .replace(bracketTagRegex, " ")
                .replace(workSuffixStripRegex, "")
                .replace(multiSpaceRegex, " ")
                .trim()
            if (next == cur) return@repeat
            cur = next
        }
        val noTrailingNum = cur.replace(trailingNumberOrPunctRegex, "").trim()
        return if (noTrailingNum.length >= 4 && cur.length > noTrailingNum.length) {
            noTrailingNum
        } else {
            cur
        }
    }

    private fun tokenizeMeaningful(folded: String): List<String> =
        folded.split(' ')
            .map { it.trim() }
            .filter { it.length >= 2 || (it.length == 1 && it[0].isDigit()) }
}
