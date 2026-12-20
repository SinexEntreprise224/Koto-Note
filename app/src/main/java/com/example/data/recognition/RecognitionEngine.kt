package com.example.data.recognition

import com.example.data.remote.ProviderGate
import com.example.data.metadata.IsrcTagReader
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.local.lockedManualFields
import com.example.data.local.featsOrParsed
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
import com.example.domain.model.ManualLockField
import com.example.domain.model.MusicTypeV3
import com.example.domain.model.RecognitionMode
import com.example.domain.model.StructuredTrackAnalysis
import com.example.domain.model.VideoAvailabilityStatus
import com.example.domain.model.WorkTypeV3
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
    val hasExplicitOstCue: Boolean,
    val structured: StructuredTrackAnalysis? = null
)

class RecognitionEngine(
    private val context: Context,
    private val metadataEngine: AudioMetadataEngine,
    private val registeredWorkNamesProvider: suspend () -> Set<String> = { emptySet() }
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
        val structured = V3TrackParsingEngine.analyzeTrack(track)

        val folderSegments = track.folderPath
            .split('/', '\\')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val nonGenericFolder = folderSegments.lastOrNull { it.lowercase() !in genericFolderNames }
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

        val themeTypeFromV3 = when (structured.musicType) {
            MusicTypeV3.OP -> AnimeThemeType.OPENING
            MusicTypeV3.ED -> AnimeThemeType.ENDING
            MusicTypeV3.INSERT_SONG -> AnimeThemeType.INSERT_SONG
            MusicTypeV3.OST -> AnimeThemeType.OST
            MusicTypeV3.STANDARD -> null
        }
        val themeNumFromV3 = when (structured.musicType) {
            MusicTypeV3.OP -> structured.openingNumber
            MusicTypeV3.ED -> structured.endingNumber
            else -> null
        }

        val resolvedThemeType = track.animeThemeType ?: themeTypeFromV3
        val resolvedThemeNum = track.animeThemeNumber ?: themeNumFromV3
        val hasAnimeCue = structured.workType == WorkTypeV3.ANIME ||
            track.animeTitle?.isNotBlank() == true ||
            resolvedThemeType == AnimeThemeType.OPENING ||
            resolvedThemeType == AnimeThemeType.ENDING ||
            resolvedThemeType == AnimeThemeType.INSERT_SONG
        val hasOstCue = !hasAnimeCue && (
            structured.workType == WorkTypeV3.FILM ||
                structured.workType == WorkTypeV3.SERIES ||
                structured.musicType == MusicTypeV3.OST
            )

        val primaryTitle = track.title.takeIf {
            it.isNotBlank() &&
                !it.equals(rawBaseName, ignoreCase = true) &&
                !it.equals("unknown", true)
        } ?: structured.title
        val artistCandidate = track.artist.takeIf {
            it.isNotBlank() && !it.equals("unknown", true) && !it.equals("<unknown>", true)
        } ?: structured.artist

        val variants = buildTitleVariants(primaryTitle.ifBlank { rawBaseName }, structured.title)
        return ParsedPathClues(
            titleCandidate = variants.first(),
            cleanTitleVariants = variants,
            artistCandidate = artistCandidate,
            singerCandidate = null,
            verifiedWorkTitle = verifiedAnime ?: verifiedOst ?: structured.workTitle,
            folderSearchHint = nonGenericFolder,
            themeType = resolvedThemeType,
            themeNumber = resolvedThemeNum,
            hasExplicitAnimeCue = hasAnimeCue,
            hasExplicitOstCue = hasOstCue,
            structured = structured
        )
    }

    private fun buildTitleVariants(primary: String, v3Clean: String): List<String> {
        val list = linkedSetOf<String>()
        fun addNormalized(raw: String) {
            val v = V3NormalizationEngine.stripTechnicalAndPromoNoise(raw)
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (v.length >= 2) list.add(v)
        }
        addNormalized(v3Clean)
        addNormalized(primary)
        primary.split('/', '~', '|').forEach { addNormalized(it) }
        if (list.isEmpty()) list.add(primary.ifBlank { "track" })
        return list.toList()
    }

    suspend fun identifyTrack(
        track: TrackEntity,
        modeOverride: RecognitionMode? = null
    ): TrackEntity = withContext(Dispatchers.IO) {
        val manuallyLocked = track.lockedManualFields().isNotEmpty() || track.modeValidated
        if (!manuallyLocked && FilenameCanonicalizer.isLikelyNonMusic(track.fileName)) {
            // Message vocal, note WhatsApp, appel, ID Telegram… : aucune requête réseau.
            return@withContext track.copy(
                researchAttempts = FilenameCanonicalizer.NON_MUSIC_ATTEMPTS,
                lastAnalyzedAt = System.currentTimeMillis()
            )
        }
        val baseTrack = SourceRotationCodec.pruneExpiredRejections(track)
        val registeredWorks = runCatching { registeredWorkNamesProvider() }.getOrDefault(emptySet())
        val workCorpus = AnimeArtistExclusionTracker.buildCorpus(
            workProfiles = emptyList(),
            extraWorkNames = registeredWorks + listOfNotNull(baseTrack.animeTitle, baseTrack.ostWorkTitle)
        )
        val clues = parseClues(baseTrack)
        val locks = baseTrack.lockedManualFields()
        val structured = clues.structured
        val attemptNum = baseTrack.researchAttempts + 1

        if (!isNetworkAvailable()) {
            val resolvedMode = when {
                modeOverride != null -> modeOverride
                ManualLockField.CATEGORY in locks || track.modeValidated -> track.recognitionMode
                clues.hasExplicitAnimeCue -> RecognitionMode.ANIME
                clues.hasExplicitOstCue -> RecognitionMode.OST
                else -> track.recognitionMode
            }
            val safeWork = if (ManualLockField.WORK in locks) {
                track.animeTitle ?: track.ostWorkTitle
            } else {
                clues.verifiedWorkTitle
            }
            val safeTitle = if (ManualLockField.TITLE in locks) track.title else clues.titleCandidate
            val candidateArtist = if (ManualLockField.ARTIST in locks) track.artist else track.artist.ifBlank { clues.artistCandidate.orEmpty() }
            val safeArtist = if (ManualLockField.ARTIST in locks) {
                candidateArtist
            } else {
                sanitizeArtistCandidate(candidateArtist, workCorpus, safeWork)
            }
            val safeVersion = if (ManualLockField.VERSION in locks) track.versionTag else (track.versionTag ?: structured?.version)
            val safeFeats = track.featsOrParsed(structured?.featuredArtists?.joinToString(", ").orEmpty())
            val safeWorkTypeLabel = when (structured?.workType) {
                WorkTypeV3.FILM -> "Film"
                WorkTypeV3.SERIES -> "Série"
                else -> track.ostWorkType
            }
            val safeThemeType = if (ManualLockField.CATEGORY in locks) track.animeThemeType else clues.themeType
            val safeThemeNum = if (ManualLockField.THEME_NUMBER in locks) track.animeThemeNumber else clues.themeNumber

            val updatedOffline = track.copy(
                recognitionMode = resolvedMode,
                title = safeTitle,
                artist = safeArtist,
                singer = "",
                album = "",
                year = null,
                animeSeasonOrArc = null,
                animeTitle = if (resolvedMode == RecognitionMode.ANIME) safeWork else null,
                ostWorkTitle = if (resolvedMode == RecognitionMode.OST) safeWork else null,
                ostWorkType = if (resolvedMode == RecognitionMode.OST) safeWorkTypeLabel else track.ostWorkType,
                animeThemeType = if (resolvedMode == RecognitionMode.ANIME) safeThemeType else if (resolvedMode == RecognitionMode.OST) AnimeThemeType.OST else null,
                animeThemeNumber = if (resolvedMode == RecognitionMode.ANIME && safeThemeType != AnimeThemeType.OST && safeThemeType != AnimeThemeType.INSERT_SONG) safeThemeNum else null,
                versionTag = safeVersion,
                featuredArtists = safeFeats,
                metadataSource = track.metadataSource.ifBlank { structured?.metadataSource.orEmpty() },
                filenameSource = track.filenameSource.ifBlank { structured?.filenameSource.orEmpty() },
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
        } else if (ManualLockField.CATEGORY in locks || baseTrack.modeValidated) {
            resolvedMode = baseTrack.recognitionMode
            autoDetectedModeValidated = true
        } else {
            val detected = detectTrueModeOnline(baseTrack, clues)
            resolvedMode = detected.first
            autoDetectedModeValidated = detected.second
        }

        return@withContext when (resolvedMode) {
            RecognitionMode.ANIME -> identifyAnimeTrack(baseTrack, clues, autoDetectedModeValidated, attemptNum, workCorpus)
            RecognitionMode.CLASSIC_MUSIC -> identifyClassicMusicTrack(baseTrack, clues, autoDetectedModeValidated, attemptNum, workCorpus)
            RecognitionMode.OST -> identifyOstTrack(baseTrack, clues, autoDetectedModeValidated, attemptNum, workCorpus)
        }
    }

    suspend fun reIdentifySingleField(
        track: TrackEntity,
        field: IdentificationField
    ): TrackEntity = withContext(Dispatchers.IO) {
        val pruned = SourceRotationCodec.pruneExpiredRejections(track)
        if (!isNetworkAvailable()) return@withContext pruned

        val category = when (field) {
            IdentificationField.LYRICS -> SourceFieldCategory.LYRICS
            IdentificationField.ARTWORK -> SourceFieldCategory.ARTWORK
            IdentificationField.ARTIST -> SourceFieldCategory.ARTIST
            IdentificationField.TYPE -> SourceFieldCategory.METADATA
        }
        // Rotate away from the previous source that provided this field (automatically reset after 24h)
        val rotatedTrack = SourceRotationCodec.withRejectedCurrentSource(pruned, category)
        val excludedForCategory = SourceRotationCodec.activeRejectedSources(rotatedTrack, category)

        val clues = parseClues(rotatedTrack)
        val searchTitle = rotatedTrack.title.ifBlank { clues.titleCandidate }
        val searchArtist = rotatedTrack.artist.ifBlank { clues.artistCandidate.orEmpty() }
        val workHint = rotatedTrack.animeTitle ?: rotatedTrack.ostWorkTitle ?: clues.verifiedWorkTitle

        var updated = rotatedTrack
        when (field) {
            IdentificationField.TYPE -> {
                val (detectedMode, validated) = detectTrueModeOnline(rotatedTrack.copy(modeValidated = false), clues)
                val full = when (detectedMode) {
                    RecognitionMode.ANIME -> identifyAnimeTrack(rotatedTrack, clues, validated, rotatedTrack.researchAttempts + 1)
                    RecognitionMode.OST -> identifyOstTrack(rotatedTrack, clues, validated, rotatedTrack.researchAttempts + 1)
                    RecognitionMode.CLASSIC_MUSIC -> identifyClassicMusicTrack(rotatedTrack, clues, validated, rotatedTrack.researchAttempts + 1)
                }
                updated = rotatedTrack.copy(
                    recognitionMode = full.recognitionMode,
                    modeValidated = full.modeValidated,
                    animeTitle = full.animeTitle,
                    animeSeasonOrArc = null,
                    animeThemeType = full.animeThemeType,
                    animeThemeNumber = full.animeThemeNumber,
                    ostWorkTitle = full.ostWorkTitle,
                    ostWorkType = full.ostWorkType,
                    resolvedFieldSourcesJson = full.resolvedFieldSourcesJson
                )
            }
            IdentificationField.ARTIST -> {
                val cross = crossEnrichAudioSources(
                    title = searchTitle,
                    artist = "",
                    singer = "",
                    album = workHint.orEmpty(),
                    durationMs = rotatedTrack.durationMs,
                    needArtist = true,
                    needSinger = false,
                    needArtwork = false,
                    needVideo = false,
                    excludedSources = excludedForCategory
                )
                var newArtist = cross.artist?.takeIf { it.isNotBlank() }
                var artistSourceId = cross.artistSourceId
                if (newArtist.isNullOrBlank() && SourceRotationCodec.Sources.ANIMETHEMES !in excludedForCategory) {
                    val atRes = runCatching {
                        NetworkModule.animeThemesApi.searchSong(searchTitle).songs
                            .firstOrNull { titleMatches(searchTitle, it.title.orEmpty()) }
                            ?.artists?.mapNotNull { it.name }?.joinToString(", ")
                    }.getOrNull()
                    if (!atRes.isNullOrBlank()) {
                        newArtist = atRes
                        artistSourceId = SourceRotationCodec.Sources.ANIMETHEMES
                    }
                }
                val registeredWorks = runCatching { registeredWorkNamesProvider() }.getOrDefault(emptySet())
                val workCorpus = AnimeArtistExclusionTracker.buildCorpus(
                    workProfiles = emptyList(),
                    extraWorkNames = registeredWorks + listOfNotNull(workHint)
                )
                val safeNewArtist = sanitizeArtistCandidate(newArtist.orEmpty(), workCorpus, workHint)
                if (safeNewArtist.isNotBlank()) {
                    updated = SourceRotationCodec.withResolvedSource(
                        rotatedTrack.copy(artist = safeNewArtist),
                        SourceFieldCategory.ARTIST,
                        artistSourceId
                    )
                }
            }
            IdentificationField.ARTWORK -> {
                var artUrl: String? = null
                var artSourceId: String? = null
                if (rotatedTrack.recognitionMode == RecognitionMode.ANIME && !rotatedTrack.animeTitle.isNullOrBlank()) {
                    if (SourceRotationCodec.Sources.JIKAN !in excludedForCategory) {
                        artUrl = runCatching {
                            NetworkModule.jikanApi.searchAnime(rotatedTrack.animeTitle, limit = 3).data.firstOrNull()
                                ?.images?.jpg?.let { it.largeImageUrl ?: it.imageUrl }
                        }.getOrNull()
                        if (!artUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.JIKAN
                    }
                    if (artUrl.isNullOrBlank() && SourceRotationCodec.Sources.ANILIST !in excludedForCategory) {
                        artUrl = runCatching {
                            NetworkModule.searchAniListAnime(rotatedTrack.animeTitle, perPage = 4)
                                .firstOrNull {
                                    titleMatches(rotatedTrack.animeTitle, it.title?.romaji.orEmpty()) ||
                                        titleMatches(rotatedTrack.animeTitle, it.title?.english.orEmpty())
                                }
                                ?.coverImage?.let { it.extraLarge ?: it.large ?: it.medium }
                        }.getOrNull()
                        if (!artUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.ANILIST
                    }
                }
                if (artUrl.isNullOrBlank()) {
                    val cross = crossEnrichAudioSources(
                        title = searchTitle,
                        artist = searchArtist,
                        singer = "",
                        album = workHint.orEmpty(),
                        durationMs = rotatedTrack.durationMs,
                        needArtist = false,
                        needSinger = false,
                        needArtwork = true,
                        needVideo = false,
                        excludedSources = excludedForCategory
                    )
                    artUrl = cross.artworkUrl
                    if (!artUrl.isNullOrBlank()) artSourceId = cross.artworkSourceId
                }
                if (!artUrl.isNullOrBlank()) {
                    val cached = downloadAndCacheArt(artUrl, "field_art_${rotatedTrack.id}_${System.currentTimeMillis()}")
                    updated = SourceRotationCodec.withResolvedSource(
                        rotatedTrack.copy(
                            artworkRemoteUrl = artUrl,
                            artworkLocalPath = cached ?: rotatedTrack.artworkLocalPath
                        ),
                        SourceFieldCategory.ARTWORK,
                        artSourceId
                    )
                }
            }
            IdentificationField.LYRICS -> {
                val lrc = fetchLyricsWithFallback(
                    titleVariants = listOf(searchTitle) + clues.cleanTitleVariants,
                    artist = searchArtist,
                    album = workHint,
                    durationMs = rotatedTrack.durationMs,
                    excludedSources = excludedForCategory
                )
                val synced = lrc.syncedLrc
                    ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
                    ?.let { FrenchTransliterator.transliterateLrc(it) }
                if (!synced.isNullOrBlank()) {
                    updated = SourceRotationCodec.withResolvedSource(
                        rotatedTrack.copy(
                            syncedLyricsLrc = synced,
                            plainLyrics = null,
                            lyricsSource = "Synchronisé"
                        ),
                        SourceFieldCategory.LYRICS,
                        lrc.internalProviderId
                    )
                }
            }
        }

        val comp = updated.computeCompleteness()
        val finalScore = computeCombinedScore(updated.confidenceScore.coerceAtLeast(30), comp)
        updated.copy(
            researchAttempts = rotatedTrack.researchAttempts + 1,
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
        attemptNum: Int,
        workCorpus: AnimeArtistExclusionTracker.WorkForbiddenCorpus = AnimeArtistExclusionTracker.WorkForbiddenCorpus.EMPTY
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = sanitizeArtistCandidate(
            track.artist.ifBlank { clues.artistCandidate.orEmpty() },
            workCorpus,
            track.animeTitle ?: clues.verifiedWorkTitle
        )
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
        val excludedArt = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTWORK)
        val excludedArtist = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTIST)
        val excludedMeta = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.METADATA)
        val excludedLyrics = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.LYRICS)
        var artSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTWORK)
        var artistSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTIST)
        var metaSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.METADATA)

        // FAST PERSONALIZED PATH: if user configured Anime (+ OP/ED #N or OST), query Jikan & AnimeThemes directly for that anime first!
        var jikanFallbackTitle: String? = null
        if (!resolvedAnime.isNullOrBlank()) {
            val targetAnime = resolvedAnime!!
            if (SourceRotationCodec.Sources.JIKAN !in excludedMeta || SourceRotationCodec.Sources.JIKAN !in excludedArt) {
                runCatching {
                    val jikanSearch = NetworkModule.jikanApi.searchAnime(targetAnime, limit = 5)
                    val malAnime = jikanSearch.data.firstOrNull { candidate ->
                        titleMatches(targetAnime, candidate.title) ||
                            titleMatches(targetAnime, candidate.titleEnglish.orEmpty())
                    } ?: jikanSearch.data.firstOrNull()

                    if (malAnime != null) {
                        jikanFallbackTitle = malAnime.title
                        if (artworkUrl.isNullOrBlank() && SourceRotationCodec.Sources.JIKAN !in excludedArt) {
                            artworkUrl = malAnime.images?.jpg?.largeImageUrl ?: malAnime.images?.jpg?.imageUrl
                            if (!artworkUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.JIKAN
                        }
                        if (resolvedType != AnimeThemeType.OST && resolvedType != AnimeThemeType.INSERT_SONG &&
                            SourceRotationCodec.Sources.JIKAN !in excludedMeta
                        ) {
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
                                metaSourceId = SourceRotationCodec.Sources.JIKAN
                                extractTitleFromMalThemeString(matchedLine)?.let { resolvedTitle = it }
                                extractSingerFromMalThemeString(matchedLine)?.let { s ->
                                    if (resolvedSinger.isBlank()) resolvedSinger = s
                                    if (resolvedArtist.isBlank() && SourceRotationCodec.Sources.JIKAN !in excludedArtist) {
                                        resolvedArtist = s
                                        artistSourceId = SourceRotationCodec.Sources.JIKAN
                                    }
                                }
                                score += 35
                            }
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
                    if (resolvedType != AnimeThemeType.OST && resolvedType != AnimeThemeType.INSERT_SONG) {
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
            needVideo = false,
            excludedSources = if (artworkUrl.isNullOrBlank()) excludedArt else excludedArtist
        )
        if (cross.matched && !cross.title.isNullOrBlank()) {
            resolvedTitle = cross.title
            if (metaSourceId == null) metaSourceId = cross.metadataSourceId
        }
        if (resolvedArtist.isBlank() && !cross.artist.isNullOrBlank()) {
            resolvedArtist = sanitizeArtistCandidate(cross.artist, workCorpus, resolvedAnime)
            if (resolvedArtist.isNotBlank()) artistSourceId = cross.artistSourceId
        }
        if (resolvedSinger.isBlank() && !cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
        if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) {
            artworkUrl = cross.artworkUrl
            artSourceId = cross.artworkSourceId
        }
        if (cross.matched) score += 10

        // 3. Strictly synced lyrics via internal multi-source aggregator
        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedAnime,
            durationMs = track.durationMs,
            excludedSources = excludedLyrics
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 10

        if (resolvedArtist.isBlank() && !lrcRes.discoveredArtist.isNullOrBlank()) {
            resolvedArtist = sanitizeArtistCandidate(lrcRes.discoveredArtist, workCorpus, resolvedAnime)
            if (resolvedArtist.isNotBlank()) artistSourceId = lrcRes.internalProviderId
        }

        val cachedArt = downloadAndCacheArt(artworkUrl, "anime_${track.id}_${resolvedAnime?.hashCode() ?: 0}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val locks = track.lockedManualFields()
        val structured = clues.structured
        val finalTitle = if (ManualLockField.TITLE in locks) track.title else resolvedTitle
        val finalAnime = if (ManualLockField.WORK in locks) track.animeTitle else resolvedAnime
        val finalArtist = if (ManualLockField.ARTIST in locks) {
            track.artist
        } else {
            sanitizeArtistCandidate(resolvedArtist, workCorpus, finalAnime)
        }
        val finalType = if (ManualLockField.CATEGORY in locks) track.animeThemeType else resolvedType
        val finalNumber = if (ManualLockField.THEME_NUMBER in locks) track.animeThemeNumber else {
            if (finalType == AnimeThemeType.OST || finalType == AnimeThemeType.INSERT_SONG) null else resolvedNumber
        }
        val finalVersion = if (ManualLockField.VERSION in locks) track.versionTag else (track.versionTag ?: structured?.version)
        val finalFeats = track.featsOrParsed(structured?.featuredArtists?.joinToString(", ").orEmpty())

        val updated = track.copy(
            recognitionMode = RecognitionMode.ANIME,
            modeValidated = modeValidated,
            title = finalTitle,
            artist = finalArtist,
            singer = "",
            album = "",
            year = null,
            animeTitle = finalAnime,
            animeSeasonOrArc = null,
            animeThemeType = finalType,
            animeThemeNumber = finalNumber,
            versionTag = finalVersion,
            featuredArtists = finalFeats,
            metadataSource = track.metadataSource.ifBlank { structured?.metadataSource.orEmpty() },
            filenameSource = track.filenameSource.ifBlank { structured?.filenameSource.orEmpty() },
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
        val withSources = SourceRotationCodec.withResolvedSources(
            updated,
            buildMap {
                put(SourceFieldCategory.ARTWORK, if (!artworkUrl.isNullOrBlank()) (artSourceId ?: SourceRotationCodec.Sources.ANIMETHEMES) else null)
                put(SourceFieldCategory.ARTIST, if (finalArtist.isNotBlank()) artistSourceId else null)
                put(SourceFieldCategory.METADATA, metaSourceId ?: SourceRotationCodec.Sources.ANIMETHEMES)
                if (!lrcRes.syncedLrc.isNullOrBlank()) {
                    put(SourceFieldCategory.LYRICS, lrcRes.internalProviderId)
                }
            }
        )
        val comp = withSources.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return withSources.copy(
            confidenceScore = finalScore,
            confidenceStatus = if (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) ConfidenceStatus.CONFIRMED_USER else finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = ""
        )
    }

    private suspend fun identifyClassicMusicTrack(
        track: TrackEntity,
        clues: ParsedPathClues,
        modeValidatedInitially: Boolean,
        attemptNum: Int,
        workCorpus: AnimeArtistExclusionTracker.WorkForbiddenCorpus = AnimeArtistExclusionTracker.WorkForbiddenCorpus.EMPTY
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = sanitizeArtistCandidate(
            track.artist.ifBlank { clues.artistCandidate.orEmpty() },
            workCorpus,
            clues.verifiedWorkTitle
        )
        var resolvedSinger = track.singer.ifBlank { clues.singerCandidate.orEmpty() }
        var resolvedAlbum = track.album
        var resolvedYear = track.year
        var modeValidated = modeValidatedInitially
        var artworkUrl: String? = track.artworkRemoteUrl
        var score = if (resolvedArtist.isNotBlank()) 20 else 10
        val excludedArt = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTWORK)
        val excludedArtist = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTIST)
        val excludedLyrics = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.LYRICS)
        var artSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTWORK)
        var artistSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTIST)
        var metaSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.METADATA)

        // 1) ISRC : le code du tag identifie l'enregistrement sans dépendre du nom de fichier (méthode Downtify).
        var verdict = IdentityGate.Verdict.UNKNOWN
        var foundIsrc = IdentityGate.normalizeIsrc(track.isrc)
            .ifEmpty { IsrcTagReader.read(java.io.File(track.filePath), track.format) }
        var isrcSources: List<String> = emptyList()
        val byIsrc = if (foundIsrc.isNotEmpty() && SourceRotationCodec.Sources.DEEZER !in excludedArt) {
            resolveByIsrc(foundIsrc, track.durationMs)
        } else null
        if (byIsrc != null) {
            verdict = IdentityGate.Verdict.ISRC_CONFIRMED
            isrcSources = byIsrc.sources
            resolvedTitle = byIsrc.title
            resolvedArtist = sanitizeArtistCandidate(byIsrc.artist, workCorpus, clues.verifiedWorkTitle).ifBlank { resolvedArtist }
            if (resolvedAlbum.isBlank()) resolvedAlbum = byIsrc.album.orEmpty()
            if (resolvedYear == null) resolvedYear = byIsrc.year
            if (artworkUrl.isNullOrBlank() && !byIsrc.artworkUrl.isNullOrBlank()) {
                artworkUrl = byIsrc.artworkUrl
                artSourceId = SourceRotationCodec.Sources.DEEZER
            }
            metaSourceId = SourceRotationCodec.Sources.DEEZER
            modeValidated = true
            score += 60
        }

        // 2) Sans ISRC exploitable : recherche par noms, avec la règle « même enregistrement » de Downtify.
        if (byIsrc == null) {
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
                needVideo = false,
                excludedSources = excludedArt + excludedArtist
            )
            if (cross.matched) {
                if (!cross.title.isNullOrBlank()) {
                    resolvedTitle = cross.title
                    metaSourceId = cross.metadataSourceId
                }
                if (!cross.artist.isNullOrBlank()) {
                    val safe = sanitizeArtistCandidate(cross.artist, workCorpus, clues.verifiedWorkTitle)
                    if (safe.isNotBlank()) {
                        resolvedArtist = safe
                        artistSourceId = cross.artistSourceId
                    }
                }
                if (!cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
                if (resolvedAlbum.isBlank() && !cross.album.isNullOrBlank()) resolvedAlbum = cross.album
                if (resolvedYear == null) resolvedYear = cross.year
                if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) {
                    artworkUrl = cross.artworkUrl
                    artSourceId = cross.artworkSourceId
                }
                modeValidated = true
                if (cross.strict) {
                    verdict = IdentityGate.Verdict.SAME_RECORDING
                    score += 45
                    cross.isrc?.let { foundIsrc = it }
                } else {
                    verdict = IdentityGate.Verdict.APPROXIMATE
                    score += 30
                }
                break
            }
        }

        }

        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedAlbum,
            durationMs = track.durationMs,
            excludedSources = excludedLyrics
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 15

        if (resolvedArtist.isBlank() && !lrcRes.discoveredArtist.isNullOrBlank()) {
            val safeDiscovered = sanitizeArtistCandidate(lrcRes.discoveredArtist, workCorpus, clues.verifiedWorkTitle)
            if (safeDiscovered.isNotBlank()) {
                resolvedArtist = safeDiscovered
                artistSourceId = lrcRes.internalProviderId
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
                    needVideo = false,
                    excludedSources = excludedArt
                )
                if (artworkUrl.isNullOrBlank() && !artRetry.artworkUrl.isNullOrBlank()) {
                    artworkUrl = artRetry.artworkUrl
                    artSourceId = artRetry.artworkSourceId
                }
            }
        }

        val cachedArt = downloadAndCacheArt(artworkUrl, "music_${track.id}_${resolvedArtist.hashCode()}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val locks = track.lockedManualFields()
        val structured = clues.structured
        val updated = track.copy(
            recognitionMode = RecognitionMode.CLASSIC_MUSIC,
            modeValidated = modeValidated,
            title = if (ManualLockField.TITLE in locks) track.title else resolvedTitle,
            artist = if (ManualLockField.ARTIST in locks) track.artist else sanitizeArtistCandidate(resolvedArtist, workCorpus, clues.verifiedWorkTitle),
            singer = "",
            album = "",
            year = null,
            animeTitle = null,
            animeSeasonOrArc = null,
            versionTag = if (ManualLockField.VERSION in locks) track.versionTag else (track.versionTag ?: structured?.version),
            featuredArtists = track.featsOrParsed(structured?.featuredArtists?.joinToString(", ").orEmpty()),
            metadataSource = track.metadataSource.ifBlank { structured?.metadataSource.orEmpty() },
            filenameSource = track.filenameSource.ifBlank { structured?.filenameSource.orEmpty() },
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
        val withSources = SourceRotationCodec.withResolvedSources(
            updated,
            buildMap {
                put(SourceFieldCategory.ARTWORK, if (!artworkUrl.isNullOrBlank()) artSourceId else null)
                put(SourceFieldCategory.ARTIST, if (updated.artist.isNotBlank()) artistSourceId else null)
                put(SourceFieldCategory.METADATA, metaSourceId)
                if (!lrcRes.syncedLrc.isNullOrBlank()) {
                    put(SourceFieldCategory.LYRICS, lrcRes.internalProviderId)
                }
            }
        )
        val comp = withSources.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return withSources.copy(
            confidenceScore = finalScore,
            confidenceStatus = if (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) ConfidenceStatus.CONFIRMED_USER else finalizeConfidenceStatus(finalScore, comp),
            identificationExplanation = when (verdict) {
                IdentityGate.Verdict.ISRC_CONFIRMED -> "${verdict.label} $foundIsrc · ${isrcSources.joinToString(" + ")}"
                IdentityGate.Verdict.SAME_RECORDING -> verdict.label
                IdentityGate.Verdict.APPROXIMATE -> verdict.label + " — à vérifier"
                IdentityGate.Verdict.UNKNOWN -> ""
            },
            isrc = foundIsrc
        )
    }

    private suspend fun identifyOstTrack(
        track: TrackEntity,
        clues: ParsedPathClues,
        modeValidatedInitially: Boolean,
        attemptNum: Int,
        workCorpus: AnimeArtistExclusionTracker.WorkForbiddenCorpus = AnimeArtistExclusionTracker.WorkForbiddenCorpus.EMPTY
    ): TrackEntity {
        var resolvedTitle = clues.titleCandidate
        var resolvedArtist = sanitizeArtistCandidate(
            track.artist.ifBlank { clues.artistCandidate.orEmpty() },
            workCorpus,
            track.ostWorkTitle ?: clues.verifiedWorkTitle
        )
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
        val excludedArt = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTWORK)
        val excludedArtist = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.ARTIST)
        val excludedLyrics = SourceRotationCodec.activeRejectedSources(track, SourceFieldCategory.LYRICS)
        var artSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTWORK)
        var artistSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.ARTIST)
        var metaSourceId = SourceRotationCodec.getResolvedSource(track, SourceFieldCategory.METADATA)

        val workQuery = resolvedWork ?: clues.folderSearchHint ?: resolvedTitle
        if (SourceRotationCodec.Sources.TVMAZE !in excludedArt) {
            runCatching {
                val shows = NetworkModule.tvMazeApi.searchShows(workQuery)
                val bestShow = shows.firstOrNull { s ->
                    s.show != null && titleMatches(workQuery, s.show.name)
                }?.show
                if (bestShow != null) {
                    if (userConfiguredWork == null) resolvedWork = bestShow.name
                    if (track.ostWorkType.isNullOrBlank()) resolvedWorkType = "Série TV"
                    if (resolvedYear == null) resolvedYear = bestShow.premiered?.take(4)?.toIntOrNull()
                    if (artworkUrl.isNullOrBlank()) {
                        artworkUrl = bestShow.image?.original ?: bestShow.image?.medium
                        if (!artworkUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.TVMAZE
                    }
                    metaSourceId = metaSourceId ?: SourceRotationCodec.Sources.TVMAZE
                    modeValidated = true
                    score += 25
                }
            }
        }

        if (artworkUrl.isNullOrBlank() && SourceRotationCodec.Sources.JIKAN !in excludedArt) {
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
                    if (!artworkUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.JIKAN
                    metaSourceId = metaSourceId ?: SourceRotationCodec.Sources.JIKAN
                    modeValidated = true
                    score += 25
                }
            }
        }

        if (artworkUrl.isNullOrBlank() && SourceRotationCodec.Sources.ANILIST !in excludedArt) {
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
                    if (!artworkUrl.isNullOrBlank()) artSourceId = SourceRotationCodec.Sources.ANILIST
                    metaSourceId = metaSourceId ?: SourceRotationCodec.Sources.ANILIST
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
            needVideo = false,
            excludedSources = if (artworkUrl.isNullOrBlank()) (excludedArt + excludedArtist) else excludedArtist
        )
        if (cross.matched && !cross.title.isNullOrBlank()) {
            resolvedTitle = cross.title
            if (metaSourceId == null) metaSourceId = cross.metadataSourceId
        }
        if (resolvedArtist.isBlank() && !cross.artist.isNullOrBlank()) {
            resolvedArtist = sanitizeArtistCandidate(cross.artist, workCorpus, resolvedWork)
            if (resolvedArtist.isNotBlank()) artistSourceId = cross.artistSourceId
        }
        if (resolvedSinger.isBlank() && !cross.singer.isNullOrBlank()) resolvedSinger = cross.singer
        if (resolvedAlbum.isBlank() && !cross.album.isNullOrBlank()) resolvedAlbum = cross.album
        if (artworkUrl.isNullOrBlank() && !cross.artworkUrl.isNullOrBlank()) {
            artworkUrl = cross.artworkUrl
            artSourceId = cross.artworkSourceId
        }
        if (cross.matched) {
            modeValidated = true
            score += 20
        }

        val lrcRes = fetchLyricsWithFallback(
            titleVariants = listOf(resolvedTitle) + clues.cleanTitleVariants,
            artist = resolvedArtist.ifBlank { resolvedSinger },
            album = resolvedWork,
            durationMs = track.durationMs,
            excludedSources = excludedLyrics
        )
        if (!lrcRes.syncedLrc.isNullOrBlank()) score += 10

        val cachedArt = downloadAndCacheArt(artworkUrl, "ost_${track.id}_${resolvedWork?.hashCode() ?: 0}")
            ?: track.artworkLocalPath

        val existingValidSynced = track.syncedLyricsLrc
            ?.takeIf { SyncedLyricsCodec.hasValidSyncedTimecodes(it) }
            ?.let { FrenchTransliterator.transliterateLrc(it) }
        val transliteratedSynced = lrcRes.syncedLrc?.let { FrenchTransliterator.transliterateLrc(it) }
            ?: existingValidSynced

        val locks = track.lockedManualFields()
        val structured = clues.structured
        val finalWork = if (ManualLockField.WORK in locks) track.ostWorkTitle else resolvedWork
        val updated = track.copy(
            recognitionMode = RecognitionMode.OST,
            modeValidated = modeValidated,
            title = if (ManualLockField.TITLE in locks) track.title else resolvedTitle,
            artist = if (ManualLockField.ARTIST in locks) track.artist else sanitizeArtistCandidate(resolvedArtist, workCorpus, finalWork),
            singer = "",
            album = "",
            year = null,
            animeTitle = null,
            animeSeasonOrArc = null,
            ostWorkTitle = if (ManualLockField.WORK in locks) track.ostWorkTitle else resolvedWork,
            ostWorkType = if (ManualLockField.CATEGORY in locks) track.ostWorkType else resolvedWorkType,
            ostWorkSummary = null,
            animeThemeType = AnimeThemeType.OST,
            animeThemeNumber = null,
            versionTag = if (ManualLockField.VERSION in locks) track.versionTag else (track.versionTag ?: structured?.version),
            featuredArtists = track.featsOrParsed(structured?.featuredArtists?.joinToString(", ").orEmpty()),
            metadataSource = track.metadataSource.ifBlank { structured?.metadataSource.orEmpty() },
            filenameSource = track.filenameSource.ifBlank { structured?.filenameSource.orEmpty() },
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
        val withSources = SourceRotationCodec.withResolvedSources(
            updated,
            buildMap {
                put(SourceFieldCategory.ARTWORK, if (!artworkUrl.isNullOrBlank()) artSourceId else null)
                put(SourceFieldCategory.ARTIST, if (updated.artist.isNotBlank()) artistSourceId else null)
                put(SourceFieldCategory.METADATA, metaSourceId)
                if (!lrcRes.syncedLrc.isNullOrBlank()) {
                    put(SourceFieldCategory.LYRICS, lrcRes.internalProviderId)
                }
            }
        )
        val comp = withSources.computeCompleteness()
        val finalScore = computeCombinedScore(score, comp)
        return withSources.copy(
            confidenceScore = finalScore,
            confidenceStatus = if (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) ConfidenceStatus.CONFIRMED_USER else finalizeConfidenceStatus(finalScore, comp),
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
        val videoSource: String? = null,
        val artistSourceId: String? = null,
        val artworkSourceId: String? = null,
        val metadataSourceId: String? = null,
        /** Vrai si un catalogue a confirmé le même enregistrement (artiste + titre + durée à 3 s). */
        val strict: Boolean = false,
        val isrc: String? = null
    )

    /** Identité établie par un ISRC (tag du fichier) : certitude du catalogue, sans dépendre du nom de fichier. */
    private data class IsrcIdentity(
        val isrc: String,
        val title: String,
        val artist: String,
        val album: String?,
        val year: Int?,
        val artworkUrl: String?,
        val sources: List<String>
    )

    private suspend fun resolveByIsrc(isrc: String, durationMs: Long): IsrcIdentity? {
        val dz = ProviderGate.call("deezer", ProviderGate.DEEZER) {
            NetworkModule.deezerApi.getTrackByIsrc(isrc)
        } ?: return null
        if (dz.id == 0L) return null
        val title = dz.titleShort?.takeIf { it.isNotBlank() } ?: dz.title.orEmpty()
        val artist = dz.artist?.name.orEmpty()
        if (title.isBlank() || artist.isBlank()) return null
        val dzMs = (dz.duration ?: 0) * 1000L
        // Un ISRC mal copié dans le tag d'un autre morceau : la durée dément, on n'y croit pas.
        if (durationMs > 0L && dzMs > 0L && abs(durationMs - dzMs) > 10_000L) return null
        val wantedKey = IdentityGate.songKey(artist, title)
        val mb = ProviderGate.call("musicbrainz", ProviderGate.MUSICBRAINZ) {
            rateLimitMusicBrainz()
            NetworkModule.musicBrainzApi.lookupIsrc(isrc)
        }
        val mbConfirms = mb?.recordings?.any { rec ->
            val names = rec.artistCredit.mapNotNull { it.name ?: it.artist?.name }
            names.any { IdentityGate.songKey(it, rec.title) == wantedKey }
        } == true
        return IsrcIdentity(
            isrc = isrc,
            title = title,
            artist = artist,
            album = dz.album?.title,
            year = dz.releaseDate?.take(4)?.toIntOrNull(),
            artworkUrl = dz.album?.coverXl ?: dz.album?.coverBig,
            sources = if (mbConfirms) listOf("Deezer", "MusicBrainz") else listOf("Deezer")
        )
    }

    private suspend fun crossEnrichAudioSources(
        title: String,
        artist: String,
        singer: String,
        album: String,
        durationMs: Long,
        needArtist: Boolean,
        needSinger: Boolean,
        needArtwork: Boolean,
        needVideo: Boolean,
        excludedSources: Set<String> = emptySet()
    ): CrossEnrichResult {
        val excluded = excludedSources.map { it.uppercase() }.toSet()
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
        var artistSrcId: String? = null
        var artworkSrcId: String? = null
        var metaSrcId: String? = null
        var strictMatch = false
        var foundIsrc: String? = null

        val deezerQueries = buildList {
            if (artist.isNotBlank()) add("$artist $title")
            add(title)
            if (album.isNotBlank()) add("$title $album")
        }.distinct()

        if (SourceRotationCodec.Sources.DEEZER !in excluded) {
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
                    val candidate = IdentityGate.Candidate(
                        artists = listOf(dzHit.artist?.name.orEmpty()),
                        title = dzHit.titleShort ?: dzHit.title.orEmpty(),
                        durationMs = (dzHit.duration ?: 0) * 1000L,
                        isrc = dzHit.isrc.orEmpty()
                    )
                    if (artist.isNotBlank() && IdentityGate.isSameRecording(artist, title, durationMs, candidate)) {
                        strictMatch = true
                        val code = IdentityGate.normalizeIsrc(dzHit.isrc).ifEmpty {
                            IdentityGate.normalizeIsrc(
                                ProviderGate.call("deezer", ProviderGate.DEEZER) {
                                    NetworkModule.deezerApi.getTrack(dzHit.id)
                                }?.isrc
                            )
                        }
                        if (code.isNotEmpty()) foundIsrc = code
                    }
                    matched = true
                    metaSrcId = metaSrcId ?: SourceRotationCodec.Sources.DEEZER
                    outTitle = dzHit.titleShort ?: dzHit.title
                    val dzArtist = dzHit.artist?.name?.takeIf { it.isNotBlank() }
                    if (needArtist && outArtist.isNullOrBlank() && dzArtist != null) {
                        outArtist = dzArtist
                        artistSrcId = SourceRotationCodec.Sources.DEEZER
                    }
                    if (needSinger && outSinger.isNullOrBlank()) {
                        outSinger = extractFeatSinger(dzHit.title.orEmpty()) ?: dzArtist
                    }
                    if (outAlbum.isNullOrBlank()) outAlbum = dzHit.album?.title
                    if (needArtwork && outArt.isNullOrBlank()) {
                        outArt = dzHit.album?.coverXl ?: dzHit.album?.coverBig
                        if (!outArt.isNullOrBlank()) artworkSrcId = SourceRotationCodec.Sources.DEEZER
                    }
                    break
                }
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

        if (SourceRotationCodec.Sources.MUSICBRAINZ !in excluded) {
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
                    metaSrcId = metaSrcId ?: SourceRotationCodec.Sources.MUSICBRAINZ
                    if (outTitle.isNullOrBlank()) outTitle = mbHit.title.takeIf { it.isNotBlank() }
                    val credit = mbHit.artistCredit.mapNotNull { it.name ?: it.artist?.name }.joinToString(", ")
                    if (outArtist.isNullOrBlank() && credit.isNotBlank()) {
                        outArtist = credit
                        artistSrcId = SourceRotationCodec.Sources.MUSICBRAINZ
                    }

                    val release = mbHit.releases.firstOrNull { it.coverArtArchive?.artwork == true }
                        ?: mbHit.releases.firstOrNull()
                    if (release != null) {
                        if (outAlbum.isNullOrBlank()) outAlbum = release.title
                        if (outYear == null) outYear = release.date?.take(4)?.toIntOrNull()
                        if (needArtwork && outArt.isNullOrBlank() && release.coverArtArchive?.artwork == true) {
                            outArt = "https://coverartarchive.org/release/${release.id}/front-500"
                            artworkSrcId = SourceRotationCodec.Sources.MUSICBRAINZ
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
                                artistSrcId = SourceRotationCodec.Sources.MUSICBRAINZ
                            }
                        }
                    }
                    break
                }
            }
        }

        val itunesTerm = listOfNotNull((outArtist ?: effectiveArtist).takeIf { it.isNotBlank() }, outTitle ?: title)
            .joinToString(" ")
        if (SourceRotationCodec.Sources.ITUNES !in excluded &&
            ((needArtwork && outArt.isNullOrBlank()) || outArtist.isNullOrBlank() || outSinger.isNullOrBlank() || outAlbum.isNullOrBlank())
        ) {
            runCatching {
                val itunes = NetworkModule.itunesApi.search(term = itunesTerm, media = "music", entity = "song", limit = 6)
                val valid = itunes.results.filter { item ->
                    titleMatches(outTitle ?: title, item.trackName.orEmpty()) &&
                        (effectiveArtist.isBlank() || artistMatches(effectiveArtist, item.artistName.orEmpty()))
                }
                val hit = pickClosestByDuration(valid, durationMs, maxToleranceMs = 25_000L) { it.trackTimeMillis ?: 0L }
                if (hit != null) {
                    matched = true
                    metaSrcId = metaSrcId ?: SourceRotationCodec.Sources.ITUNES
                    if (outTitle.isNullOrBlank()) outTitle = hit.trackName
                    if (outArtist.isNullOrBlank()) {
                        outArtist = hit.artistName
                        if (!outArtist.isNullOrBlank()) artistSrcId = SourceRotationCodec.Sources.ITUNES
                    }
                    if (outSinger.isNullOrBlank()) {
                        outSinger = extractFeatSinger(hit.trackName.orEmpty()) ?: hit.artistName
                    }
                    if (outAlbum.isNullOrBlank()) outAlbum = hit.collectionName
                    if (outYear == null) outYear = hit.releaseDate?.take(4)?.toIntOrNull()
                    if (outArt.isNullOrBlank() && !hit.artworkUrl100.isNullOrBlank()) {
                        outArt = hit.artworkUrl100.replace("100x100bb", "600x600bb")
                        if (!outArt.isNullOrBlank()) artworkSrcId = SourceRotationCodec.Sources.ITUNES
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
            videoSource = outVideoSource,
            artistSourceId = artistSrcId,
            artworkSourceId = artworkSrcId,
            metadataSourceId = metaSrcId,
            strict = strictMatch,
            isrc = foundIsrc
        )
    }

    private data class LyricsFetchResult(
        val syncedLrc: String? = null,
        val plainLrc: String? = null,
        val source: String? = null,
        val discoveredArtist: String? = null,
        val isInstrumental: Boolean = false,
        val internalProviderId: String? = null
    )

    private suspend fun fetchLyricsWithFallback(
        titleVariants: List<String>,
        artist: String,
        @Suppress("UNUSED_PARAMETER") album: String?,
        durationMs: Long,
        excludedSources: Set<String> = emptySet()
    ): LyricsFetchResult {
        val agg = LyricsAggregator.fetchBestSyncedLyrics(
            titleVariants = titleVariants,
            artist = artist,
            durationMs = durationMs,
            titleMatchesFn = { q, c -> titleMatches(q, c) },
            artistMatchesFn = { q, c -> artistMatches(q, c) },
            excludedSources = excludedSources
        )
        return LyricsFetchResult(
            syncedLrc = agg.syncedLrc,
            plainLrc = null,
            source = if (!agg.syncedLrc.isNullOrBlank()) "Synchronisé" else null,
            discoveredArtist = agg.discoveredArtist,
            isInstrumental = false,
            internalProviderId = agg.providerSourceId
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
        val ta = a.split(' ').filter { it.length >= 2 }.toSet()
        val tb = b.split(' ').filter { it.length >= 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) {
            val compactA = a.replace(" ", "")
            val compactB = b.replace(" ", "")
            return compactA.length >= 4 && compactA == compactB
        }
        // Single-word titles must match tightly instead of substring-matching multi-word songs (e.g. "Forever" vs "Forever Young")
        if (ta.size == 1 && tb.size == 1) {
            val sim = com.example.domain.model.NameSimilarity.evaluatePair(a, b)?.similarityPercent ?: 0
            return sim >= 88
        }
        val intersection = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        val jaccard = intersection / union
        if (jaccard >= 0.6) return true
        if (minOf(ta.size, tb.size) >= 2 && intersection == minOf(ta.size, tb.size).toDouble() && jaccard >= 0.5) {
            return true
        }
        val pairSim = com.example.domain.model.NameSimilarity.evaluatePair(a, b)?.similarityPercent ?: 0
        return pairSim >= 86
    }

    private fun sanitizeArtistCandidate(
        candidate: String,
        workCorpus: AnimeArtistExclusionTracker.WorkForbiddenCorpus,
        currentTrackWork: String?
    ): String {
        val clean = candidate.trim()
        if (clean.isBlank()) return ""
        val effectiveCorpus = if (currentTrackWork.isNullOrBlank()) {
            workCorpus
        } else {
            AnimeArtistExclusionTracker.buildCorpus(
                workProfiles = emptyList(),
                extraWorkNames = workCorpus.registeredWorks.map { it.first } + currentTrackWork
            )
        }
        if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(clean, effectiveCorpus)) {
            return ""
        }
        return clean
    }

    internal fun artistMatches(query: String, candidate: String): Boolean {
        val qSegments = splitArtistCredits(query)
        val cSegments = splitArtistCredits(candidate)
        if (qSegments.isEmpty() || cSegments.isEmpty()) return false

        for (q in qSegments) {
            for (c in cSegments) {
                if (q == c) return true
                val compactQ = q.replace(" ", "")
                val compactC = c.replace(" ", "")
                if (compactQ.length >= 3 && compactQ == compactC) return true

                val qTokens = q.split(' ').filter { it.isNotBlank() }
                val cTokens = c.split(' ').filter { it.isNotBlank() }
                if (qTokens.isEmpty() || cTokens.isEmpty()) continue

                // Single-word artist names must NOT match multi-word artist names like "Chris" vs "Chris Brown"
                if (qTokens.size == 1 && cTokens.size == 1) {
                    val sim = com.example.domain.model.NameSimilarity.evaluatePair(q, c)?.similarityPercent ?: 0
                    if (sim >= 88 && minOf(q.length, c.length) >= 4) return true
                } else if (qTokens.size >= 2 || cTokens.size >= 2) {
                    val sim = com.example.domain.model.NameSimilarity.evaluatePair(q, c)?.similarityPercent ?: 0
                    if (sim >= 86) return true
                }
            }
        }
        return false
    }

    private fun splitArtistCredits(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw
            .split(Regex("""(?i)\s*(?:,|\s+&\s+|\s+x\s+|\s*/\s*|\s+vs\.?\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+with\s+|\s+avec\s+|\s+cv\.?\s*)\s*"""))
            .map { normalizeForMatch(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun normalizeForMatch(raw: String): String =
        V3NormalizationEngine.foldForComparison(
            V3NormalizationEngine.stripTechnicalAndPromoNoise(raw)
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace(Regex("\\[[^]]*]"), " ")
        )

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
        if (clues.themeType == AnimeThemeType.OPENING || clues.themeType == AnimeThemeType.ENDING) {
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
