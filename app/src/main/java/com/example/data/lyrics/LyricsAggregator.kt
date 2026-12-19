package com.example.data.lyrics

import com.example.data.recognition.SourceRotationCodec
import com.example.data.remote.LiriQoResponse
import com.example.data.remote.NetworkModule
import com.example.domain.model.LrcLine
import com.example.domain.model.LrcWord
import com.example.domain.model.NameSimilarity
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs

data class AggregatedLyricsResult(
    val syncedLrc: String? = null,
    val discoveredArtist: String? = null,
    val providerSourceId: String? = null
)

internal data class SyncedLyricsCandidate(
    val providerSourceId: String = "",
    val sourceWeight: Int,
    val syncedLrc: String,
    val parsedLines: List<LrcLine>,
    val hasWordTimings: Boolean,
    val durationMatchBonus: Int,
    val artistMatched: Boolean,
    val titleMatched: Boolean,
    val discoveredArtist: String?
)

/**
 * Agrégateur interne multi-sources avec croisement et classement par fiabilité.
 * Aucun détail technique ni texte brut sans timecodes n'est accepté.
 */
object LyricsAggregator {

    suspend fun fetchBestSyncedLyrics(
        titleVariants: List<String>,
        artist: String,
        durationMs: Long,
        titleMatchesFn: (String, String) -> Boolean,
        artistMatchesFn: (String, String) -> Boolean,
        excludedSources: Set<String> = emptySet()
    ): AggregatedLyricsResult = coroutineScope {
        val variants = titleVariants.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (variants.isEmpty()) return@coroutineScope AggregatedLyricsResult()

        val excluded = excludedSources.map { it.uppercase() }.toSet()
        val candidates = mutableListOf<SyncedLyricsCandidate>()
        val durationSec = (durationMs / 1000L).toInt().takeIf { it > 0 }

        for (title in variants) {
            val lrclibDeferred = if (SourceRotationCodec.Sources.LRCLIB !in excluded) {
                async {
                    fetchFromLrclib(title, artist, durationMs, durationSec, titleMatchesFn, artistMatchesFn)
                }
            } else null
            val liriQoDeferred = if (SourceRotationCodec.Sources.LIRIQUO !in excluded) {
                async {
                    fetchFromLiriQo(title, artist, durationMs, durationSec, titleMatchesFn, artistMatchesFn)
                }
            } else null
            val ovhDeferred = if (SourceRotationCodec.Sources.LYRICS_OVH !in excluded) {
                async {
                    fetchFromLyricsOvhIfSynced(title, artist, titleMatchesFn, artistMatchesFn)
                }
            } else null

            lrclibDeferred?.await()?.let { candidates += it }
            liriQoDeferred?.await()?.let { candidates += it }
            ovhDeferred?.await()?.let { candidates += it }

            val bestSoFar = selectHighestTrustCandidate(candidates)
            if (bestSoFar != null &&
                bestSoFar.hasWordTimings &&
                bestSoFar.titleMatched &&
                bestSoFar.artistMatched &&
                bestSoFar.durationMatchBonus >= 8
            ) {
                break
            }
        }

        val best = selectHighestTrustCandidate(candidates)
            ?: return@coroutineScope AggregatedLyricsResult()

        AggregatedLyricsResult(
            syncedLrc = best.syncedLrc,
            discoveredArtist = best.discoveredArtist,
            providerSourceId = best.providerSourceId
        )
    }

    internal fun selectHighestTrustCandidate(candidates: List<SyncedLyricsCandidate>): SyncedLyricsCandidate? {
        if (candidates.isEmpty()) return null
        val scored = candidates.map { cand ->
            val lineCountScore = cand.parsedLines.size.coerceAtMost(45)
            val wordBonus = if (cand.hasWordTimings) 30 else 0
            val titleBonus = if (cand.titleMatched) 20 else -30
            val artistBonus = if (cand.artistMatched) 18 else -24
            val corroborationBonus = candidates.count { other ->
                other !== cand && hasLineOverlap(cand.parsedLines, other.parsedLines)
            }.coerceAtMost(2) * 16
            val totalScore = cand.sourceWeight + lineCountScore + wordBonus + titleBonus + artistBonus +
                cand.durationMatchBonus + corroborationBonus
            cand to totalScore
        }
        val winner = scored.maxByOrNull { it.second } ?: return null
        return if (winner.second >= 25) winner.first else null
    }

    internal fun computeDurationScore(targetDurationMs: Long, candidateDurationMs: Long): Int {
        if (targetDurationMs <= 0L || candidateDurationMs <= 0L) return 4
        val diff = abs(targetDurationMs - candidateDurationMs)
        return when {
            diff <= 3_000L -> 18
            diff <= 6_000L -> 12
            diff <= 10_000L -> 4
            diff <= 18_000L -> -12
            else -> -35
        }
    }

    private fun hasLineOverlap(a: List<LrcLine>, b: List<LrcLine>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val sampleA = a.take(8).map { NameSimilarity.normalize(it.text) }.filter { it.length >= 6 }.toSet()
        if (sampleA.isEmpty()) return false
        val setB = b.take(16).map { NameSimilarity.normalize(it.text) }.filter { it.length >= 6 }.toSet()
        return sampleA.intersect(setB).isNotEmpty()
    }

    private suspend fun fetchFromLiriQo(
        title: String,
        artist: String,
        durationMs: Long,
        durationSeconds: Int?,
        titleMatchesFn: (String, String) -> Boolean,
        artistMatchesFn: (String, String) -> Boolean
    ): SyncedLyricsCandidate? {
        if (artist.isBlank()) return null

        val jsonResp = runCatching {
            NetworkModule.liriQoApi.fetchLyricsJson(
                title = title,
                artist = artist,
                durationSeconds = durationSeconds,
                format = "json"
            )
        }.getOrNull()

        val lrcFromJson = jsonResp?.let(::convertLiriQoToLrc)
        if (!lrcFromJson.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(lrcFromJson)) {
            val parsed = SyncedLyricsCodec.parse(lrcFromJson)
            if (parsed.isNotEmpty()) {
                val respTitle = jsonResp.title?.takeIf { it.isNotBlank() }
                val respArtist = jsonResp.artist?.takeIf { it.isNotBlank() }
                val titleOk = respTitle == null || titleMatchesFn(title, respTitle)
                val artistOk = respArtist == null || artistMatchesFn(artist, respArtist)
                val lastLyricMs = parsed.lastOrNull()?.endTimestampMs ?: parsed.lastOrNull()?.timestampMs ?: 0L
                val durBonus = if (durationMs > 0L && lastLyricMs > durationMs + 15_000L) {
                    -25
                } else {
                    4
                }
                if (titleOk && artistOk) {
                    val hasNativeWords = parsed.any { line ->
                        line.words.size > 1 && line.words.zipWithNext().any { (w1, w2) -> w2.startMs > w1.startMs }
                    }
                    return SyncedLyricsCandidate(
                        providerSourceId = SourceRotationCodec.Sources.LIRIQUO,
                        sourceWeight = 45,
                        syncedLrc = lrcFromJson,
                        parsedLines = parsed,
                        hasWordTimings = hasNativeWords,
                        durationMatchBonus = durBonus,
                        artistMatched = respArtist != null && artistMatchesFn(artist, respArtist),
                        titleMatched = respTitle != null && titleMatchesFn(title, respTitle),
                        discoveredArtist = respArtist
                    )
                }
            }
        }

        val rawLrc = runCatching {
            NetworkModule.liriQoApi.fetchLyricsLrc(
                title = title,
                artist = artist,
                durationSeconds = durationSeconds,
                format = "lrc"
            ).string()
        }.getOrNull()

        if (!rawLrc.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(rawLrc)) {
            val normalized = SyncedLyricsCodec.importAndNormalizeToLrc(rawLrc).getOrNull() ?: return null
            val parsed = SyncedLyricsCodec.parse(normalized)
            val lastLyricMs = parsed.lastOrNull()?.endTimestampMs ?: parsed.lastOrNull()?.timestampMs ?: 0L
            val durBonus = if (durationMs > 0L && lastLyricMs > durationMs + 15_000L) {
                -25
            } else {
                4
            }
            val hasNativeWords = parsed.any { line ->
                line.words.size > 1 && line.words.zipWithNext().any { (w1, w2) -> w2.startMs > w1.startMs }
            }
            return SyncedLyricsCandidate(
                providerSourceId = SourceRotationCodec.Sources.LIRIQUO,
                sourceWeight = 38,
                syncedLrc = normalized,
                parsedLines = parsed,
                hasWordTimings = hasNativeWords,
                durationMatchBonus = durBonus,
                artistMatched = true,
                titleMatched = true,
                discoveredArtist = null
            )
        }

        return null
    }

    internal fun convertLiriQoToLrc(resp: LiriQoResponse): String? {
        if (resp.error == true) return null
        val direct = resp.syncedLyrics?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?: resp.lrc?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
        if (!direct.isNullOrBlank()) {
            return SyncedLyricsCodec.importAndNormalizeToLrc(direct).getOrNull()
        }
        if (resp.lines.isEmpty()) return null

        val builtLines = resp.lines.mapNotNull { item ->
            val startMs = item.startTimeMs ?: item.time ?: return@mapNotNull null
            val wordItems = item.syllables.ifEmpty { item.wordTimings }
            val words = wordItems.mapNotNull { w ->
                val wText = (w.words ?: w.text).orEmpty().trim()
                val wStart = w.startTimeMs ?: w.time ?: return@mapNotNull null
                val wEnd = wStart + (w.duration?.coerceAtLeast(80L) ?: 280L)
                if (wText.isBlank()) null else LrcWord(startMs = wStart, endMs = wEnd, text = wText)
            }
            val lineText = (item.words ?: item.text ?: item.line)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: words.joinToString(" ") { it.text }.trim()
            if (lineText.isBlank()) null
            else LrcLine(
                timestampMs = startMs.coerceAtLeast(0L),
                text = lineText,
                words = words,
                hasNativeWordTimings = words.size > 1 && words.zipWithNext().any { (w1, w2) -> w2.startMs > w1.startMs }
            )
        }
        if (builtLines.isEmpty()) return null
        return SyncedLyricsCodec.toCanonicalLrc(builtLines)
    }

    private suspend fun fetchFromLrclib(
        title: String,
        artist: String,
        durationMs: Long,
        durationSeconds: Int?,
        titleMatchesFn: (String, String) -> Boolean,
        artistMatchesFn: (String, String) -> Boolean
    ): List<SyncedLyricsCandidate> {
        val out = mutableListOf<SyncedLyricsCandidate>()
        if (artist.isNotBlank()) {
            runCatching {
                val exact = NetworkModule.lrclibApi.getExact(
                    trackName = title,
                    artistName = artist,
                    albumName = null,
                    durationSeconds = durationSeconds
                )
                val synced = exact.syncedLyrics
                if (!synced.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(synced)) {
                    val norm = SyncedLyricsCodec.importAndNormalizeToLrc(synced).getOrNull()
                    if (!norm.isNullOrBlank()) {
                        val parsed = SyncedLyricsCodec.parse(norm)
                        val exactDurMs = ((exact.duration ?: 0.0) * 1000.0).toLong()
                        val exactTitleOk = exact.trackName.isNullOrBlank() || titleMatchesFn(title, exact.trackName)
                        val exactArtistOk = exact.artistName.isNullOrBlank() || artistMatchesFn(artist, exact.artistName)
                        if (exactTitleOk && exactArtistOk) {
                            out += SyncedLyricsCandidate(
                                providerSourceId = SourceRotationCodec.Sources.LRCLIB,
                                sourceWeight = 42,
                                syncedLrc = norm,
                                parsedLines = parsed,
                                hasWordTimings = parsed.any { line -> line.words.size > 1 && line.words.zipWithNext().any { (a, b) -> b.startMs > a.startMs } },
                                durationMatchBonus = computeDurationScore(durationMs, exactDurMs),
                                artistMatched = exactArtistOk,
                                titleMatched = exactTitleOk,
                                discoveredArtist = exact.artistName
                            )
                        }
                    }
                }
            }
        }

        runCatching {
            val results = NetworkModule.lrclibApi.search(
                query = if (artist.isNotBlank()) "$title $artist" else title,
                trackName = title,
                artistName = artist.ifBlank { null }
            )
            results.forEach { item ->
                val synced = item.syncedLyrics
                if (!synced.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(synced)) {
                    val titleOk = titleMatchesFn(title, item.trackName.orEmpty())
                    val artistOk = artist.isBlank() || artistMatchesFn(artist, item.artistName.orEmpty())
                    if (titleOk && artistOk) {
                        val norm = SyncedLyricsCodec.importAndNormalizeToLrc(synced).getOrNull() ?: return@forEach
                        val parsed = SyncedLyricsCodec.parse(norm)
                        val itemDurMs = ((item.duration ?: 0.0) * 1000.0).toLong()
                        val durBonus = computeDurationScore(durationMs, itemDurMs)
                        out += SyncedLyricsCandidate(
                            providerSourceId = SourceRotationCodec.Sources.LRCLIB,
                            sourceWeight = 36,
                            syncedLrc = norm,
                            parsedLines = parsed,
                            hasWordTimings = parsed.any { line -> line.words.size > 1 && line.words.zipWithNext().any { (a, b) -> b.startMs > a.startMs } },
                            durationMatchBonus = durBonus,
                            artistMatched = artist.isNotBlank() && artistMatchesFn(artist, item.artistName.orEmpty()),
                            titleMatched = titleOk,
                            discoveredArtist = item.artistName?.takeIf { it.isNotBlank() }
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * Interroge lyrics.ovh (suggest + lyrics) et rejette strictement tout résultat dépourvu de timecodes valides.
     */
    private suspend fun fetchFromLyricsOvhIfSynced(
        title: String,
        artist: String,
        titleMatchesFn: (String, String) -> Boolean,
        artistMatchesFn: (String, String) -> Boolean
    ): SyncedLyricsCandidate? {
        var targetArtist = artist.trim()
        var targetTitle = title.trim()

        if (targetArtist.isBlank()) {
            val suggest = runCatching { NetworkModule.lyricsOvhApi.suggest(targetTitle) }.getOrNull()
            val hit = suggest?.data?.firstOrNull {
                !it.artist?.name.isNullOrBlank() &&
                    !it.title.isNullOrBlank() &&
                    titleMatchesFn(title, it.title.orEmpty())
            }
            if (hit != null) {
                targetArtist = hit.artist?.name.orEmpty()
                targetTitle = hit.title.orEmpty()
            }
        }
        if (targetArtist.isBlank() || targetTitle.isBlank()) return null

        val resp = runCatching {
            NetworkModule.lyricsOvhApi.getLyrics(artist = targetArtist, title = targetTitle)
        }.getOrNull() ?: return null

        val rawLyrics = resp.lyrics ?: return null
        // Strict timecode enforcement: lyrics.ovh returns plain text by default -> ignore unless synced timestamps are present
        if (!SyncedLyricsCodec.hasValidSyncedTimecodes(rawLyrics)) {
            return null
        }
        val normalized = SyncedLyricsCodec.importAndNormalizeToLrc(rawLyrics).getOrNull() ?: return null
        val parsed = SyncedLyricsCodec.parse(normalized)
        if (parsed.isEmpty()) return null
        return SyncedLyricsCandidate(
            providerSourceId = SourceRotationCodec.Sources.LYRICS_OVH,
            sourceWeight = 28,
            syncedLrc = normalized,
            parsedLines = parsed,
            hasWordTimings = false,
            durationMatchBonus = 4,
            artistMatched = artist.isNotBlank() && artistMatchesFn(artist, targetArtist),
            titleMatched = titleMatchesFn(title, targetTitle),
            discoveredArtist = targetArtist
        )
    }
}
