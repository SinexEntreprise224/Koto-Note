package com.example.data.recognition

import com.example.data.local.CatalogTrackEntity
import com.example.data.local.TrackEntity
import com.example.data.remote.NetworkModule
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.NameSimilarity
import com.example.domain.model.RecognitionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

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

            // Pass 2: score every candidate pair for non-manual entries
            val candidatePairs = mutableListOf<Triple<Int, TrackEntity, Int>>()
            ownerIndices.forEach { idx ->
                val item = catalogItems[idx]
                if (item.isManualMatch && item.matchedTrackId != null && activeTracksById.containsKey(item.matchedTrackId)) {
                    return@forEach
                }
                localTracks.forEach { track ->
                    if (track.id !in usedTrackIds) {
                        val score = scoreTrackAgainstCatalogItem(track, item)
                        if (score >= 70) {
                            candidatePairs += Triple(idx, track, score)
                        }
                    }
                }
            }

            // Greedy highest-score 1-to-1 binding
            val assignedCatalogIdx = mutableSetOf<Int>()
            candidatePairs.sortedByDescending { it.third }.forEach { (idx, track, score) ->
                if (idx !in assignedCatalogIdx && track.id !in usedTrackIds) {
                    assignedCatalogIdx += idx
                    usedTrackIds += track.id
                    result[idx] = catalogItems[idx].copy(
                        matchedTrackId = track.id,
                        matchScore = score,
                        isManualMatch = false
                    )
                }
            }

            // Clear stale non-manual matches that no longer match any active track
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

    internal fun scoreTrackAgainstCatalogItem(track: TrackEntity, catalog: CatalogTrackEntity): Int {
        val catNorm = catalog.normalizedTitle.ifBlank { NameSimilarity.normalize(catalog.title) }
        if (catNorm.isBlank()) return 0

        val candidates = buildLocalTrackTitleCandidates(track)
        var bestTitleSim = 0

        for (cand in candidates) {
            val candNorm = NameSimilarity.normalize(cand)
            if (candNorm.isBlank()) continue
            if (candNorm == catNorm) {
                bestTitleSim = 100
                break
            }
            val sim = NameSimilarity.evaluatePair(cand, catalog.title)?.similarityPercent ?: 0
            if (sim > bestTitleSim) bestTitleSim = sim
            if (candNorm.length >= 4 && catNorm.length >= 4 && (candNorm.contains(catNorm) || catNorm.contains(candNorm))) {
                bestTitleSim = maxOf(bestTitleSim, 84)
            }
        }

        // Theme OP/ED number fallback inside same anime when title wasn't clean in filename
        var roleBonus = 0
        var roleConflictPenalty = 0
        if (catalog.ownerType == CatalogOwnerType.ANIME && catalog.themeType != null) {
            val combinedLocal = "${track.fileName} ${track.title} ${track.folderPath}".lowercase()
            val clues = recognitionEngine.parseClues(track)
            val localThemeType = track.animeThemeType ?: clues.themeType
            val localThemeNum = track.animeThemeNumber ?: clues.themeNumber

            if (localThemeType == catalog.themeType) {
                roleBonus += 8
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
            }
        }

        if (bestTitleSim < 60) return 0

        var ownerBonus = 0
        when (catalog.ownerType) {
            CatalogOwnerType.ARTIST -> {
                if (track.artist.isNotBlank() && recognitionEngine.artistMatches(catalog.ownerDisplayName, track.artist)) {
                    ownerBonus += 12
                } else if (track.fileName.contains(catalog.ownerDisplayName, ignoreCase = true) ||
                    track.folderPath.contains(catalog.ownerDisplayName, ignoreCase = true)
                ) {
                    ownerBonus += 8
                }
                if (catalog.artistCredit.isNotBlank() && track.artist.isNotBlank() &&
                    recognitionEngine.artistMatches(catalog.artistCredit, track.artist)
                ) {
                    ownerBonus += 4
                }
            }
            CatalogOwnerType.ANIME, CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> {
                if (localAnimeMatchesOwner(track, catalog.ownerDisplayName)) {
                    ownerBonus += 12
                }
                if (catalog.artistCredit.isNotBlank() && track.artist.isNotBlank() &&
                    recognitionEngine.artistMatches(catalog.artistCredit, track.artist)
                ) {
                    ownerBonus += 6
                }
            }
        }

        val durationBonus = if (catalog.durationMs > 0L && track.durationMs > 0L) {
            val diff = abs(catalog.durationMs - track.durationMs)
            when {
                diff <= 5_000L -> 6
                diff <= 15_000L -> 2
                diff >= 45_000L -> -12
                else -> 0
            }
        } else 0

        return (bestTitleSim + ownerBonus + roleBonus + durationBonus - roleConflictPenalty).coerceIn(0, 100)
    }

    private fun localAnimeMatchesOwner(track: TrackEntity, ownerDisplayName: String): Boolean {
        val workFields = listOfNotNull(track.animeTitle, track.ostWorkTitle)
        if (workFields.any { recognitionEngine.titleMatches(ownerDisplayName, it) }) return true
        return track.fileName.contains(ownerDisplayName, ignoreCase = true) ||
            track.folderPath.contains(ownerDisplayName, ignoreCase = true)
    }

    private fun buildLocalTrackTitleCandidates(track: TrackEntity): List<String> {
        val out = linkedSetOf<String>()
        val rawBase = track.fileName.substringBeforeLast('.')
        fun addClean(raw: String) {
            val c = raw
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace("_", " ")
                .replace(Regex("^\\d{1,3}\\s*[-.]\\s*"), "")
                .replace(Regex("\\b(?:op|opening|ed|ending|ost)\\s*#?\\d{0,2}\\b", RegexOption.IGNORE_CASE), " ")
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
        val updatedTitle = track.title.ifBlank { catalog.title }
        return when (catalog.ownerType) {
            CatalogOwnerType.ARTIST -> track.copy(
                title = if (userConfirmed) catalog.title else updatedTitle,
                artist = catalog.ownerDisplayName,
                singer = "",
                album = "",
                year = null,
                animeSeasonOrArc = null,
                modeValidated = true,
                confidenceStatus = if (userConfirmed) ConfidenceStatus.CONFIRMED_USER else track.confidenceStatus
            )
            CatalogOwnerType.ANIME -> track.copy(
                title = if (userConfirmed) catalog.title else updatedTitle,
                artist = track.artist.ifBlank { catalog.artistCredit },
                singer = "",
                album = "",
                year = null,
                animeSeasonOrArc = null,
                recognitionMode = RecognitionMode.ANIME,
                modeValidated = true,
                animeTitle = catalog.ownerDisplayName,
                ostWorkTitle = if (catalog.themeType == AnimeThemeType.OST) catalog.ownerDisplayName else track.ostWorkTitle,
                ostWorkType = "Animé",
                animeThemeType = catalog.themeType ?: track.animeThemeType ?: AnimeThemeType.OST,
                animeThemeNumber = catalog.themeNumber ?: track.animeThemeNumber,
                confidenceStatus = if (userConfirmed) ConfidenceStatus.CONFIRMED_USER else track.confidenceStatus
            )
            CatalogOwnerType.FILM, CatalogOwnerType.SERIES -> {
                val typeLabel = if (catalog.ownerType == CatalogOwnerType.FILM) "Film" else "Série"
                track.copy(
                    title = if (userConfirmed) catalog.title else updatedTitle,
                    artist = track.artist.ifBlank { catalog.artistCredit },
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
    }

    private fun catalogIdentityKey(item: CatalogTrackEntity): String {
        val norm = item.normalizedTitle.ifBlank { NameSimilarity.normalize(item.title) }
        return "${item.ownerType.name}|${item.ownerKey}|$norm|${item.themeType?.name ?: ""}|${item.themeNumber ?: -1}"
    }
}
