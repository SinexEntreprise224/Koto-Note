package com.example.data.recognition

import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.data.local.lockedManualFields
import com.example.data.local.withLockedManualFields
import com.example.data.remote.NetworkModule
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogAssociationStatus
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.ManualLockField
import com.example.domain.model.NameSimilarity
import com.example.domain.model.RecognitionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class CatalogEvaluationItem(
    val catalog: CatalogTrackEntity,
    val status: CatalogAssociationStatus,
    val bestLocalCandidate: TrackEntity? = null,
    val bestScore: Int = 0
)

class CatalogMatchingEngine(
    private val recognitionEngine: RecognitionEngine
) {

    suspend fun fetchRemoteCatalog(
        ownerType: CatalogOwnerType,
        ownerDisplayName: String
    ): List<CatalogTrackEntity> = withContext(Dispatchers.IO) {
        val cleanOwner = ownerDisplayName.trim()
        if (cleanOwner.isBlank() || !recognitionEngine.isNetworkAvailable()) {
            return@withContext emptyList()
        }
        val ownerKey = cleanOwner.lowercase()
        val rawItems = when (ownerType) {
            CatalogOwnerType.ARTIST -> fetchArtistCatalog(cleanOwner, ownerKey)
            CatalogOwnerType.ANIME -> fetchAnimeCatalog(cleanOwner, ownerKey)
            CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> fetchSoundtrackCatalog(ownerType, cleanOwner, ownerKey)
        }
        deduplicateCatalogItems(rawItems)
    }

    private suspend fun fetchArtistCatalog(
        artistName: String,
        ownerKey: String
    ): List<CatalogTrackEntity> {
        val out = mutableListOf<CatalogTrackEntity>()
        val now = System.currentTimeMillis()

        // 1. Deezer Artist -> Top & Album tracks
        runCatching {
            val artists = NetworkModule.deezerApi.searchArtists(artistName, limit = 4).data
            val bestArtist = artists.firstOrNull {
                recognitionEngine.artistMatches(artistName, it.name.orEmpty())
            } ?: artists.firstOrNull()
            if (bestArtist != null && bestArtist.id > 0L) {
                val top = NetworkModule.deezerApi.getArtistTopTracks(bestArtist.id, limit = 100).data
                top.forEach { t ->
                    val title = (t.titleShort ?: t.title)?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        out += CatalogTrackEntity(
                            ownerType = CatalogOwnerType.ARTIST,
                            ownerKey = ownerKey,
                            ownerDisplayName = artistName,
                            title = title,
                            normalizedTitle = NameSimilarity.normalize(title),
                            artistCredit = t.artist?.name ?: artistName,
                            durationMs = (t.duration ?: 0) * 1000L,
                            updatedAt = now
                        )
                    }
                }
            }
            val trackSearch = NetworkModule.deezerApi.searchTracks(artistName, limit = 50).data
            trackSearch.filter { recognitionEngine.artistMatches(artistName, it.artist?.name.orEmpty()) }
                .forEach { t ->
                    val title = (t.titleShort ?: t.title)?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        out += CatalogTrackEntity(
                            ownerType = CatalogOwnerType.ARTIST,
                            ownerKey = ownerKey,
                            ownerDisplayName = artistName,
                            title = title,
                            normalizedTitle = NameSimilarity.normalize(title),
                            artistCredit = t.artist?.name ?: artistName,
                            durationMs = (t.duration ?: 0) * 1000L,
                            updatedAt = now
                        )
                    }
                }
        }

        // 2. iTunes artist songs
        runCatching {
            val itunesRes = NetworkModule.itunesApi.search(
                term = artistName,
                media = "music",
                entity = "song",
                limit = 50
            ).results
            itunesRes.filter { recognitionEngine.artistMatches(artistName, it.artistName.orEmpty()) }
                .forEach { item ->
                    val title = item.trackName?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        out += CatalogTrackEntity(
                            ownerType = CatalogOwnerType.ARTIST,
                            ownerKey = ownerKey,
                            ownerDisplayName = artistName,
                            title = title,
                            normalizedTitle = NameSimilarity.normalize(title),
                            artistCredit = item.artistName ?: artistName,
                            durationMs = item.trackTimeMillis ?: 0L,
                            updatedAt = now
                        )
                    }
                }
        }

        // 3. MusicBrainz fallback for indie/anime/JP artists
        runCatching {
            recognitionEngine.rateLimitMusicBrainz()
            val mb = NetworkModule.musicBrainzApi.searchRecordings(
                query = "artist:\"$artistName\"",
                limit = 25
            ).recordings
            mb.forEach { rec ->
                val credit = rec.artistCredit.mapNotNull { it.name ?: it.artist?.name }.joinToString(", ")
                if (rec.title.isNotBlank() && (credit.isBlank() || recognitionEngine.artistMatches(artistName, credit))) {
                    out += CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ARTIST,
                        ownerKey = ownerKey,
                        ownerDisplayName = artistName,
                        title = rec.title.trim(),
                        normalizedTitle = NameSimilarity.normalize(rec.title),
                        artistCredit = credit.ifBlank { artistName },
                        durationMs = rec.length ?: 0L,
                        updatedAt = now
                    )
                }
            }
        }

        return out
    }

    private suspend fun fetchAnimeCatalog(
        animeTitle: String,
        ownerKey: String
    ): List<CatalogTrackEntity> {
        val out = mutableListOf<CatalogTrackEntity>()
        val now = System.currentTimeMillis()
        var jikanAltTitle: String? = null

        // 1. AnimeThemes OP / ED / Theme entries
        runCatching {
            val res = NetworkModule.animeThemesApi.searchAnime(animeTitle)
            val bestAnime = res.anime.firstOrNull { recognitionEngine.titleMatches(animeTitle, it.name) }
                ?: res.anime.firstOrNull()
            bestAnime?.animethemes?.forEach { theme ->
                val title = theme.song?.title?.trim().orEmpty()
                if (title.isNotBlank()) {
                    val tType = when {
                        theme.type.equals("OP", ignoreCase = true) -> AnimeThemeType.OPENING
                        theme.type.equals("ED", ignoreCase = true) -> AnimeThemeType.ENDING
                        theme.type?.contains("IN", ignoreCase = true) == true -> AnimeThemeType.INSERT_SONG
                        else -> AnimeThemeType.OST
                    }
                    val epNote = theme.animethemesentries.firstOrNull()?.episodes?.takeIf { it.isNotBlank() }
                    val credit = theme.song?.artists?.mapNotNull { it.name }?.joinToString(", ").orEmpty()
                    out += CatalogTrackEntity(
                        ownerType = CatalogOwnerType.ANIME,
                        ownerKey = ownerKey,
                        ownerDisplayName = animeTitle,
                        title = title,
                        normalizedTitle = NameSimilarity.normalize(title),
                        themeType = tType,
                        themeNumber = theme.sequence,
                        episodeNote = epNote,
                        artistCredit = credit,
                        updatedAt = now
                    )
                }
            }
        }

        // 2. Jikan (MyAnimeList) OP & ED themes
        runCatching {
            val jikan = NetworkModule.jikanApi.searchAnime(animeTitle, limit = 5).data
            val malAnime = jikan.firstOrNull {
                recognitionEngine.titleMatches(animeTitle, it.title) ||
                    recognitionEngine.titleMatches(animeTitle, it.titleEnglish.orEmpty())
            } ?: jikan.firstOrNull()
            if (malAnime != null) {
                jikanAltTitle = malAnime.title
                val themes = NetworkModule.jikanApi.getAnimeThemes(malAnime.malId).data
                themes?.openings?.forEachIndexed { idx, line ->
                    parseMalThemeLine(line, AnimeThemeType.OPENING, idx + 1)?.let { (t, num, artist, note) ->
                        out += CatalogTrackEntity(
                            ownerType = CatalogOwnerType.ANIME,
                            ownerKey = ownerKey,
                            ownerDisplayName = animeTitle,
                            title = t,
                            normalizedTitle = NameSimilarity.normalize(t),
                            themeType = AnimeThemeType.OPENING,
                            themeNumber = num,
                            episodeNote = note,
                            artistCredit = artist,
                            updatedAt = now
                        )
                    }
                }
                themes?.endings?.forEachIndexed { idx, line ->
                    parseMalThemeLine(line, AnimeThemeType.ENDING, idx + 1)?.let { (t, num, artist, note) ->
                        out += CatalogTrackEntity(
                            ownerType = CatalogOwnerType.ANIME,
                            ownerKey = ownerKey,
                            ownerDisplayName = animeTitle,
                            title = t,
                            normalizedTitle = NameSimilarity.normalize(t),
                            themeType = AnimeThemeType.ENDING,
                            themeNumber = num,
                            episodeNote = note,
                            artistCredit = artist,
                            updatedAt = now
                        )
                    }
                }
            }
        }

        // 3. OSTs & insert songs for Anime via Soundtrack lookup (Deezer + iTunes)
        val ostTerms = listOfNotNull(animeTitle, jikanAltTitle?.takeIf { !it.equals(animeTitle, true) })
        for (term in ostTerms.distinct()) {
            val ostTracks = fetchSoundtrackTracksOnly(term)
            ostTracks.forEach { ost ->
                out += CatalogTrackEntity(
                    ownerType = CatalogOwnerType.ANIME,
                    ownerKey = ownerKey,
                    ownerDisplayName = animeTitle,
                    title = ost.title,
                    normalizedTitle = NameSimilarity.normalize(ost.title),
                    themeType = AnimeThemeType.OST,
                    themeNumber = null,
                    episodeNote = null,
                    artistCredit = ost.artistCredit,
                    durationMs = ost.durationMs,
                    updatedAt = now
                )
            }
            if (ostTracks.isNotEmpty()) break
        }

        return out
    }

    private suspend fun fetchSoundtrackCatalog(
        ownerType: CatalogOwnerType,
        workTitle: String,
        ownerKey: String
    ): List<CatalogTrackEntity> {
        val now = System.currentTimeMillis()
        // Films & Series strictly keep OSTs only (no OP/ED)
        return fetchSoundtrackTracksOnly(workTitle).map { ost ->
            CatalogTrackEntity(
                ownerType = ownerType,
                ownerKey = ownerKey,
                ownerDisplayName = workTitle,
                title = ost.title,
                normalizedTitle = NameSimilarity.normalize(ost.title),
                themeType = AnimeThemeType.OST,
                themeNumber = null,
                episodeNote = null,
                artistCredit = ost.artistCredit,
                durationMs = ost.durationMs,
                updatedAt = now
            )
        }
    }

    private data class RawOstItem(
        val title: String,
        val artistCredit: String,
        val durationMs: Long
    )

    private suspend fun fetchSoundtrackTracksOnly(workTitle: String): List<RawOstItem> {
        val out = mutableListOf<RawOstItem>()
        val queries = listOf("$workTitle soundtrack", "$workTitle original soundtrack", "$workTitle OST")

        // 1. Deezer soundtrack album lookup
        for (q in queries) {
            val albums = runCatching { NetworkModule.deezerApi.searchAlbums(q, limit = 5).data }.getOrNull().orEmpty()
            val bestAlbum = albums.firstOrNull { alb ->
                val albTitle = alb.title.orEmpty()
                recognitionEngine.titleMatches(workTitle, albTitle) ||
                    albTitle.contains(workTitle, ignoreCase = true)
            }
            if (bestAlbum != null && bestAlbum.id > 0L) {
                val tracks = runCatching { NetworkModule.deezerApi.getAlbumTracks(bestAlbum.id, limit = 100).data }.getOrNull().orEmpty()
                tracks.forEach { t ->
                    val title = (t.titleShort ?: t.title)?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        out += RawOstItem(
                            title = title,
                            artistCredit = t.artist?.name.orEmpty(),
                            durationMs = (t.duration ?: 0) * 1000L
                        )
                    }
                }
                if (out.isNotEmpty()) break
            }
        }

        // 2. iTunes soundtrack song search
        if (out.size < 8) {
            runCatching {
                val itunes = NetworkModule.itunesApi.search(
                    term = "$workTitle soundtrack",
                    media = "music",
                    entity = "song",
                    limit = 50
                ).results
                itunes.filter { item ->
                    val coll = item.collectionName.orEmpty()
                    coll.contains(workTitle, ignoreCase = true) ||
                        recognitionEngine.titleMatches(workTitle, coll)
                }.forEach { item ->
                    val title = item.trackName?.trim().orEmpty()
                    if (title.isNotBlank()) {
                        out += RawOstItem(
                            title = title,
                            artistCredit = item.artistName.orEmpty(),
                            durationMs = item.trackTimeMillis ?: 0L
                        )
                    }
                }
            }
        }

        return out.distinctBy { NameSimilarity.normalize(it.title) }
    }

    private fun parseMalThemeLine(
        raw: String,
        defaultType: AnimeThemeType,
        fallbackIndex: Int
    ): Quad? {
        val cleaned = raw.trim()
        val numMatch = Regex("^#?(\\d+)\\s*:").find(cleaned)
        val num = numMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: fallbackIndex
        val title = Regex("\"([^\"]+)\"").find(cleaned)?.groupValues?.getOrNull(1)?.trim() ?: return null
        val artist = Regex("\\bby\\s+([^(\\[]+)").find(cleaned)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val epNote = Regex("\\((ep[^)]+|episodes?[^)]+)\\)", RegexOption.IGNORE_CASE).find(cleaned)?.groupValues?.getOrNull(1)?.trim()
        @Suppress("UNUSED_VARIABLE")
        val typeRef = defaultType
        return Quad(title, num, artist, epNote)
    }

    private data class Quad(
        val title: String,
        val number: Int,
        val artist: String,
        val epNote: String?
    )

    private fun deduplicateCatalogItems(items: List<CatalogTrackEntity>): List<CatalogTrackEntity> {
        val map = linkedMapOf<String, CatalogTrackEntity>()
        items.forEach { item ->
            val norm = item.normalizedTitle.ifBlank { NameSimilarity.normalize(item.title) }
            if (norm.isBlank()) return@forEach
            val key = "${item.ownerType.name}|${item.ownerKey}|$norm|${item.themeType?.name ?: ""}|${item.themeNumber ?: -1}"
            val existing = map[key]
            if (existing == null) {
                map[key] = item.copy(normalizedTitle = norm)
            } else {
                map[key] = existing.copy(
                    episodeNote = existing.episodeNote ?: item.episodeNote,
                    artistCredit = existing.artistCredit.ifBlank { item.artistCredit },
                    durationMs = if (existing.durationMs > 0L) existing.durationMs else item.durationMs
                )
            }
        }
        return map.values.toList()
    }

    fun mergeAndMatchCatalog(
        existing: List<CatalogTrackEntity>,
        fetched: List<CatalogTrackEntity>,
        localTracks: List<TrackEntity>
    ): List<CatalogTrackEntity> {
        val existingByKey = existing.associateBy { catalogIdentityKey(it) }
        val merged = linkedMapOf<String, CatalogTrackEntity>()
        existing.forEach { item ->
            merged[catalogIdentityKey(item)] = item
        }
        fetched.forEach { fresh ->
            val k = catalogIdentityKey(fresh)
            val prev = existingByKey[k]
            merged[k] = if (prev != null) {
                prev.copy(
                    ownerDisplayName = fresh.ownerDisplayName,
                    title = fresh.title.ifBlank { prev.title },
                    episodeNote = fresh.episodeNote ?: prev.episodeNote,
                    artistCredit = fresh.artistCredit.ifBlank { prev.artistCredit },
                    durationMs = if (fresh.durationMs > 0L) fresh.durationMs else prev.durationMs,
                    updatedAt = fresh.updatedAt
                )
            } else {
                fresh
            }
        }
        return matchCatalogWithLibrary(merged.values.toList(), localTracks)
    }

    fun matchCatalogWithLibrary(
        catalogItems: List<CatalogTrackEntity>,
        localTracks: List<TrackEntity>
    ): List<CatalogTrackEntity> {
        if (catalogItems.isEmpty()) return emptyList()
        val activeTracksById = localTracks.associateBy { it.id }

        // Global map of tracks already claimed by an ARTIST owner (manual links first)
        val claimedArtistOwnersByTrackId = mutableMapOf<Long, MutableSet<String>>()
        val claimedWorkOwnersByTrackId = mutableMapOf<Long, MutableSet<String>>()
        catalogItems.forEach { item ->
            val tid = item.matchedTrackId ?: return@forEach
            if (!activeTracksById.containsKey(tid)) return@forEach
            if (item.isManualMatch || item.matchScore >= adaptiveMatchThresholdFor(item)) {
                if (item.ownerType == CatalogOwnerType.ARTIST) {
                    claimedArtistOwnersByTrackId.getOrPut(tid) { mutableSetOf() }.add(item.ownerKey)
                } else {
                    claimedWorkOwnersByTrackId.getOrPut(tid) { mutableSetOf() }.add("${item.ownerType.name}|${item.ownerKey}")
                }
            }
        }

        // Group by owner so 1-to-1 assignment prevents duplicate track binding within the same catalog owner
        val result = MutableList(catalogItems.size) { catalogItems[it] }
        val indicesByOwner = catalogItems.indices.groupBy { idx ->
            val item = catalogItems[idx]
            "${item.ownerType.name}|${item.ownerKey}"
        }

        indicesByOwner.values.forEach { ownerIndices ->
            val usedTrackIds = mutableSetOf<Long>()

            // Pass 1: preserve valid manual matches first
            ownerIndices.forEach { idx ->
                val item = catalogItems[idx]
                val tid = item.matchedTrackId
                if (item.isManualMatch && tid != null && activeTracksById.containsKey(tid)) {
                    usedTrackIds += tid
                    result[idx] = item.copy(matchScore = 100)
                }
            }

            // Pass 2: score every candidate pair for non-manual entries using adaptive threshold & conflict guard
            val candidatePairs = mutableListOf<Triple<Int, TrackEntity, Int>>()
            ownerIndices.forEach { idx ->
                val item = catalogItems[idx]
                if (item.isManualMatch && item.matchedTrackId != null && activeTracksById.containsKey(item.matchedTrackId)) {
                    return@forEach
                }
                val requiredThreshold = adaptiveMatchThresholdFor(item)
                localTracks.forEach { track ->
                    if (track.id !in usedTrackIds) {
                        val score = scoreTrackAgainstCatalogItem(
                            track = track,
                            catalog = item,
                            claimedArtistOwnersByTrackId = claimedArtistOwnersByTrackId,
                            claimedWorkOwnersByTrackId = claimedWorkOwnersByTrackId
                        )
                        if (score >= requiredThreshold) {
                            candidatePairs += Triple(idx, track, score)
                        }
                    }
                }
            }

            // Greedy highest-score 1-to-1 binding
            val assignedCatalogIdx = mutableSetOf<Int>()
            candidatePairs.sortedByDescending { it.third }.forEach { (idx, track, score) ->
                if (idx !in assignedCatalogIdx && track.id !in usedTrackIds) {
                    val item = catalogItems[idx]
                    assignedCatalogIdx += idx
                    usedTrackIds += track.id
                    if (item.ownerType == CatalogOwnerType.ARTIST) {
                        claimedArtistOwnersByTrackId.getOrPut(track.id) { mutableSetOf() }.add(item.ownerKey)
                    } else {
                        claimedWorkOwnersByTrackId.getOrPut(track.id) { mutableSetOf() }.add("${item.ownerType.name}|${item.ownerKey}")
                    }
                    result[idx] = item.copy(
                        matchedTrackId = track.id,
                        matchScore = score,
                        isManualMatch = false
                    )
                }
            }

            // Clear stale non-manual matches that no longer meet adaptive threshold or conflict guards
            ownerIndices.forEach { idx ->
                val current = result[idx]
                if (!current.isManualMatch && idx !in assignedCatalogIdx && current.matchedTrackId != null) {
                    result[idx] = current.copy(matchedTrackId = null, matchScore = 0)
                }
                if (current.isManualMatch && current.matchedTrackId != null && !activeTracksById.containsKey(current.matchedTrackId)) {
                    result[idx] = current.copy(matchedTrackId = null, matchScore = 0, isManualMatch = false)
                }
            }
        }
        return result
    }

    /**
     * Bidirectional catalog classification across the whole library (associated, uncertain, absent).
     */
    fun evaluateCatalogStatuses(
        catalogItems: List<CatalogTrackEntity>,
        allLibraryTracks: List<TrackEntity>
    ): List<CatalogEvaluationItem> {
        val byId = allLibraryTracks.associateBy { it.id }
        val claimedArtistOwnersByTrackId = mutableMapOf<Long, MutableSet<String>>()
        val claimedWorkOwnersByTrackId = mutableMapOf<Long, MutableSet<String>>()
        catalogItems.forEach { item ->
            val tid = item.matchedTrackId ?: return@forEach
            if (!byId.containsKey(tid)) return@forEach
            if (item.isManualMatch || item.matchScore >= adaptiveMatchThresholdFor(item)) {
                if (item.ownerType == CatalogOwnerType.ARTIST) {
                    claimedArtistOwnersByTrackId.getOrPut(tid) { mutableSetOf() }.add(item.ownerKey)
                } else {
                    claimedWorkOwnersByTrackId.getOrPut(tid) { mutableSetOf() }.add("${item.ownerType.name}|${item.ownerKey}")
                }
            }
        }

        return catalogItems.map { item ->
            val threshold = adaptiveMatchThresholdFor(item)
            val directTrack = item.matchedTrackId?.let { byId[it] }
            if (directTrack != null) {
                val status = if (item.isManualMatch || item.matchScore >= threshold) {
                    CatalogAssociationStatus.ASSOCIATED_CONFIRMED
                } else {
                    CatalogAssociationStatus.UNCERTAIN
                }
                CatalogEvaluationItem(
                    catalog = item,
                    status = status,
                    bestLocalCandidate = directTrack,
                    bestScore = item.matchScore.coerceAtLeast(if (item.isManualMatch) 100 else threshold)
                )
            } else {
                var bestTrack: TrackEntity? = null
                var bestScore = 0
                allLibraryTracks.forEach { t ->
                    val s = scoreTrackAgainstCatalogItem(
                        track = t,
                        catalog = item,
                        claimedArtistOwnersByTrackId = claimedArtistOwnersByTrackId,
                        claimedWorkOwnersByTrackId = claimedWorkOwnersByTrackId
                    )
                    if (s > bestScore) {
                        bestScore = s
                        bestTrack = t
                    }
                }
                val uncertainFloor = if (threshold >= 90) 65 else 54
                val status = if (bestTrack != null && bestScore in uncertainFloor until threshold) {
                    CatalogAssociationStatus.UNCERTAIN
                } else {
                    CatalogAssociationStatus.ABSENT
                }
                CatalogEvaluationItem(
                    catalog = item,
                    status = status,
                    bestLocalCandidate = if (status == CatalogAssociationStatus.UNCERTAIN) bestTrack else null,
                    bestScore = bestScore
                )
            }
        }
    }

    /**
     * Finds library tracks that match an Artist/Anime/Film/Series by filename, folder, or V3 cues
     * even if they are not yet linked to any catalog entry (PRESENT_UNASSOCIATED).
     */
    fun findPresentUnassociatedTracksForOwner(
        ownerType: CatalogOwnerType,
        ownerDisplayName: String,
        catalogItems: List<CatalogTrackEntity>,
        allLibraryTracks: List<TrackEntity>
    ): List<TrackEntity> {
        val linkedIds = catalogItems.mapNotNull { it.matchedTrackId }.toSet()
        return allLibraryTracks.filter { track ->
            if (track.id in linkedIds) return@filter false
            when (ownerType) {
                CatalogOwnerType.ARTIST -> {
                    if (isTrackOwnedByDifferentArtist(track, ownerDisplayName)) return@filter false
                    val primary = track.artist.isNotBlank() && recognitionEngine.artistMatches(ownerDisplayName, track.artist)
                    val featured = track.featuredArtists.isNotBlank() &&
                        recognitionEngine.artistMatches(ownerDisplayName, track.featuredArtists)
                    val albumArtist = track.albumArtist.isNotBlank() &&
                        recognitionEngine.artistMatches(ownerDisplayName, track.albumArtist)
                    val inFilename = track.artist.isBlank() && containsWholePhrase(track.fileName, ownerDisplayName)
                    primary || featured || albumArtist || inFilename
                }
                CatalogOwnerType.ANIME, CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> {
                    localAnimeMatchesOwner(track, ownerDisplayName)
                }
            }
        }
    }

    /**
     * Adaptive matching threshold depending on catalog title specificity:
     * - 1-word short title (<= 4 chars): 95% + metadata corroboration required
     * - 1-word standard title (>= 5 chars): 90% + metadata corroboration required
     * - 2-word title: 84%-87%
     * - 3+ word distinctive title: 76%
     */
    internal fun adaptiveMatchThresholdFor(catalog: CatalogTrackEntity): Int {
        val folded = V3NormalizationEngine.foldForComparison(catalog.title)
            .ifBlank { catalog.normalizedTitle.ifBlank { NameSimilarity.normalize(catalog.title) } }
        if (folded.isBlank()) return 95
        val tokens = folded.split(' ').filter { it.isNotBlank() }
        val compactLen = folded.replace(" ", "").length
        return when {
            tokens.size <= 1 && compactLen <= 4 -> 95
            tokens.size <= 1 -> 90
            tokens.size == 2 && compactLen <= 8 -> 87
            tokens.size == 2 -> 84
            else -> 76
        }
    }

    internal fun scoreTrackAgainstCatalogItem(
        track: TrackEntity,
        catalog: CatalogTrackEntity,
        claimedArtistOwnersByTrackId: Map<Long, Set<String>> = emptyMap(),
        claimedWorkOwnersByTrackId: Map<Long, Set<String>> = emptyMap()
    ): Int {
        val catFolded = V3NormalizationEngine.foldForComparison(catalog.title)
            .ifBlank { catalog.normalizedTitle.ifBlank { NameSimilarity.normalize(catalog.title) } }
        val catNorm = NameSimilarity.normalize(catalog.title).ifBlank { catFolded }
        if (catFolded.isBlank() && catNorm.isBlank()) return 0

        // 1. Strict Conflict Protection ("si une chanson est déjà associée à un autre artiste, on ne touche pas")
        if (catalog.ownerType == CatalogOwnerType.ARTIST) {
            if (isTrackOwnedByDifferentArtist(track, catalog.ownerDisplayName)) {
                return 0
            }
            val claimedBy = claimedArtistOwnersByTrackId[track.id].orEmpty()
            val ownerAlsoCredited = trackMatchesArtistOwner(track, catalog.ownerDisplayName)
            if (claimedBy.isNotEmpty() && catalog.ownerKey !in claimedBy && !ownerAlsoCredited) {
                return 0
            }
        } else {
            val locks = track.lockedManualFields()
            val existingWork = track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle?.takeIf { it.isNotBlank() }
            if (existingWork != null &&
                (ManualLockField.WORK in locks ||
                    track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER ||
                    track.confidenceStatus == ConfidenceStatus.CONFIRMED_AUTO) &&
                !localAnimeMatchesOwner(track, catalog.ownerDisplayName)
            ) {
                return 0
            }
            val ownerFullKey = "${catalog.ownerType.name}|${catalog.ownerKey}"
            val claimedWorks = claimedWorkOwnersByTrackId[track.id].orEmpty()
            if (claimedWorks.isNotEmpty() && ownerFullKey !in claimedWorks) {
                return 0
            }
        }

        val catTokens = (catNorm.ifBlank { catFolded }).split(' ').filter { it.length >= 2 || it.all(Char::isDigit) }
        val isSingleWordTitle = catTokens.size <= 1
        val catCharLen = (catNorm.ifBlank { catFolded }).replace(" ", "").length

        // 2. Title similarity without naive substring false positives
        val candidates = buildLocalTrackTitleCandidates(track)
        var bestTitleSim = 0

        for (cand in candidates) {
            val candFold = V3NormalizationEngine.foldForComparison(cand)
            val candNorm = NameSimilarity.normalize(cand).ifBlank { candFold }
            if (candNorm.isBlank()) continue
            if (candNorm == catNorm || (candFold.isNotBlank() && candFold == catFolded)) {
                bestTitleSim = 100
                break
            }

            val candTokens = candNorm.split(' ').filter { it.length >= 2 || it.all(Char::isDigit) }
            var sim = NameSimilarity.evaluatePair(cand, catalog.title)?.similarityPercent ?: 0

            // Single-word titles must NOT auto-match multi-word track titles via token containment alone
            if (isSingleWordTitle && candTokens.size > 1) {
                sim = minOf(sim, 68)
            } else if (!isSingleWordTitle && candTokens.size >= 2 && abs(candTokens.size - catTokens.size) <= 1) {
                if (containsWholePhrase(candNorm, catNorm) || containsWholePhrase(catNorm, candNorm)) {
                    sim = maxOf(sim, 82)
                }
            }

            if (sim > bestTitleSim) bestTitleSim = sim
        }

        // 3. Theme OP/ED number fallback inside same anime when title wasn't clean in filename
        var roleBonus = 0
        var roleConflictPenalty = 0
        var hasRoleCorroboration = false
        if (catalog.ownerType == CatalogOwnerType.ANIME && catalog.themeType != null) {
            val combinedLocal = "${track.fileName} ${track.title} ${track.folderPath}".lowercase()
            val clues = recognitionEngine.parseClues(track)
            val localThemeType = track.animeThemeType ?: clues.themeType
            val localThemeNum = track.animeThemeNumber ?: clues.themeNumber

            if (localThemeType == catalog.themeType) {
                roleBonus += 8
                hasRoleCorroboration = true
                if (catalog.themeNumber != null && localThemeNum == catalog.themeNumber) {
                    roleBonus += 14
                    if (bestTitleSim < 55 && localAnimeMatchesOwner(track, catalog.ownerDisplayName)) {
                        bestTitleSim = maxOf(bestTitleSim, 72)
                    }
                } else if (catalog.themeNumber != null && localThemeNum != null && localThemeNum != catalog.themeNumber) {
                    roleConflictPenalty += 22
                }
            } else if (localThemeType != null && localThemeType != catalog.themeType) {
                roleConflictPenalty += 18
            } else if (catalog.themeType == AnimeThemeType.OPENING && Regex("\\b(op|opening)\\b").containsMatchIn(combinedLocal)) {
                roleBonus += 6
                hasRoleCorroboration = true
            }
        }

        if (bestTitleSim < 58) return 0

        // 4. Multi-signal metadata corroboration (artist, featured, albumArtist, composer, grouping, filename, folder, work, duration)
        var ownerBonus = 0
        var hasStrongMetadataCorroboration = false
        val metadataArtistPool = listOf(
            track.artist,
            track.featuredArtists,
            track.albumArtist,
            track.composer
        ).filter { it.isNotBlank() && !isPlaceholderArtist(it) }
            .joinToString(", ")

        when (catalog.ownerType) {
            CatalogOwnerType.ARTIST -> {
                val explicitOwnerMatch = trackMatchesArtistOwner(track, catalog.ownerDisplayName)
                val fileOrFolderOwnerMatch = containsWholePhrase(track.fileName, catalog.ownerDisplayName) ||
                    containsWholePhrase(track.folderPath, catalog.ownerDisplayName) ||
                    containsWholePhrase(track.grouping, catalog.ownerDisplayName)

                if (explicitOwnerMatch) {
                    ownerBonus += 14
                    hasStrongMetadataCorroboration = true
                } else if (fileOrFolderOwnerMatch) {
                    ownerBonus += 10
                    hasStrongMetadataCorroboration = true
                }

                if (catalog.artistCredit.isNotBlank() && metadataArtistPool.isNotBlank() &&
                    recognitionEngine.artistMatches(catalog.artistCredit, metadataArtistPool)
                ) {
                    ownerBonus += 4
                    hasStrongMetadataCorroboration = true
                }
            }
            CatalogOwnerType.ANIME, CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> {
                if (localAnimeMatchesOwner(track, catalog.ownerDisplayName)) {
                    ownerBonus += 12
                    hasStrongMetadataCorroboration = true
                }
                if (catalog.artistCredit.isNotBlank() && metadataArtistPool.isNotBlank() &&
                    recognitionEngine.artistMatches(catalog.artistCredit, metadataArtistPool)
                ) {
                    ownerBonus += 8
                    hasStrongMetadataCorroboration = true
                }
                if (hasRoleCorroboration) {
                    hasStrongMetadataCorroboration = true
                }
            }
        }

        var durationBonus = 0
        var hasDurationCorroboration = false
        if (catalog.durationMs > 0L && track.durationMs > 0L) {
            val diff = abs(catalog.durationMs - track.durationMs)
            when {
                diff <= 5_000L -> {
                    durationBonus = 8
                    hasDurationCorroboration = true
                }
                diff <= 12_000L -> {
                    durationBonus = 4
                    hasDurationCorroboration = true
                }
                diff >= 45_000L -> durationBonus = -18
            }
        }

        val rawScore = (bestTitleSim + ownerBonus + roleBonus + durationBonus - roleConflictPenalty).coerceIn(0, 100)

        // 5. Adaptive Safety Gate for 1-word / short titles:
        // - If a 1-word catalog title only weakly matched a multi-word track title (e.g. "Forever" vs "Forever Young"),
        //   artist/duration bonuses must NOT promote a different song above the match threshold.
        if (isSingleWordTitle && bestTitleSim < 80 && roleBonus < 14) {
            return minOf(rawScore, 64)
        }
        // - Without metadata/context corroboration, a 1-word / short title must NEVER be auto-confirmed!
        if (isSingleWordTitle || catCharLen <= 5) {
            if (catalog.ownerType == CatalogOwnerType.ARTIST) {
                if (!hasStrongMetadataCorroboration) {
                    // No artist/filename/folder/composer metadata corroborates this single-word title
                    return minOf(rawScore, 68)
                }
            } else {
                if (!hasStrongMetadataCorroboration && !hasDurationCorroboration) {
                    return minOf(rawScore, 68)
                }
            }
        }

        return rawScore
    }

    private fun isPlaceholderArtist(raw: String): Boolean {
        val norm = raw.trim().lowercase()
        return norm.isBlank() ||
            norm == "unknown" ||
            norm == "<unknown>" ||
            norm == "unknown artist" ||
            norm == "artiste inconnu" ||
            norm == "various artists" ||
            norm == "various" ||
            norm == "va" ||
            norm == "v.a."
    }

    private fun trackMatchesArtistOwner(track: TrackEntity, ownerDisplayName: String): Boolean {
        val candidates = listOf(
            track.artist,
            track.featuredArtists,
            track.albumArtist,
            track.composer
        ).filter { it.isNotBlank() && !isPlaceholderArtist(it) }
        return candidates.any { recognitionEngine.artistMatches(ownerDisplayName, it) }
    }

    private fun isTrackOwnedByDifferentArtist(track: TrackEntity, targetArtistOwner: String): Boolean {
        val primaryArtists = listOf(track.artist, track.albumArtist)
            .filter { it.isNotBlank() && !isPlaceholderArtist(it) }
        if (primaryArtists.isEmpty()) return false
        // If the track already has an identified primary/album artist, ONLY touch if targetArtistOwner matches it or featuredArtists
        return !trackMatchesArtistOwner(track, targetArtistOwner)
    }

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        if (haystack.isBlank() || needle.isBlank()) return false
        val h = V3NormalizationEngine.foldForComparison(haystack)
        val n = V3NormalizationEngine.foldForComparison(needle)
        if (h.isBlank() || n.length < 3) return false
        if (h == n) return true
        return Regex("""(?:^|\s)${Regex.escape(n)}(?:$|\s)""").containsMatchIn(h)
    }

    private fun localAnimeMatchesOwner(track: TrackEntity, ownerDisplayName: String): Boolean {
        val aliases = V3NormalizationEngine.allKnownAliasesFor(ownerDisplayName)
        val clues = recognitionEngine.parseClues(track)
        val workFields = listOfNotNull(track.animeTitle, track.ostWorkTitle, clues.structured?.workTitle)
        if (workFields.any { field -> aliases.any { alias -> recognitionEngine.titleMatches(alias, field) } }) {
            return true
        }
        val foldedPathAndFile = V3NormalizationEngine.foldForComparison("${track.fileName} ${track.folderPath}")
        return aliases.any { alias ->
            val fa = V3NormalizationEngine.foldForComparison(alias)
            fa.length >= 3 && Regex("""(?:^|\s)${Regex.escape(fa)}(?:$|\s)""").containsMatchIn(foldedPathAndFile)
        }
    }

    private fun buildLocalTrackTitleCandidates(track: TrackEntity): List<String> {
        val out = linkedSetOf<String>()
        val rawBase = V3NormalizationEngine.stripTechnicalAndPromoNoise(track.fileName.substringBeforeLast('.'))
        fun addClean(raw: String) {
            val c = raw
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace("_", " ")
                .replace(Regex("^\\d{1,3}\\s*[-.]\\s*"), "")
                .replace(Regex("\\b(?:op|opening|ed|ending|ost|insert\\s*song)\\s*#?\\d{0,2}\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (c.isNotBlank()) out.add(c)
        }
        if (track.title.isNotBlank()) {
            out.add(track.title.trim())
            addClean(track.title)
        }
        if (rawBase.isNotBlank()) {
            out.add(rawBase.trim())
            addClean(rawBase)
            if (rawBase.contains(" - ")) {
                rawBase.split(" - ").forEach { part ->
                    addClean(part)
                }
            }
        }
        val clues = recognitionEngine.parseClues(track)
        out.addAll(clues.cleanTitleVariants)
        return out.toList()
    }

    fun applyCatalogAssociationToTrack(
        track: TrackEntity,
        catalog: CatalogTrackEntity,
        userConfirmed: Boolean
    ): TrackEntity {
        val locks = track.lockedManualFields()
        val rawBase = track.fileName.substringBeforeLast('.')
        val normCurrent = NameSimilarity.normalize(track.title)
        val hasRawAudioExtension = Regex("""(?i)\.(?:mp3|flac|m4a|aac|ogg|opus|wav|wma|alac)$""")
            .containsMatchIn(track.title.trim())
        val shouldUpgradeTitle = ManualLockField.TITLE !in locks && (
            userConfirmed ||
                track.title.isBlank() ||
                track.title.equals(rawBase, ignoreCase = true) ||
                hasRawAudioExtension ||
                normCurrent == "unknown" ||
                Regex("""^(?:track|piste|audio|song|untitled)\s*\d*$""").matches(normCurrent)
            )
        val updatedTitle = if (shouldUpgradeTitle && catalog.title.isNotBlank()) {
            catalog.title
        } else {
            track.title.ifBlank { catalog.title }
        }
        val canAssignArtist = ManualLockField.ARTIST !in locks || track.artist.isBlank()

        val base = when (catalog.ownerType) {
            CatalogOwnerType.ARTIST -> track.copy(
                title = updatedTitle,
                artist = if (canAssignArtist) catalog.ownerDisplayName else track.artist,
                singer = "",
                album = "",
                year = null,
                animeSeasonOrArc = null,
                modeValidated = true,
                confidenceStatus = if (userConfirmed) ConfidenceStatus.CONFIRMED_USER else track.confidenceStatus
            )
            CatalogOwnerType.ANIME -> {
                val effectiveType = catalog.themeType ?: track.animeThemeType ?: AnimeThemeType.OST
                val effectiveNum = if (effectiveType == AnimeThemeType.OST || effectiveType == AnimeThemeType.INSERT_SONG) {
                    null
                } else {
                    catalog.themeNumber ?: track.animeThemeNumber
                }
                val promotedArtist = if (canAssignArtist && track.artist.isBlank() && catalog.artistCredit.isNotBlank()) {
                    catalog.artistCredit
                } else track.artist
                track.copy(
                    title = updatedTitle,
                    artist = promotedArtist,
                    singer = "",
                    album = "",
                    year = null,
                    animeSeasonOrArc = null,
                    recognitionMode = RecognitionMode.ANIME,
                    modeValidated = true,
                    animeTitle = catalog.ownerDisplayName,
                    ostWorkTitle = if (effectiveType == AnimeThemeType.OST) catalog.ownerDisplayName else track.ostWorkTitle,
                    ostWorkType = "Animé",
                    animeThemeType = effectiveType,
                    animeThemeNumber = effectiveNum,
                    confidenceStatus = if (userConfirmed) ConfidenceStatus.CONFIRMED_USER else track.confidenceStatus
                )
            }
            CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> {
                val typeLabel = if (catalog.ownerType == CatalogOwnerType.FILM) "Film" else "Série"
                val promotedArtist = if (canAssignArtist && track.artist.isBlank() && catalog.artistCredit.isNotBlank()) {
                    catalog.artistCredit
                } else track.artist
                track.copy(
                    title = updatedTitle,
                    artist = promotedArtist,
                    singer = "",
                    album = "",
                    year = null,
                    animeSeasonOrArc = null,
                    recognitionMode = RecognitionMode.OST,
                    modeValidated = true,
                    animeTitle = null,
                    ostWorkTitle = catalog.ownerDisplayName,
                    ostWorkType = typeLabel,
                    animeThemeType = AnimeThemeType.OST,
                    animeThemeNumber = null,
                    confidenceStatus = if (userConfirmed) ConfidenceStatus.CONFIRMED_USER else track.confidenceStatus
                )
            }
        }
        return if (userConfirmed) {
            val newLocks = when (catalog.ownerType) {
                CatalogOwnerType.ARTIST -> setOf(ManualLockField.TITLE, ManualLockField.ARTIST)
                CatalogOwnerType.ANIME -> setOf(ManualLockField.TITLE, ManualLockField.WORK, ManualLockField.CATEGORY, ManualLockField.THEME_NUMBER)
                CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> setOf(ManualLockField.TITLE, ManualLockField.WORK, ManualLockField.CATEGORY)
            }
            base.withLockedManualFields(newLocks)
        } else {
            base
        }
    }

    private fun catalogIdentityKey(item: CatalogTrackEntity): String {
        val norm = item.normalizedTitle.ifBlank { NameSimilarity.normalize(item.title) }
        return "${item.ownerType.name}|${item.ownerKey}|$norm|${item.themeType?.name ?: ""}|${item.themeNumber ?: -1}"
    }
}
