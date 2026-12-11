package com.example.data.duplicates

import com.example.data.local.TrackEntity
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.DuplicateCategory
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.NameSimilarity
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.WorkCategory
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object DuplicateAnalyzer {

    private val distinctVersionRegex = Regex(
        "\\b(tv\\s*size|tv\\s*ver|short\\s*ver|full\\s*ver|instrumental|off\\s*vocal|karaoke|remaster(ed)?|live|acoustic|remix|nightcore|slowed|sped\\s*up|piano\\s*ver|orchestral|demo|8d)\\b",
        RegexOption.IGNORE_CASE
    )

    fun extractVersionTag(track: TrackEntity): String? {
        val text = "${track.title} ${track.fileName}"
        return distinctVersionRegex.find(text)?.value?.lowercase()?.trim()
    }

    fun analyze(
        tracks: List<TrackEntity>,
        hashResolver: (String) -> String
    ): List<DuplicateGroup> {
        if (tracks.size < 2) return emptyList()
        val groups = mutableListOf<DuplicateGroup>()
        val assignedIds = mutableSetOf<Long>()

        // 1. Exact duplicates: group by sizeBytes first, then confirm with full SHA-256
        val bySize = tracks.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }.filterValues { it.size > 1 }
        bySize.values.forEach { sameSizeList ->
            val byFullHash = sameSizeList.groupBy { track ->
                track.fullHash.ifBlank { runCatching { hashResolver(track.contentUri) }.getOrDefault("") }
            }.filterKeys { it.isNotBlank() }.filterValues { it.size > 1 }

            byFullHash.forEach { (hash, dupes) ->
                dupes.forEach { assignedIds.add(it.id) }
                groups.add(
                    DuplicateGroup(
                        id = "exact_$hash",
                        category = DuplicateCategory.EXACT_DUPLICATE,
                        title = dupes.first().title.ifBlank { dupes.first().fileName },
                        subtitle = "${dupes.size} copies binaires identiques (${dupes.first().format})",
                        tracks = dupes.sortedByDescending { it.bitrateKbps }
                    )
                )
            }
        }

        // 2. Group remaining by identical normalized core title + artist
        val remainingAfterExact = tracks.filter { it.id !in assignedIds }
        val byNormalizedSong = remainingAfterExact.groupBy { track ->
            val cleanTitle = normalizeTitleForGrouping(track.title.ifBlank { track.fileName.substringBeforeLast('.') })
            val cleanArtist = track.artist.lowercase().trim()
            "$cleanTitle|$cleanArtist"
        }.filterKeys { !it.startsWith("|") }.filterValues { it.size > 1 }

        val distinctVersionGroupByTrackId = mutableMapOf<Long, String>()
        byNormalizedSong.forEach { (key, candidates) ->
            val versionTags = candidates.map { extractVersionTag(it) }.distinct()
            val minDur = candidates.minOfOrNull { it.durationMs } ?: 0L
            val maxDur = candidates.maxOfOrNull { it.durationMs } ?: 0L
            val largeDurationGap = minDur > 0L && maxDur - minDur > 15_000L

            if (versionTags.size > 1 || largeDurationGap) {
                candidates.forEach { distinctVersionGroupByTrackId[it.id] = key }
                groups.add(
                    DuplicateGroup(
                        id = "version_$key",
                        category = DuplicateCategory.DISTINCT_VERSION,
                        title = candidates.first().title,
                        subtitle = "Versions musicales distinctes détectées (${candidates.size} variantes)",
                        tracks = candidates.sortedByDescending { it.durationMs }
                    )
                )
            } else {
                candidates.forEach { assignedIds.add(it.id) }
                groups.add(
                    DuplicateGroup(
                        id = "variant_$key",
                        category = DuplicateCategory.FORMAT_QUALITY_VARIANT,
                        title = candidates.first().title,
                        subtitle = "${candidates.size} fichiers en formats ou débits différents",
                        tracks = candidates.sortedWith(
                            compareByDescending<TrackEntity> { it.format == "FLAC" || it.format == "WAV" }
                                .thenByDescending { it.bitrateKbps }
                                .thenByDescending { it.sizeBytes }
                        )
                    )
                )
            }
        }

        // 3. Technical + Fuzzy Name Proximity probable duplicates on remaining tracks
        val remainingForFuzzy = tracks.filter { it.id !in assignedIds }
        if (remainingForFuzzy.size >= 2) {
            val cleanTitles = remainingForFuzzy.associate { t ->
                t.id to normalizeTitleForGrouping(t.title.ifBlank { t.fileName.substringBeforeLast('.') })
            }
            val cleanArtists = remainingForFuzzy.associate { t ->
                t.id to NameSimilarity.normalize(t.artist)
            }
            val parent = IntArray(remainingForFuzzy.size) { it }
            fun find(x: Int): Int {
                var r = x
                while (parent[r] != r) r = parent[r]
                var c = x
                while (parent[c] != r) {
                    val nxt = parent[c]
                    parent[c] = r
                    c = nxt
                }
                return r
            }
            fun union(a: Int, b: Int) {
                val ra = find(a)
                val rb = find(b)
                if (ra != rb) parent[rb] = ra
            }

            val pairBestScore = mutableMapOf<Int, Int>()
            for (i in remainingForFuzzy.indices) {
                val a = remainingForFuzzy[i]
                val titleA = cleanTitles[a.id].orEmpty()
                if (titleA.length < 2) continue
                val artistA = cleanArtists[a.id].orEmpty()
                val verA = extractVersionTag(a)

                for (j in i + 1 until remainingForFuzzy.size) {
                    val b = remainingForFuzzy[j]
                    val dvA = distinctVersionGroupByTrackId[a.id]
                    if (dvA != null && dvA == distinctVersionGroupByTrackId[b.id]) continue
                    val titleB = cleanTitles[b.id].orEmpty()
                    if (titleB.length < 2) continue
                    val verB = extractVersionTag(b)
                    // Never mark explicitly distinct versions (TV Size vs Full, Instrumental vs Normal) as duplicates
                    if (verA != verB && (verA != null || verB != null)) continue

                    // Duration guardrail (must be within 7s if both known)
                    if (a.durationMs > 0L && b.durationMs > 0L && abs(a.durationMs - b.durationMs) > 7_000L) {
                        continue
                    }

                    val sameSignature = a.audioSignature.isNotBlank() && a.audioSignature == b.audioSignature
                    val partialHashMatch = a.partialHash.isNotBlank() && a.partialHash == b.partialHash

                    val lenDiff = abs(titleA.length - titleB.length)
                    if (!sameSignature && !partialHashMatch && lenDiff > max(6, max(titleA.length, titleB.length) / 2)) {
                        continue
                    }

                    val titleMatch = runCatching { NameSimilarity.evaluatePair(titleA, titleB) }.getOrNull()

                    if (titleMatch == null && !sameSignature && !partialHashMatch) continue

                    val artistB = cleanArtists[b.id].orEmpty()
                    val artistOk = when {
                        artistA.isBlank() || artistB.isBlank() -> true
                        artistA == artistB -> true
                        else -> (runCatching { NameSimilarity.evaluatePair(artistA, artistB) }.getOrNull()?.similarityPercent ?: 0) >= 72
                    }
                    if (!artistOk && !sameSignature && !partialHashMatch) continue

                    // Compute combined technical + fuzzy confidence score
                    var techScore = titleMatch?.similarityPercent ?: 75
                    if (a.durationMs > 0L && b.durationMs > 0L) {
                        val diffMs = abs(a.durationMs - b.durationMs)
                        if (diffMs <= 1500L) techScore = max(techScore, techScore + 6)
                        else if (diffMs <= 3500L) techScore = max(techScore, techScore + 3)
                    }
                    if (sameSignature || partialHashMatch) {
                        techScore = max(techScore, 94)
                    }
                    if (artistA.isNotBlank() && artistA == artistB) {
                        techScore = min(99, techScore + 4)
                    }

                    if (techScore >= 78) {
                        union(i, j)
                        val root = find(i)
                        pairBestScore[root] = max(pairBestScore[root] ?: 0, techScore.coerceAtMost(99))
                    }
                }
            }

            val fuzzyBuckets = remainingForFuzzy.indices.groupBy { find(it) }.filterValues { it.size > 1 }
            fuzzyBuckets.forEach { (root, indices) ->
                val list = indices.map { remainingForFuzzy[it] }.sortedWith(
                    compareByDescending<TrackEntity> { it.format == "FLAC" || it.format == "WAV" }
                        .thenByDescending { it.bitrateKbps }
                        .thenByDescending { it.sizeBytes }
                )
                val bestPct = pairBestScore[root] ?: 82
                val minDur = list.filter { it.durationMs > 0L }.minOfOrNull { it.durationMs } ?: 0L
                val maxDur = list.filter { it.durationMs > 0L }.maxOfOrNull { it.durationMs } ?: 0L
                val durSpreadSec = if (maxDur > 0L && minDur > 0L) {
                    String.format(Locale.US, "%.1fs", (maxDur - minDur) / 1000.0)
                } else {
                    "compatible"
                }
                val formats = list.map { it.format }.distinct().joinToString(" / ")

                groups.add(
                    DuplicateGroup(
                        id = "probable_${list.first().id}_${list.last().id}",
                        category = DuplicateCategory.PROBABLE_SIMILAR,
                        title = list.first().title.ifBlank { list.first().fileName },
                        subtitle = "Proximité nom ~$bestPct% • Écart durée $durSpreadSec • $formats",
                        tracks = list
                    )
                )
            }
        }

        return groups.distinctBy { it.id }.sortedBy { it.category.ordinal }
    }

    fun canonicalPairKey(kind: String, left: String, right: String): String {
        val a = left.trim().lowercase().ifBlank { NameSimilarity.normalize(left) }
        val b = right.trim().lowercase().ifBlank { NameSimilarity.normalize(right) }
        val sorted = listOf(a, b).sorted()
        return "$kind:${sorted[0]}||${sorted[1]}"
    }

    private data class PreparedArtist(
        val group: ArtistPlaylistGroup,
        val normalizedName: String,
        val works: Set<String>
    )

    fun findProbableArtistDuplicates(
        artists: List<ArtistPlaylistGroup>,
        dismissedPairKeys: Set<String>
    ): List<ProbableEntityDuplicate> {
        if (artists.size < 2) return emptyList()
        val results = mutableListOf<ProbableEntityDuplicate>()
        val prepared = artists
            .filter { it.artistName.isNotBlank() }
            .distinctBy { it.artistName.trim().lowercase() }
            .map { group ->
                PreparedArtist(
                    group = group,
                    normalizedName = NameSimilarity.normalize(group.artistName),
                    works = group.tracks.mapNotNull { (it.animeTitle ?: it.ostWorkTitle)?.trim()?.lowercase() }.toSet()
                )
            }

        for (i in prepared.indices) {
            val left = prepared[i]
            for (j in i + 1 until prepared.size) {
                val right = prepared[j]
                val key = canonicalPairKey("ARTIST", left.group.artistName, right.group.artistName)
                if (key in dismissedPairKeys) continue

                runCatching {
                    val sim = NameSimilarity.evaluatePair(left.group.artistName, right.group.artistName)
                    val sharedWorks = if (left.works.isEmpty() || right.works.isEmpty()) emptySet() else left.works.intersect(right.works)
                    val jw = (NameSimilarity.jaroWinkler(left.normalizedName, right.normalizedName) * 100).toInt()

                    val isProbable = sim != null || (jw >= 76 && sharedWorks.isNotEmpty())
                    if (!isProbable) return@runCatching

                    val pct = max(sim?.similarityPercent ?: 0, jw).coerceIn(70, 100)
                    val reasons = buildList {
                        add("Nom similaire à $pct%")
                        if (sim?.isExactDuplicate == true) add("Orthographe / accents équivalents")
                        if (sharedWorks.isNotEmpty()) add("Même œuvre associée")
                    }

                    results.add(
                        ProbableEntityDuplicate(
                            pairKey = key,
                            entityKind = "ARTIST",
                            leftName = left.group.artistName,
                            rightName = right.group.artistName,
                            similarityPercent = pct,
                            reasons = reasons,
                            leftTrackCount = left.group.tracks.size,
                            rightTrackCount = right.group.tracks.size
                        )
                    )
                }
            }
        }
        return results
            .distinctBy { it.pairKey }
            .sortedByDescending { it.similarityPercent }
    }

    private data class PreparedWork(
        val group: AnimePlaylistGroup,
        val normalizedName: String,
        val coreNormalized: String,
        val artists: Set<String>
    )

    fun findProbableWorkDuplicates(
        works: List<AnimePlaylistGroup>,
        dismissedPairKeys: Set<String>
    ): List<ProbableEntityDuplicate> {
        if (works.size < 2) return emptyList()
        val results = mutableListOf<ProbableEntityDuplicate>()

        WorkCategory.entries.forEach { category ->
            val kind = category.name
            val prepared = works
                .asSequence()
                .filter { it.workCategory == category && it.animeTitle.isNotBlank() }
                .distinctBy { it.animeTitle.trim().lowercase() }
                .map { group ->
                    val coreTitle = group.animeTitle
                        .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
                        .trim()
                    PreparedWork(
                        group = group,
                        normalizedName = NameSimilarity.normalize(group.animeTitle),
                        coreNormalized = NameSimilarity.normalize(coreTitle),
                        artists = group.allTracks
                            .map { it.artist.trim().lowercase() }
                            .filter { it.isNotBlank() }
                            .toSet()
                    )
                }
                .toList()

            for (i in prepared.indices) {
                val left = prepared[i]
                for (j in i + 1 until prepared.size) {
                    val right = prepared[j]
                    val key = canonicalPairKey(kind, left.group.animeTitle, right.group.animeTitle)
                    if (key in dismissedPairKeys) continue

                    runCatching {
                        val sim = NameSimilarity.evaluatePair(left.group.animeTitle, right.group.animeTitle)
                        val sharedArtists = if (left.artists.isEmpty() || right.artists.isEmpty()) {
                            emptySet()
                        } else {
                            left.artists.intersect(right.artists)
                        }
                        val jw = (NameSimilarity.jaroWinkler(left.normalizedName, right.normalizedName) * 100).toInt()
                        val coreExact = left.coreNormalized.length >= 3 && left.coreNormalized == right.coreNormalized

                        val isProbable = sim != null ||
                            coreExact ||
                            (jw >= 76 && sharedArtists.isNotEmpty())
                        if (!isProbable) return@runCatching

                        val pct = max(
                            sim?.similarityPercent ?: 0,
                            max(jw, if (coreExact) 95 else 0)
                        ).coerceIn(70, 100)

                        val reasons = buildList {
                            add("Nom d'œuvre similaire à $pct%")
                            if (sim?.isExactDuplicate == true || coreExact) {
                                add("Orthographe ou sous-titre équivalent")
                            }
                            if (sharedArtists.isNotEmpty()) {
                                add("Même artiste associé")
                            }
                        }

                        results.add(
                            ProbableEntityDuplicate(
                                pairKey = key,
                                entityKind = kind,
                                leftName = left.group.animeTitle,
                                rightName = right.group.animeTitle,
                                similarityPercent = pct,
                                reasons = reasons,
                                leftTrackCount = left.group.totalCount,
                                rightTrackCount = right.group.totalCount
                            )
                        )
                    }
                }
            }
        }

        return results
            .distinctBy { it.pairKey }
            .sortedByDescending { it.similarityPercent }
    }

    fun normalizeTitleForGrouping(raw: String): String {
        return raw.lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .replace(distinctVersionRegex, " ")
            .replace(Regex("[^a-z0-9\\u00c0-\\u024f\\u3040-\\u30ff\\u4e00-\\u9faf]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }
}
