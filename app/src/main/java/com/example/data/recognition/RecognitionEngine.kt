package com.example.data.recognition

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.lyrics.FrenchTransliterator
import com.example.data.lyrics.LyricsAggregator
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.remote.AtTheme
import com.example.data.remote.NetworkModule
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.IdentificationCompleteness
import com.example.domain.model.IdentificationField
import com.example.domain.model.RecognitionMode
import com.example.domain.model.VideoAvailabilityStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.text.Normalizer
import kotlin.math.abs

data class ParsedPathClues(
    val titleCandidate: String,
    val cleanTitleVariants: List<String>,
    val artistCandidate: String?,
    val singerCandidate: String?,
    val verifiedWorkTitle: String?,
    val folderSearchHint: String?,
    val themeType: AnimeThemeType?,
    val themeNumber: Int?,
    val hasExplicitAnimeCue: Boolean,
    val hasExplicitOstCue: Boolean
)

class RecognitionEngine(
    private val context: Context,
    private val metadataEngine: AudioMetadataEngine
) {
    private val mbRateMutex = Mutex()
    private var lastMbRequestMs = 0L

    private val genericFolderNames = setOf(
        "music", "musique", "musiques", "download", "downloads", "téléchargements", "telechargements",
        "telegram", "telegram audio", "telegram documents", "whatsapp", "whatsapp audio",
        "snaptube", "snaptube audio", "vidmate", "ytmp3", "youtube", "record", "recordings",
        "sounds", "media", "audio", "documents", "files", "songs", "mp3", "tracks", "playlists",
        "unknown", "ost", "anime", "animes", "soundtrack", "0", "emulated", "storage", "root",
        "internal storage", "external", "sdcard"
    )

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun parseClues(track: TrackEntity): ParsedPathClues {
        val rawBaseName = track.fileName.substringBeforeLast('.')
        var cleaned = rawBaseName
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(
                Regex(
                    "\\((official|audio|video|hd|hq|flac|320kbps|128kbps|lyrics|mv|clip|tv\\s*size|full|nightcore|remaster(ed)?)\\)",
                    RegexOption.IGNORE_CASE
                ),
                " "
            )
            .replace("_", " ")
            .replace(Regex("^\\d{1,3}\\s*[-.]\\s*"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val combinedPath = "${track.folderPath} $rawBaseName ${track.genre}".lowercase()
        val hasOstCue = Regex("\\b(ost|soundtrack|score|bande originale|bgm|original score)\\b")
            .containsMatchIn(combinedPath)

        val opEdRegex = Regex(
            "\\b(?:(op|opening)\\s*#?(\\d{1,2})?|(ed|ending)\\s*#?(\\d{1,2})?)\\b",
            RegexOption.IGNORE_CASE
        )
        val match = opEdRegex.find("${track.folderPath} $rawBaseName")
        var themeType: AnimeThemeType? = track.animeThemeType
        var themeNumber: Int? = track.animeThemeNumber
        val hasAnimeCue = track.animeTitle?.isNotBlank() == true ||
            match != null ||
            Regex("\\b(anime|animethemes|crunchyroll)\\b").containsMatchIn(combinedPath)

        if (match != null) {
            val isOp = match.groupValues[1].isNotBlank()
            val num = (match.groupValues[2].ifBlank { match.groupValues[4] }).toIntOrNull()
            if (themeType == null) {
                themeType = if (isOp) AnimeThemeType.OPENING else AnimeThemeType.ENDING
            }
            if (themeNumber == null && num != null) themeNumber = num
            cleaned = cleaned.replace(opEdRegex, " ").replace(Regex("\\s+"), " ").trim()
        }

        val singerCandidate: String? = null
        val featRegex = Regex("(?:feat\\.?|ft\\.?|avec|cv\\.?)\\s+([^()\\[\\]-]+)", RegexOption.IGNORE_CASE)
        var artistCandidate = track.artist
            .takeIf { it.isNotBlank() && !it.equals("unknown", true) && !it.equals("<unknown>", true) }
        featRegex.find(cleaned)?.let { fm ->
            if (artistCandidate == null) {
                artistCandidate = fm.groupValues[1].trim()
            }
            cleaned = cleaned.replace(fm.value, " ").replace(Regex("\\s+"), " ").trim()
        }

        var titleCandidate = track.title.takeIf {
            it.isNotBlank() &&
                !it.equals(rawBaseName, ignoreCase = true) &&
                !it.equals("unknown", true)
        } ?: cleaned

        if (cleaned.contains(" - ")) {
            val parts = cleaned.split(" - ", limit = 2)
            if (parts.size == 2) {
                val left = parts[0].trim()
                val right = parts[1].trim()
                if (artistCandidate == null && left.isNotBlank()) artistCandidate = left
                if (titleCandidate == cleaned && right.isNotBlank()) titleCandidate = right
            }
        }

        val folderSegments = track.folderPath
            .split('/', '\\')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val nonGenericFolder = folderSegments.lastOrNull { it.lowercase() !in genericFolderNames }

        // Discard any previously saved animeTitle / ostWorkTitle that actually came from a folder name
        val folderNamesLower = folderSegments.map { it.lowercase() }.toSet()
        val verifiedAnime = track.animeTitle?.takeIf { title ->
            title.isNotBlank() &&
                (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER ||
                    (title.lowercase() !in folderNamesLower && title.lowercase() !in genericFolderNames))
        }
        val verifiedOst = track.ostWorkTitle?.takeIf { title ->
            title.isNotBlank() &&
                (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER ||
                    (title.lowercase() !in folderNamesLower && title.lowercase() !in genericFolderNames))
        }

        val variants = buildTitleVariants(titleCandidate.ifBlank { rawBaseName }, cleaned)
        return ParsedPathClues(
            titleCandidate = variants.first(),
            cleanTitleVariants = variants,
            artistCandidate = artistCandidate,
            singerCandidate = singerCandidate,
            verifiedWorkTitle = verifiedAnime ?: verifiedOst,
            folderSearchHint = nonGenericFolder,
            themeType = themeType,
            themeNumber = themeNumber,
            hasExplicitAnimeCue = hasAnimeCue,
            hasExplicitOstCue = hasOstCue
        )
    }

    private fun buildTitleVariants(primary: String, cleanedFileName: String): List<String> {
        val list = linkedSetOf<String>()
        fun addNormalized(raw: String) {
            val v = raw
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (v.length >= 2) list.add(v)
        }
        addNormalized(primary)
        addNormalized(cleanedFileName)
        primary.split('/', '~', '|').forEach { addNormalized(it) }
        if (list.isEmpty()) list.add(primary.ifBlank { "track" })
        return list.toList()
    }

    suspend fun identifyTrack(
        track: TrackEntity,
        modeOverride: RecognitionMode? = null
    ): TrackEntity = withContext(Dispatchers.IO) {
        val clues = parseClues(track)
        val attemptNum = track.researchAttempts + 1

        if (!isNetworkAvailable()) {
            val resolvedMode = modeOverride ?: track.recognitionMode
            val updatedOffline = track.copy(
                recognitionMode = resolvedMode,
                title = clues.titleCandidate,
                artist = track.artist.ifBlank { clues.artistCandidate.orEmpty() },
                singer = "",
                album = "",
                year = null,
                animeSeasonOrArc = null,
                animeTitle = if (resolvedMode == RecognitionMode.ANIME) clues.verifiedWorkTitle else null,
                ostWorkTitle = if (resolvedMode == RecognitionMode.OST) clues.verifiedWorkTitle else null,
                animeThemeType = if (resolvedMode == RecognitionMode.ANIME) clues.themeType else track.animeThemeType,
                animeThemeNumber = if (resolvedMode == RecognitionMode.ANIME) clues.themeNumber else track.animeThemeNumber,
                plainLyrics = null,
                researchAttempts = attemptNum,
                lastAnalyzedAt = System.currentTimeMillis()
            )
            val comp = updatedOffline.computeCompleteness()
            val offlineScore = computeOfflineScore(comp)
            return@withContext updatedOffline.copy(
                confidenceScore = offlineScore,
                confidenceStatus = finalizeConfidenceStatus(offlineScore, comp),
                identificationExplanation = ""
            )
        }

        val resolvedMode: RecognitionMode
        val autoDetectedModeValidated: Boolean

        if (modeOverride != null) {
            resolvedMode = modeOverride
            autoDetectedModeValidated = true
        } else if (track.modeValidated) {
            resolvedMode = track.recognitionMode
            autoDetectedModeValidated = true
        } else {
            val detected = detectTrueModeOnline(track, clues)
            resolvedMode = detected.first
            autoDetectedModeValidated = detected.second
        }

        return@withContext when (resolvedMode) {
            RecognitionMode.ANIME -> identifyAnimeTrack(track, clues, autoDetectedModeValidated, attemptNum)
            RecognitionMode.CLASSIC_MUSIC -> identifyClassicMusicTrack(track, clues, autoDetectedModeValidated, attemptNum)
            RecognitionMode.OST -> identifyOstTrack(track, clues, autoDetectedModeValidated, attemptNum)
        }
    }

    suspend fun reIdentifySingleField(
        track: TrackEntity,
        field: IdentificationField
    ): TrackEntity = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) return@withContext track
        val clues = parseClues(track)
        val searchTitle = track.title.ifBlank { clues.titleCandidate }
        val searchArtist = track.artist.ifBlank { clues.artistCandidate.orEmpty() }
        val workHint = track.animeTitle ?: track.ostWorkTitle ?: clues.verifiedWorkTitle

        var updated = track
        when (field) {
            IdentificationField.TYPE -> {
                val (detectedMode, validated) = detectTrueModeOnline(track.copy(modeValidated = false), clues)
                val full = when (detectedMode) {
                    RecognitionMode.ANIME -> identifyAnimeTrack(track, clues, validated, track.researchAttempts + 1)
                    RecognitionMode.OST -> identifyOstTrack(track, clues, validated, track.researchAttempts + 1)
                    RecognitionMode.CLASSIC_MUSIC -> identifyClassicMusicTrack(track, clues, validated, track.researchAttempts + 1)
                }
                updated = track.copy(
                    recognitionMode = full.recognitionMode,
                    modeValidated = full.modeValidated,
                    animeTitle = full.animeTitle,
                    animeSeasonOrArc = null,
                    animeThemeType = full.animeThemeType,
                    animeThemeNumber = full.animeThemeNumber,
                    ostWorkTitle = full.ostWorkTitle,
                    ostWorkType = full.ostWorkType
                )
            }
            IdentificationField.ARTIST -> {
                val cross = crossEnrichAudioSources(
                    title = searchTitle,
                    artist = "",
                    singer = "",
                    album = workHint.orEmpty(),
                    durationMs = track.durationMs,
                    needArtist = true,
                    needSinger = false,
                    needArtwork = false,
                    needVideo = false
                )
                var newArtist = cross.artist?.takeIf { it.isNotBlank() }
                if (newArtist.isNullOrBlank()) {
                    val atRes = runCatching {
                        NetworkModule.animeThemesApi.searchSong(searchTitle).songs
                            .firstOrNull { titleMatches(searchTitle, it.title.orEmpty()) }
                            ?.artists?.mapNotNull { it.name }?.joinToString(", ")
                    }.getOrNull()
                    if (!atRes.isNullOrBlank()) newArtist = atRes
                }
                if (!newArtist.isNullOrBlank()) {
                    updated = track.copy(artist = newArtist)
                }
            }
            IdentificationField.ARTWORK -> {
                var artUrl: String? = null
                if (track.recognitionMode == RecognitionMode.ANIME && !track.animeTitle.isNullOrBlank()) {
                    artUrl = runCatching {
                        NetworkModule.jikanApi.searchAnime(track.animeTitle, limit = 3).data.firstOrNull()
                            ?.images?.jpg?.let { it.largeImageUrl ?: it.imageUrl }
                    }.getOrNull()
                    if (artUrl.isNullOrBlank()) {
                        artUrl = runCatching {
                            NetworkModule.searchAniListAnime(track.animeTitle, perPage = 4)
                                .firstOrNull {
                                    titleMatches(track.animeTitle, it.title?.romaji.orEmpty()) ||
                                        titleMatches(track.animeTitle, it.title?.english.orEmpty())
                                }
                                ?.coverImage?.let { it.extraLarge ?: it.large ?: it.medium }
                        }.getOrNull()
                    }
                }
                if (artUrl.isNullOrBlank()) {
                    val cross = crossEnrichAudioSources(
                        title = searchTitle,
                        artist = searchArtist,
                        singer = "",
                        album = workHint.orEmpty(),
                        durationMs = track.durationMs,
                        needArtist = false,
                        needSinger = false,
                        needArtwork = true,
                        needVideo = false
                    )
                    artUrl = cross.artworkUrl
                }
                if (!artUrl.isNullOrBlank()) {
                    val cached = downloadAndCacheArt(artUrl, "field_art_${track.id}_${System.currentTimeMillis()}")
                    updated = track.copy(
                        artworkRemoteUrl = artUrl,
                        artworkLocalPath = cached ?: track.artworkLocalPath
                    )
                }
            }
            IdentificationField.LYRICS -> {
                val lrc = fetchLyricsWithFallback(
                    titleVariants = listOf(searchTitle) + clues.cleanTitleVariants,
                    artist = searchArtist,
                    album = workHint,
                    durationMs = track.durationMs
                )
                val synced = lrc.syncedLrc
                    ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
                    ?.let { FrenchTransliterator.transliterateLrc(it) }
                if (!synced.isNullOrBlank()) {
                    updated = track.copy(
                        syncedLyricsLrc = synced,
                        plainLyrics = null,
                        lyricsSource = lrc.source ?: "Synchronisé"
                    )
                }
            }
        }

        val comp = updated.computeCompleteness()
        val finalScore = computeCombinedScore(updated.confidenceScore.coerceAtLeast(30), comp)
        updated.copy(
            researchAttempts = track.researchAttempts + 1,
            lastAnalyzedAt = System.currentTimeMillis(),
            confidenceScore = finalScore,
            confidenceStatus = finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = ""
        )
    }

    private suspend fun detectTrueModeOnline(
        track: TrackEntity,
        clues: ParsedPathClues
    ): Pair<RecognitionMode, Boolean> {
        if (clues.hasExplicitAnimeCue) {
            return RecognitionMode.ANIME to true
        }
        if (clues.hasExplicitOstCue) {
            return RecognitionMode.OST to true
        }

        val titleQuery = clues.cleanTitleVariants.first()
        val animeSongHit = runCatching {
            val res = NetworkModule.animeThemesApi.searchSong(titleQuery)
            res.songs.firstOrNull { song ->
                song.animethemes.isNotEmpty() && titleMatches(titleQuery, song.title.orEmpty())
            }
        }.getOrNull()

        if (animeSongHit != null) {
            return RecognitionMode.ANIME to true
        }

        val workHint = clues.verifiedWorkTitle ?: clues.folderSearchHint
        if (!workHint.isNullOrBlank()) {
            val showHit = runCatching {
                NetworkModule.tvMazeApi.searchShows(workHint).firstOrNull()?.show
            }.getOrNull()
            if (showHit != null && titleMatches(workHint, showHit.name)) {
                return RecognitionMode.OST to true
            }
        }

        return track.recognitionMode to false
    }

    private suspend fun identifyAnimeTrack(
        track: TrackEntity,
        clues: ParsedPathClues,
        modeValidatedInitially: Boolean,
        attemptNum: Int
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = track.artist.ifBlank { clues.artistCandidate.orEmpty() }
        var resolvedSinger = track.singer.ifBlank { clues.singerCandidate.orEmpty() }
        // Respect user-configured anime/role/number so search is faster & personalized
        val userConfiguredAnime = track.animeTitle?.takeIf { it.isNotBlank() && (track.modeValidated || track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) }
        val userConfiguredRole = if (userConfiguredAnime != null) track.animeThemeType else null
        val userConfiguredNum = if (userConfiguredAnime != null) track.animeThemeNumber else null

        var resolvedAnime: String? = userConfiguredAnime ?: clues.verifiedWorkTitle
        var resolvedArc: String? = if (resolvedAnime != null) track.animeSeasonOrArc else null
        var resolvedType = userConfiguredRole ?: clues.themeType
        var resolvedNumber = userConfiguredNum ?: clues.themeNumber
        var modeValidated = modeValidatedInitially || userConfiguredAnime != null
        var artworkUrl: String? = track.artworkRemoteUrl
        var artworkSpecific = track.artworkIsThemeSpecific
        var score = if (resolvedArtist.isNotBlank()) 25 else 15

        // FAST PERSONALIZED PATH: if user configured Anime (+ OP/ED #N or OST), query Jikan & AnimeThemes directly for that anime first!
        var jikanFallbackTitle: String? = null
        if (!resolvedAnime.isNullOrBlank()) {
            val targetAnime = resolvedAnime!!
            runCatching {
                val jikanSearch = NetworkModule.jikanApi.searchAnime(targetAnime, limit = 5)
                val malAnime = jikanSearch.data.firstOrNull { candidate ->
                    titleMatches(targetAnime, candidate.title) ||
                        titleMatches(targetAnime, candidate.titleEnglish.orEmpty())
                } ?: jikanSearch.data.firstOrNull()

                if (malAnime != null) {
                    jikanFallbackTitle = malAnime.title
                    if (artworkUrl.isNullOrBlank()) {
                        artworkUrl = malAnime.images?.jpg?.largeImageUrl ?: malAnime.images?.jpg?.imageUrl
                    }
                    if (resolvedType != AnimeThemeType.OST) {
                        val themes = NetworkModule.jikanApi.getAnimeThemes(malAnime.malId).data
                        val wantedList = when (resolvedType) {
                            AnimeThemeType.OPENING -> themes?.openings.orEmpty()
                            AnimeThemeType.ENDING -> themes?.endings.orEmpty()
                            else -> themes?.openings.orEmpty() + themes?.endings.orEmpty()
                        }
                        val matchedLine = when {
                            resolvedNumber != null -> wantedList.firstOrNull {
                                it.trimStart().startsWith("${resolvedNumber}:") ||
                                    it.trimStart().startsWith("#${resolvedNumber}:")
                            }
                            else -> wantedList.firstOrNull { line ->
                                clues.cleanTitleVariants.any { v -> line.contains(v, ignoreCase = true) }
                            }
                        } ?: wantedList.takeIf { it.size == 1 }?.firstOrNull()

                        if (matchedLine != null) {
                            modeValidated = true
                            extractTitleFromMalThemeString(matchedLine)?.let { resolvedTitle = it }
                            extractSingerFromMalThemeString(matchedLine)?.let { s ->
                                if (resolvedSinger.isBlank()) resolvedSinger = s
                                if (resolvedArtist.isBlank()) resolvedArtist = s
                            }
                            score += 35
                        }
                    }
                }
            }

            if (artworkUrl.isNullOrBlank() || resolvedArc.isNullOrBlank()) {
                runCatching {
                    val aniMedia = NetworkModule.searchAniListAnime(targetAnime, perPage = 4)
                    val aniHit = aniMedia.firstOrNull { m ->
                        titleMatches(targetAnime, m.title?.romaji.orEmpty()) ||
                            titleMatches(targetAnime, m.title?.english.orEmpty())
                    } ?: aniMedia.firstOrNull()
                    if (aniHit != null) {
                        if (artworkUrl.isNullOrBlank()) {
                            artworkUrl = aniHit.coverImage?.extraLarge
                                ?: aniHit.coverImage?.large
                                ?: aniHit.coverImage?.medium
                        }
                        if (resolvedArc.isNullOrBlank()) {
                            resolvedArc = listOfNotNull(
                                aniHit.season?.lowercase()?.replaceFirstChar { it.uppercase() },
                                (aniHit.seasonYear ?: aniHit.startDate?.year)?.toString()
                            ).joinToString(" ").ifBlank { null }
                        }
                    }
                }
            }

            val animeSearchTerm = (jikanFallbackTitle ?: targetAnime).trim()
            runCatching {
                val response = NetworkModule.animeThemesApi.searchAnime(animeSearchTerm)
                val bestAnime = response.anime.firstOrNull { a ->
                    titleMatches(animeSearchTerm, a.name) || titleMatches(targetAnime, a.name)
                } ?: response.anime.firstOrNull()

                if (bestAnime != null) {
                    resolvedArc = listOfNotNull(bestAnime.season, bestAnime.year?.toString()).joinToString(" ").ifBlank { resolvedArc }
                    if (artworkUrl.isNullOrBlank()) {
                        artworkUrl = bestAnime.images.firstOrNull { it.facet.equals("Large Cover", true) }?.link
                            ?: bestAnime.images.firstOrNull()?.link
                    }
                    if (resolvedType != AnimeThemeType.OST) {
                        val matchedTheme = findBestAnimeTheme(
                            themes = bestAnime.animethemes,
                            clues = clues.copy(themeType = resolvedType, themeNumber = resolvedNumber)
                        )
                        if (matchedTheme != null) {
                            if (userConfiguredRole == null) {
                                val isOp = matchedTheme.type.equals("OP", ignoreCase = true)
                                resolvedType = if (isOp) AnimeThemeType.OPENING else AnimeThemeType.ENDING
                            }
                            if (userConfiguredNum == null) {
                                resolvedNumber = matchedTheme.sequence ?: resolvedNumber ?: 1
                            }
                            matchedTheme.song?.title?.takeIf { it.isNotBlank() }?.let { resolvedTitle = it }
                            val performers = matchedTheme.song?.artists?.mapNotNull { it.name }?.joinToString(", ")
                            if (!performers.isNullOrBlank()) {
                                if (resolvedArtist.isBlank()) resolvedArtist = performers
                                if (resolvedSinger.isBlank()) resolvedSinger = performers
                            }
                            score += 10
                        }
                    }
                }
            }
        } else {
            // Standard discovery when Anime isn't yet assigned
            for (titleVariant in clues.cleanTitleVariants) {
                val foundViaSong = runCatching {
                    val res = NetworkModule.animeThemesApi.searchSong(titleVariant)
                    val candidates = res.songs.filter { song ->
                        song.animethemes.isNotEmpty() && titleMatches(titleVariant, song.title.orEmpty())
                    }
                    val song = candidates.firstOrNull { s ->
                        resolvedArtist.isBlank() || s.artists.any { a -> artistMatches(resolvedArtist, a.name.orEmpty()) }
                    } ?: candidates.firstOrNull() ?: return@runCatching false

                    val theme = song.animethemes.firstOrNull {
                        resolvedType == null ||
                            (resolvedType == AnimeThemeType.OPENING && it.type.equals("OP", true)) ||
                            (resolvedType == AnimeThemeType.ENDING && it.type.equals("ED", true))
                    } ?: song.animethemes.first()

                    song.title?.takeIf { it.isNotBlank() }?.let { resolvedTitle = it }
                    val performers = song.artists.mapNotNull { it.name }.joinToString(", ")
                    if (performers.isNotBlank()) {
                        if (resolvedArtist.isBlank()) resolvedArtist = performers
                        if (resolvedSinger.isBlank()) resolvedSinger = performers
                    }
                    theme.anime?.let { a ->
                        if (a.name.isNotBlank()) resolvedAnime = a.name
                        resolvedArc = listOfNotNull(a.season, a.year?.toString()).joinToString(" ").ifBlank { resolvedArc }
                        val cover = a.images.firstOrNull { it.facet.equals("Large Cover", true) }?.link
                            ?: a.images.firstOrNull()?.link
                        if (!cover.isNullOrBlank()) artworkUrl = cover
                    }
                    resolvedType = if (theme.type.equals("ED", true)) AnimeThemeType.ENDING else AnimeThemeType.OPENING
                    resolvedNumber = theme.sequence ?: resolvedNumber ?: 1
                    modeValidated = true
                    score += 40
                    true
                }.getOrDefault(false)
                if (foundViaSong) break
            }

            val queryHint = (resolvedAnime ?: clues.titleCandidate).trim()
            runCatching {
                val jikanSearch = NetworkModule.jikanApi.searchAnime(resolvedAnime ?: queryHint)
                val malAnime = jikanSearch.data.firstOrNull { candidate ->
                    resolvedAnime == null || titleMatches(resolvedAnime!!, candidate.title) ||
                        titleMatches(resolvedAnime!!, candidate.titleEnglish.orEmpty())
                } ?: jikanSearch.data.firstOrNull()

                if (malAnime != null) {
                    val animeTitleToUse = malAnime.titleEnglish?.takeIf { it.isNotBlank() } ?: malAnime.title
                    jikanFallbackTitle = malAnime.title
                    if (resolvedAnime.isNullOrBlank() &&
                        (clues.hasExplicitAnimeCue || titleMatches(queryHint, malAnime.title) || titleMatches(queryHint, animeTitleToUse))
                    ) {
                        resolvedAnime = animeTitleToUse
                    }
                    val themes = NetworkModule.jikanApi.getAnimeThemes(malAnime.malId).data
                    val opHit = themes?.openings?.firstOrNull { op ->
                        clues.cleanTitleVariants.any { v -> op.contains(v, ignoreCase = true) } ||
                            (resolvedType == AnimeThemeType.OPENING && resolvedNumber != null && op.startsWith("${resolvedNumber}:"))
                    }
                    val edHit = themes?.endings?.firstOrNull { ed ->
                        clues.cleanTitleVariants.any { v -> ed.contains(v, ignoreCase = true) } ||
                            (resolvedType == AnimeThemeType.ENDING && resolvedNumber != null && ed.startsWith("${resolvedNumber}:"))
                    }
                    val matchedLine = opHit ?: edHit
                    if (matchedLine != null) {
                        resolvedAnime = animeTitleToUse
                        resolvedType = if (opHit != null) AnimeThemeType.OPENING else AnimeThemeType.ENDING
                        modeValidated = true
                        extractTitleFromMalThemeString(matchedLine)?.let { resolvedTitle = it }
                        extractSingerFromMalThemeString(matchedLine)?.let { s ->
                            if (resolvedSinger.isBlank()) resolvedSinger = s
                            if (resolvedArtist.isBlank()) resolvedArtist = s
                        }
                        score += 20
                    }
                    if (artworkUrl.isNullOrBlank() && resolvedAnime != null) {
                        artworkUrl = malAnime.images?.jpg?.largeImageUrl ?: malAnime.images?.jpg?.imageUrl
                    }
                }
            }
        }

        // 2. Cross-verify missing artist/singer/artwork/clean title via Deezer + iTunes + MusicBrainz
        val cross = crossEnrichAudioSources(
            title = resolvedTitle,
            artist = resolvedArtist,
            singer = resolvedSinger,
            album = resolvedAnime.orEmpty(),
            durationMs = track.durationMs,
            needArtist = resolvedArtist.isBlank(),
            needSinger = resolvedSinger.isBlank(),
            needArtwork = artworkUrl.isNullOrBlank(),
            needVideo = false
        )
        if (cross.matched && !cross.title.isNullOrBlank()) resolvedTitle = cross.title
        if (resolvedArtist.isBlank() && !cross.artist.isNullOrBlank()) resolvedArtist = cross.artist
        if (resolvedSinger.isBlank() && !cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
        if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) artworkUrl = cross.artworkUrl
        if (cross.matched) score += 10

        // 3. Strictly synced lyrics via internal multi-source aggregator
        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedAnime,
            durationMs = track.durationMs
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 10

        if (resolvedArtist.isBlank() && !lrcRes.discoveredArtist.isNullOrBlank()) {
            resolvedArtist = lrcRes.discoveredArtist
        }

        val cachedArt = downloadAndCacheArt(artworkUrl, "anime_${track.id}_${resolvedAnime?.hashCode() ?: 0}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val updated = track.copy(
            recognitionMode = RecognitionMode.ANIME,
            modeValidated = modeValidated,
            title = resolvedTitle,
            artist = resolvedArtist,
            singer = "",
            album = "",
            year = null,
            animeTitle = resolvedAnime,
            animeSeasonOrArc = null,
            animeThemeType = resolvedType,
            animeThemeNumber = resolvedNumber,
            artworkLocalPath = cachedArt,
            artworkRemoteUrl = artworkUrl,
            artworkIsThemeSpecific = artworkSpecific,
            syncedLyricsLrc = transliteratedSynced,
            plainLyrics = null,
            lyricsSource = if (transliteratedSynced != null) "Synchronisé" else null,
            videoStreamUrl = null,
            videoTitle = null,
            videoSource = null,
            videoStatus = VideoAvailabilityStatus.UNAVAILABLE,
            videoLimitationReason = null,
            researchAttempts = attemptNum,
            lastAnalyzedAt = System.currentTimeMillis()
        )
        val comp = updated.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return updated.copy(
            confidenceScore = finalScore,
            confidenceStatus = finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = ""
        )
    }

    private suspend fun identifyClassicMusicTrack(
        track: TrackEntity,
        clues: ParsedPathClues,
        modeValidatedInitially: Boolean,
        attemptNum: Int
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = track.artist.ifBlank { clues.artistCandidate.orEmpty() }
        var resolvedSinger = track.singer.ifBlank { clues.singerCandidate.orEmpty() }
        var resolvedAlbum = track.album
        var resolvedYear = track.year
        var modeValidated = modeValidatedInitially
        var artworkUrl: String? = track.artworkRemoteUrl
        var score = if (resolvedArtist.isNotBlank()) 20 else 10

        for (variant in clues.cleanTitleVariants) {
            val cross = crossEnrichAudioSources(
                title = variant,
                artist = resolvedArtist,
                singer = resolvedSinger,
                album = resolvedAlbum,
                durationMs = track.durationMs,
                needArtist = true,
                needSinger = true,
                needArtwork = true,
                needVideo = false
            )
            if (cross.matched) {
                if (!cross.title.isNullOrBlank()) resolvedTitle = cross.title
                if (!cross.artist.isNullOrBlank()) resolvedArtist = cross.artist
                if (!cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
                if (resolvedAlbum.isBlank() && !cross.album.isNullOrBlank()) resolvedAlbum = cross.album
                if (resolvedYear == null) resolvedYear = cross.year
                if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) artworkUrl = cross.artworkUrl
                modeValidated = true
                score += 45
                break
            }
        }

        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedAlbum,
            durationMs = track.durationMs
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 15

        if (resolvedArtist.isBlank() && !lrcRes.discoveredArtist.isNullOrBlank()) {
            resolvedArtist = lrcRes.discoveredArtist
            modeValidated = true
            val artRetry = crossEnrichAudioSources(
                title = resolvedTitle,
                artist = resolvedArtist,
                singer = "",
                album = "",
                durationMs = track.durationMs,
                needArtist = false,
                needSinger = false,
                needArtwork = artworkUrl.isNullOrBlank(),
                needVideo = false
            )
            if (artworkUrl.isNullOrBlank() && !artRetry.artworkUrl.isNullOrBlank()) artworkUrl = artRetry.artworkUrl
        }

        val cachedArt = downloadAndCacheArt(artworkUrl, "music_${track.id}_${resolvedArtist.hashCode()}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val updated = track.copy(
            recognitionMode = RecognitionMode.CLASSIC_MUSIC,
            modeValidated = modeValidated,
            title = resolvedTitle,
            artist = resolvedArtist,
            singer = "",
            album = "",
            year = null,
            animeTitle = null,
            animeSeasonOrArc = null,
            artworkLocalPath = cachedArt,
            artworkRemoteUrl = artworkUrl,
            artworkIsThemeSpecific = false,
            syncedLyricsLrc = transliteratedSynced,
            plainLyrics = null,
            lyricsSource = if (transliteratedSynced != null) "Synchronisé" else null,
            videoStreamUrl = null,
            videoTitle = null,
            videoSource = null,
            videoStatus = VideoAvailabilityStatus.UNAVAILABLE,
            videoLimitationReason = null,
            researchAttempts = attemptNum,
            lastAnalyzedAt = System.currentTimeMillis()
        )
        val comp = updated.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return updated.copy(
            confidenceScore = finalScore,
            confidenceStatus = finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = ""
        )
    }

    private suspend fun identifyOstTrack(
        track: TrackEntity,
        clues: ParsedPathClues,
        modeValidatedInitially: Boolean,
        attemptNum: Int
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = track.artist.ifBlank { clues.artistCandidate.orEmpty() }
        var resolvedSinger = track.singer.ifBlank { clues.singerCandidate.orEmpty() }
        val userConfiguredWork = track.ostWorkTitle?.takeIf {
            it.isNotBlank() && (track.modeValidated || track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER)
        }
        var resolvedWork = userConfiguredWork ?: clues.verifiedWorkTitle ?: track.album.takeIf { it.isNotBlank() }
        var resolvedWorkType = track.ostWorkType ?: "Série / Film / Œuvre"
        var resolvedAlbum = track.album
        var resolvedYear = track.year
        var modeValidated = modeValidatedInitially || userConfiguredWork != null
        var artworkUrl: String? = track.artworkRemoteUrl
        var score = if (resolvedArtist.isNotBlank() || !resolvedWork.isNullOrBlank()) 25 else 15

        val workQuery = resolvedWork ?: clues.folderSearchHint ?: resolvedTitle
        runCatching {
            val shows = NetworkModule.tvMazeApi.searchShows(workQuery)
            val bestShow = shows.firstOrNull { s ->
                s.show != null && titleMatches(workQuery, s.show.name)
            }?.show
            if (bestShow != null) {
                if (userConfiguredWork == null) resolvedWork = bestShow.name
                if (track.ostWorkType.isNullOrBlank()) resolvedWorkType = "Série TV"
                if (resolvedYear == null) resolvedYear = bestShow.premiered?.take(4)?.toIntOrNull()
                if (artworkUrl.isNullOrBlank()) artworkUrl = bestShow.image?.original ?: bestShow.image?.medium
                modeValidated = true
                score += 25
            }
        }

        if (artworkUrl.isNullOrBlank()) {
            runCatching {
                val jikan = NetworkModule.jikanApi.searchAnime(workQuery)
                val hit = jikan.data.firstOrNull {
                    titleMatches(workQuery, it.title) || titleMatches(workQuery, it.titleEnglish.orEmpty())
                }
                if (hit != null) {
                    if (userConfiguredWork == null) resolvedWork = hit.titleEnglish?.takeIf { it.isNotBlank() } ?: hit.title
                    if (track.ostWorkType.isNullOrBlank()) {
                        resolvedWorkType = if (hit.type.equals("Movie", true)) "Film" else "Animé (OST)"
                    }
                    if (resolvedYear == null) resolvedYear = hit.year
                    artworkUrl = hit.images?.jpg?.largeImageUrl ?: hit.images?.jpg?.imageUrl
                    modeValidated = true
                    score += 25
                }
            }
        }

        if (artworkUrl.isNullOrBlank()) {
            runCatching {
                val aniMedia = NetworkModule.searchAniListAnime(workQuery, perPage = 4)
                val aniHit = aniMedia.firstOrNull {
                    titleMatches(workQuery, it.title?.romaji.orEmpty()) ||
                        titleMatches(workQuery, it.title?.english.orEmpty())
                }
                if (aniHit != null) {
                    if (userConfiguredWork == null) {
                        resolvedWork = aniHit.title?.english?.takeIf { it.isNotBlank() }
                            ?: aniHit.title?.romaji?.takeIf { it.isNotBlank() }
                            ?: resolvedWork
                    }
                    if (track.ostWorkType.isNullOrBlank()) {
                        resolvedWorkType = if (aniHit.format.equals("MOVIE", true)) "Film" else "Animé (OST)"
                    }
                    if (resolvedYear == null) resolvedYear = aniHit.seasonYear ?: aniHit.startDate?.year
                    artworkUrl = aniHit.coverImage?.extraLarge ?: aniHit.coverImage?.large ?: aniHit.coverImage?.medium
                    modeValidated = true
                    score += 25
                }
            }
        }

        val cross = crossEnrichAudioSources(
            title = resolvedTitle,
            artist = resolvedArtist,
            singer = resolvedSinger,
            album = resolvedWork.orEmpty(),
            durationMs = track.durationMs,
            needArtist = true,
            needSinger = true,
            needArtwork = artworkUrl.isNullOrBlank(),
            needVideo = false
        )
        if (cross.matched && !cross.title.isNullOrBlank()) resolvedTitle = cross.title
        if (resolvedArtist.isBlank() && !cross.artist.isNullOrBlank()) resolvedArtist = cross.artist
        if (resolvedSinger.isBlank() && !cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
        if (resolvedAlbum.isBlank() && !cross.album.isNullOrBlank()) resolvedAlbum = cross.album
        if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) artworkUrl = cross.artworkUrl
        if (cross.matched) {
            modeValidated = true
            score += 20
        }

        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedWork,
            durationMs = track.durationMs
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 10

        val cachedArt = downloadAndCacheArt(artworkUrl, "ost_${track.id}_${resolvedWork?.hashCode() ?: 0}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val updated = track.copy(
            recognitionMode = RecognitionMode.OST,
            modeValidated = modeValidated,
            title = resolvedTitle,
            artist = resolvedArtist,
            singer = "",
            album = "",
            year = null,
            animeTitle = null,
            animeSeasonOrArc = null,
            ostWorkTitle = resolvedWork,
            ostWorkType = resolvedWorkType,
            ostWorkSummary = null,
            animeThemeType = AnimeThemeType.OST,
            animeThemeNumber = null,
            artworkLocalPath = cachedArt,
            artworkRemoteUrl = artworkUrl,
            syncedLyricsLrc = transliteratedSynced,
            plainLyrics = null,
            lyricsSource = if (transliteratedSynced != null) "Synchronisé" else null,
            videoStatus = VideoAvailabilityStatus.UNAVAILABLE,
            videoLimitationReason = null,
            researchAttempts = attemptNum,
            lastAnalyzedAt = System.currentTimeMillis()
        )
        val comp = updated.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return updated.copy(
            confidenceScore = finalScore,
            confidenceStatus = finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = ""
        )
    }

    private data class CrossEnrichResult(
        val matched: Boolean = false,
        val title: String? = null,
        val artist: String? = null,
        val singer: String? = null,
        val album: String? = null,
        val year: Int? = null,
        val artworkUrl: String? = null,
        val videoUrl: String? = null,
        val videoTitle: String? = null,
        val videoSource: String? = null
    )

    private suspend fun crossEnrichAudioSources(
        title: String,
        artist: String,
        singer: String,
        album: String,
        durationMs: Long,
        needArtist: Boolean,
        needSinger: Boolean,
        needArtwork: Boolean,
        needVideo: Boolean
    ): CrossEnrichResult {
        var matched = false
        var outTitle: String? = null
        var outArtist: String? = artist.takeIf { it.isNotBlank() }
        var outSinger: String? = singer.takeIf { it.isNotBlank() }
        var outAlbum: String? = album.takeIf { it.isNotBlank() }
        var outYear: Int? = null
        var outArt: String? = null
        var outVideoUrl: String? = null
        var outVideoTitle: String? = null
        var outVideoSource: String? = null

        val deezerQueries = buildList {
            if (artist.isNotBlank()) add("$artist $title")
            add(title)
            if (album.isNotBlank()) add("$title $album")
        }.distinct()

        for (dq in deezerQueries) {
            val dzHit = runCatching {
                val res = NetworkModule.deezerApi.searchTracks(dq)
                val valid = res.data.filter { item ->
                    val candTitle = item.titleShort ?: item.title.orEmpty()
                    val candArtist = item.artist?.name.orEmpty()
                    titleMatches(title, candTitle) &&
                        (artist.isBlank() || artistMatches(artist, candArtist))
                }
                pickClosestByDuration(valid, durationMs, maxToleranceMs = 25_000L) { (it.duration ?: 0) * 1000L }
            }.getOrNull()

            if (dzHit != null) {
                matched = true
                outTitle = dzHit.titleShort ?: dzHit.title
                val dzArtist = dzHit.artist?.name?.takeIf { it.isNotBlank() }
                if (needArtist && outArtist.isNullOrBlank() && dzArtist != null) outArtist = dzArtist
                if (needSinger && outSinger.isNullOrBlank()) {
                    outSinger = extractFeatSinger(dzHit.title.orEmpty()) ?: dzArtist
                }
                if (outAlbum.isNullOrBlank()) outAlbum = dzHit.album?.title
                if (needArtwork && outArt.isNullOrBlank()) {
                    outArt = dzHit.album?.coverXl ?: dzHit.album?.coverBig
                }
                break
            }
        }

        val effectiveArtist = outArtist ?: artist
        val mbQueries = buildList {
            if (effectiveArtist.isNotBlank()) {
                add("recording:\"$title\" AND artist:\"$effectiveArtist\"")
                add("$title $effectiveArtist")
            }
            add("recording:\"$title\"")
        }.distinct()

        for (mbq in mbQueries) {
            val mbHit = runCatching {
                rateLimitMusicBrainz()
                val res = NetworkModule.musicBrainzApi.searchRecordings(mbq)
                val valid = res.recordings.filter { rec ->
                    val credit = rec.artistCredit.mapNotNull { it.name ?: it.artist?.name }.joinToString(", ")
                    rec.score >= 65 &&
                        titleMatches(title, rec.title) &&
                        (effectiveArtist.isBlank() || artistMatches(effectiveArtist, credit))
                }
                pickClosestByDuration(valid, durationMs, maxToleranceMs = 25_000L) { it.length ?: 0L }
            }.getOrNull()

            if (mbHit != null) {
                matched = true
                if (outTitle.isNullOrBlank()) outTitle = mbHit.title.takeIf { it.isNotBlank() }
                val credit = mbHit.artistCredit.mapNotNull { it.name ?: it.artist?.name }.joinToString(", ")
                if (outArtist.isNullOrBlank() && credit.isNotBlank()) outArtist = credit

                val release = mbHit.releases.firstOrNull { it.coverArtArchive?.artwork == true }
                    ?: mbHit.releases.firstOrNull()
                if (release != null) {
                    if (outAlbum.isNullOrBlank()) outAlbum = release.title
                    if (outYear == null) outYear = release.date?.take(4)?.toIntOrNull()
                    if (needArtwork && outArt.isNullOrBlank() && release.coverArtArchive?.artwork == true) {
                        outArt = "https://coverartarchive.org/release/${release.id}/front-500"
                    }
                }

                if (needSinger || outSinger.isNullOrBlank()) {
                    runCatching {
                        rateLimitMusicBrainz()
                        val detail = NetworkModule.musicBrainzApi.getRecordingDetails(mbHit.id)
                        val vocalists = detail.relations
                            .filter { rel ->
                                rel.type.equals("vocal", true) ||
                                    (rel.type.equals("performer", true) &&
                                        rel.attributes.any { it.contains("vocal", true) })
                            }
                            .mapNotNull { it.artist?.name }
                            .distinct()
                        val composers = detail.relations
                            .filter { it.type.equals("composer", true) }
                            .mapNotNull { it.artist?.name }
                            .distinct()
                        if (vocalists.isNotEmpty()) {
                            outSinger = vocalists.joinToString(", ")
                        } else if (outSinger.isNullOrBlank() && credit.isNotBlank()) {
                            outSinger = credit
                        }
                        if (composers.isNotEmpty() && outArtist.isNullOrBlank()) {
                            outArtist = composers.joinToString(", ")
                        }
                    }
                }
                break
            }
        }

        val itunesTerm = listOfNotNull((outArtist ?: effectiveArtist).takeIf { it.isNotBlank() }, outTitle ?: title)
            .joinToString(" ")
        if ((needArtwork && outArt.isNullOrBlank()) || outArtist.isNullOrBlank() || outSinger.isNullOrBlank() || outAlbum.isNullOrBlank()) {
            runCatching {
                val itunes = NetworkModule.itunesApi.search(term = itunesTerm, media = "music", entity = "song", limit = 6)
                val valid = itunes.results.filter { item ->
                    titleMatches(outTitle ?: title, item.trackName.orEmpty()) &&
                        (effectiveArtist.isBlank() || artistMatches(effectiveArtist, item.artistName.orEmpty()))
                }
                val hit = pickClosestByDuration(valid, durationMs, maxToleranceMs = 25_000L) { it.trackTimeMillis ?: 0L }
                if (hit != null) {
                    matched = true
                    if (outTitle.isNullOrBlank()) outTitle = hit.trackName
                    if (outArtist.isNullOrBlank()) outArtist = hit.artistName
                    if (outSinger.isNullOrBlank()) {
                        outSinger = extractFeatSinger(hit.trackName.orEmpty()) ?: hit.artistName
                    }
                    if (outAlbum.isNullOrBlank()) outAlbum = hit.collectionName
                    if (outYear == null) outYear = hit.releaseDate?.take(4)?.toIntOrNull()
                    if (outArt.isNullOrBlank() && !hit.artworkUrl100.isNullOrBlank()) {
                        outArt = hit.artworkUrl100.replace("100x100bb", "600x600bb")
                    }
                }
            }
        }

        // Video queries disabled (Video tab removed from player)
        @Suppress("UNUSED_VARIABLE")
        val videoIgnored = needVideo

        return CrossEnrichResult(
            matched = matched,
            title = outTitle,
            artist = outArtist,
            singer = outSinger,
            album = outAlbum,
            year = outYear,
            artworkUrl = outArt,
            videoUrl = outVideoUrl,
            videoTitle = outVideoTitle,
            videoSource = outVideoSource
        )
    }

    private data class LyricsFetchResult(
        val syncedLrc: String? = null,
        val plainLrc: String? = null,
        val source: String? = null,
        val discoveredArtist: String? = null,
        val isInstrumental: Boolean = false
    )

    private suspend fun fetchLyricsWithFallback(
        titleVariants: List<String>,
        artist: String,
        @Suppress("UNUSED_PARAMETER") album: String?,
        durationMs: Long
    ): LyricsFetchResult {
        val agg = LyricsAggregator.fetchBestSyncedLyrics(
            titleVariants = titleVariants,
            artist = artist,
            durationMs = durationMs,
            titleMatchesFn = { q, c -> titleMatches(q, c) },
            artistMatchesFn = { q, c -> artistMatches(q, c) }
        )
        return LyricsFetchResult(
            syncedLrc = agg.syncedLrc,
            plainLrc = null,
            source = if (!agg.syncedLrc.isNullOrBlank()) "Synchronisé" else null,
            discoveredArtist = agg.discoveredArtist,
            isInstrumental = false
        )
    }

    internal suspend fun rateLimitMusicBrainz() {
        mbRateMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastMbRequestMs
            if (elapsed < 1050L) {
                delay(1050L - elapsed)
            }
            lastMbRequestMs = System.currentTimeMillis()
        }
    }

    private fun durationDiffMs(candMs: Long, targetMs: Long): Long {
        if (candMs <= 0L || targetMs <= 0L) return 0L
        return abs(candMs - targetMs)
    }

    private fun <T> pickClosestByDuration(
        items: List<T>,
        targetMs: Long,
        maxToleranceMs: Long = Long.MAX_VALUE,
        durationProvider: (T) -> Long
    ): T? {
        if (items.isEmpty()) return null
        if (targetMs <= 0L) return items.first()
        val withDur = items.filter { durationProvider(it) > 0L }
        if (withDur.isEmpty()) return items.first()
        val closest = withDur.minByOrNull { abs(durationProvider(it) - targetMs) } ?: return null
        val diff = abs(durationProvider(closest) - targetMs)
        return if (diff <= maxToleranceMs) closest else null
    }

    internal fun titleMatches(query: String, candidate: String): Boolean {
        val a = normalizeForMatch(query)
        val b = normalizeForMatch(candidate)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if ((a.length >= 4 && b.contains(a)) || (b.length >= 4 && a.contains(b))) return true
        val ta = a.split(' ').filter { it.length >= 2 }.toSet()
        val tb = b.split(' ').filter { it.length >= 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val intersection = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        return (intersection / union) >= 0.5
    }

    internal fun artistMatches(query: String, candidate: String): Boolean {
        val a = normalizeForMatch(query)
        val b = normalizeForMatch(candidate)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b || a.contains(b) || b.contains(a)) return true
        val ta = a.split(' ').filter { it.length >= 2 }.toSet()
        val tb = b.split(' ').filter { it.length >= 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val intersection = ta.intersect(tb).size
        return intersection >= 1 && (intersection.toDouble() / minOf(ta.size, tb.size)) >= 0.5
    }

    private fun normalizeForMatch(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        return nfd
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractFeatSinger(text: String): String? {
        val m = Regex("(?:feat\\.?|ft\\.?|avec|cv\\.?)\\s+([^()\\[\\]]+)", RegexOption.IGNORE_CASE).find(text)
        return m?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractTitleFromMalThemeString(raw: String): String? {
        val m = Regex("\"([^\"]+)\"").find(raw)
        return m?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun extractSingerFromMalThemeString(raw: String): String? {
        val m = Regex("\\bby\\s+([^(\\[]+)").find(raw)
        return m?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun findBestAnimeTheme(themes: List<AtTheme>, clues: ParsedPathClues): AtTheme? {
        if (themes.isEmpty()) return null
        if (clues.themeType != null && clues.themeType != AnimeThemeType.OST) {
            val wantedType = if (clues.themeType == AnimeThemeType.OPENING) "OP" else "ED"
            val matchingType = themes.filter { it.type.equals(wantedType, ignoreCase = true) }
            if (clues.themeNumber != null) {
                matchingType.firstOrNull { it.sequence == clues.themeNumber }?.let { return it }
            }
            matchingType.firstOrNull { theme ->
                val songTitle = theme.song?.title ?: return@firstOrNull false
                clues.cleanTitleVariants.any { v -> titleMatches(v, songTitle) }
            }?.let { return it }
            if (matchingType.isNotEmpty() && clues.themeNumber == null) return matchingType.first()
        }

        val byTitle = themes.firstOrNull { theme ->
            val songTitle = theme.song?.title ?: return@firstOrNull false
            clues.cleanTitleVariants.any { v -> titleMatches(v, songTitle) }
        }
        return byTitle ?: themes.firstOrNull()
    }

    internal fun downloadAndCacheArt(url: String?, key: String): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val req = Request.Builder().url(url).build()
            NetworkModule.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                metadataEngine.cacheArtworkBytes(bytes, key)
            }
        }.getOrNull()
    }

    private fun computeOfflineScore(comp: IdentificationCompleteness): Int =
        comp.percent.coerceIn(0, 80)

    private fun computeCombinedScore(sourceScore: Int, comp: IdentificationCompleteness): Int {
        val weighted = (sourceScore * 0.45f + comp.percent * 0.55f).toInt()
        return if (comp.isComplete) weighted.coerceIn(85, 100)
        else weighted.coerceAtMost(84)
    }

    private fun finalizeConfidenceStatus(
        score: Int,
        comp: IdentificationCompleteness
    ): ConfidenceStatus = when {
        comp.isComplete && score >= 80 -> ConfidenceStatus.CONFIRMED_AUTO
        comp.completedCount >= 2 || score >= 40 -> ConfidenceStatus.NEEDS_REVIEW
        else -> ConfidenceStatus.UNIDENTIFIED
    }

    private fun buildExplanation(@Suppress("UNUSED_PARAMETER") comp: IdentificationCompleteness): String = ""
}
