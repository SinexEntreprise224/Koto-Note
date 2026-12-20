package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.backup.BackupExportResult
import com.example.domain.model.CollabArtists
import com.example.data.backup.BackupImportResult
import com.example.data.backup.KotoNoteBackupExporter
import com.example.data.backup.KotoNoteBackupImporter
import com.example.data.duplicates.DuplicateAnalyzer
import com.example.data.library.AudioFileStorageManager
import com.example.data.library.FileDeleteOutcome
import com.example.data.library.LocalLibraryScanner
import com.example.data.library.ScanSummary
import com.example.data.local.AnalysisLogEntity
import com.example.data.local.AnimeProfileEntity
import com.example.data.local.ArtistProfileEntity
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.DismissedDuplicatePairEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.FolderRuleEntity
import com.example.data.local.InternalConflictAuditEntity
import com.example.data.local.KotoNoteDao
import com.example.data.local.PersonalPlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.QueueItemEntity
import com.example.data.local.QueueItemWithTrack
import com.example.data.local.TrackEntity
import com.example.data.local.computeCompleteness
import com.example.data.local.lockedManualFields
import com.example.data.local.withLockedManualFields
import com.example.data.lyrics.LrcExporter
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.data.metadata.AudioMetadataEngine
import com.example.data.preferences.SleepScheduleDataStore
import com.example.data.recognition.AnimeArtistExclusionTracker
import com.example.data.recognition.CatalogMatchingEngine
import com.example.data.recognition.LocalConflictTrackers
import com.example.data.recognition.ProfileEnrichmentEngine
import com.example.data.recognition.RecognitionEngine
import com.example.data.recognition.SourceFieldCategory
import com.example.data.recognition.SourceRotationCodec
import com.example.domain.model.AnimePlaylistGroup
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.AnimeTrackDraft
import com.example.domain.model.ArtistPlaylistGroup
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.FolderRuleType
import com.example.domain.model.IdentificationField
import com.example.domain.model.ListeningStatsSummary
import com.example.domain.model.LyricsFormat
import com.example.domain.model.ManualLockField
import com.example.domain.model.NameSimilarity
import com.example.domain.model.OstPlaylistGroup
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.ProfileCompleteness
import com.example.domain.model.RankedStatItem
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SmartPlaylistGroup
import com.example.domain.model.SmartPlaylistType
import com.example.domain.model.VideoAvailabilityStatus
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

data class LocalTrackerRunSummary(
    val animeRemoved: Int = 0,
    val crossArtistResolved: Int = 0,
    val consistencyFixed: Int = 0
)

class KotoNoteRepository(
    private val context: Context,
    private val dao: KotoNoteDao,
    val metadataEngine: AudioMetadataEngine,
    val scanner: LocalLibraryScanner,
    val recognitionEngine: RecognitionEngine,
    val catalogMatchingEngine: CatalogMatchingEngine = CatalogMatchingEngine(recognitionEngine),
    val storageManager: AudioFileStorageManager,
    val sleepDataStore: SleepScheduleDataStore,
    private val backupExporter: KotoNoteBackupExporter? = null,
    private val backupImporter: KotoNoteBackupImporter? = null
) {
    val profileEnricher = ProfileEnrichmentEngine(recognitionEngine)

    val activeTracksFlow: Flow<List<TrackEntity>> = dao.observeActiveTracks().distinctUntilChanged()
    val recentTracksFlow: Flow<List<TrackEntity>> = dao.observeRecentTracks().distinctUntilChanged()
    val folderRulesFlow: Flow<List<FolderRuleEntity>> = dao.observeFolderRules().distinctUntilChanged()
    val personalPlaylistsFlow: Flow<List<PersonalPlaylistEntity>> = dao.observePersonalPlaylists().distinctUntilChanged()
    val personalPlaylistTrackCountsFlow: Flow<Map<Long, Int>> = dao.observePersonalPlaylistTrackCounts()
        .map { rows -> rows.associate { it.playlistId to it.trackCount } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
    val queueFlow: Flow<List<QueueItemWithTrack>> = dao.observeQueue().distinctUntilChanged()
    val analysisLogsFlow: Flow<List<AnalysisLogEntity>> = dao.observeAnalysisLogs().distinctUntilChanged()
    val animeProfilesFlow: Flow<List<AnimeProfileEntity>> = dao.observeAnimeProfiles().distinctUntilChanged()
    val artistProfilesFlow: Flow<List<ArtistProfileEntity>> = dao.observeArtistProfiles().distinctUntilChanged()
    val catalogTracksFlow: Flow<List<CatalogTrackEntity>> = dao.observeAllCatalogTracks().distinctUntilChanged()
    val excludedTracksFlow: Flow<List<ExcludedTrackEntity>> = dao.observeExcludedTracks().distinctUntilChanged()
    val dismissedDuplicatePairsFlow: Flow<List<DismissedDuplicatePairEntity>> = dao.observeDismissedDuplicatePairs().distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeFavoriteTrackIds(): Flow<Set<Long>> = personalPlaylistsFlow.flatMapLatest { playlists ->
        val fav = playlists.firstOrNull { it.name.trim().equals("Favoris", ignoreCase = true) }
        if (fav == null) {
            flowOf(emptySet())
        } else {
            dao.observeTracksInPersonalPlaylist(fav.id).map { list -> list.map { it.id }.toSet() }
        }
    }

    suspend fun toggleFavoriteTrack(trackId: Long): Boolean = withContext(Dispatchers.IO) {
        val playlists = dao.getPersonalPlaylistsOnce()
        val fav = playlists.firstOrNull { it.name.trim().equals("Favoris", ignoreCase = true) }
        val playlistId = fav?.id ?: dao.insertPersonalPlaylist(PersonalPlaylistEntity(name = "Favoris"))
        val existingTracks = dao.getTracksInPersonalPlaylistOnce(playlistId)
        val alreadyFav = existingTracks.any { it.id == trackId }
        if (alreadyFav) {
            dao.removeTrackFromPersonalPlaylist(playlistId, trackId)
            false
        } else {
            val nextPos = dao.getMaxPlaylistPosition(playlistId) + 1
            dao.upsertPlaylistTrackRef(PlaylistTrackCrossRef(playlistId, trackId, nextPos))
            true
        }
    }

    private fun extractSafeAnimeOrOstName(track: TrackEntity): String? {
        val folderLeaf = track.folderPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
        val candidate = when (track.recognitionMode) {
            RecognitionMode.ANIME -> track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle
            RecognitionMode.OST -> track.ostWorkTitle?.takeIf { it.isNotBlank() } ?: track.animeTitle
            RecognitionMode.CLASSIC_MUSIC -> if (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) {
                track.animeTitle?.takeIf { it.isNotBlank() } ?: track.ostWorkTitle
            } else {
                null
            }
        }?.trim().orEmpty()
        if (candidate.isBlank()) return null
        if (track.confidenceStatus != ConfidenceStatus.CONFIRMED_USER && candidate.equals(folderLeaf, ignoreCase = true)) {
            return null
        }
        return candidate
    }

    private fun inferCategoryFromTracks(tracks: List<TrackEntity>): WorkCategory {
        val sampleType = tracks.firstNotNullOfOrNull { it.ostWorkType?.trim()?.lowercase() }.orEmpty()
        val hasExplicitOpOrEd = tracks.any {
            it.recognitionMode == RecognitionMode.ANIME &&
                (it.animeThemeType == AnimeThemeType.OPENING || it.animeThemeType == AnimeThemeType.ENDING)
        }
        if (hasExplicitOpOrEd) return WorkCategory.ANIME
        return when {
            sampleType.contains("film") || sampleType.contains("movie") -> WorkCategory.FILM
            sampleType.contains("série") || sampleType.contains("serie") || sampleType.contains("tv series") -> WorkCategory.SERIES
            else -> WorkCategory.ANIME
        }
    }

    private fun WorkCategory.toCatalogOwnerType(): CatalogOwnerType = when (this) {
        WorkCategory.ANIME -> CatalogOwnerType.ANIME
        WorkCategory.FILM -> CatalogOwnerType.FILM
        WorkCategory.SERIES -> CatalogOwnerType.SERIES
    }

    private fun buildWorkPlaylistGroups(
        tracks: List<TrackEntity>,
        profiles: List<AnimeProfileEntity>,
        allCatalogs: List<CatalogTrackEntity>
    ): List<AnimePlaylistGroup> {
        val profilesByKey = profiles.associateBy { it.normalizedKey.trim().lowercase() }
        val groupedTracks = mutableMapOf<String, MutableList<TrackEntity>>()
        val catalogsByOwner = allCatalogs
            .filter { it.ownerType != CatalogOwnerType.ARTIST }
            .groupBy { "${it.ownerType.name}|${it.ownerKey.trim().lowercase()}" }

        tracks.forEach { track ->
            val workName = extractSafeAnimeOrOstName(track) ?: return@forEach
            groupedTracks.getOrPut(workName.trim().lowercase()) { mutableListOf() }.add(track)
        }

        val allKeys = (groupedTracks.keys + profilesByKey.keys).map { it.trim().lowercase() }.distinct()
        return allKeys.mapNotNull { key ->
            val profile = profilesByKey[key]
            val workTracks = groupedTracks[key].orEmpty()
            val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: workTracks.firstNotNullOfOrNull { extractSafeAnimeOrOstName(it) }
                ?: return@mapNotNull null

            val category = profile?.workCategory ?: inferCategoryFromTracks(workTracks)
            val ownerType = category.toCatalogOwnerType()
            val ownerCatalogs = catalogsByOwner["${ownerType.name}|$key"].orEmpty().let { list ->
                if (category == WorkCategory.ANIME) list
                else list.filter { it.themeType == null || it.themeType == AnimeThemeType.OST }
            }

            val (openings, endings, osts, insertSongs) = if (category == WorkCategory.ANIME) {
                val op = workTracks
                    .filter { it.recognitionMode != RecognitionMode.OST && (it.animeThemeType == AnimeThemeType.OPENING || it.animeThemeType == null) }
                    .sortedBy { it.animeThemeNumber ?: Int.MAX_VALUE }
                val ed = workTracks
                    .filter { it.animeThemeType == AnimeThemeType.ENDING }
                    .sortedBy { it.animeThemeNumber ?: Int.MAX_VALUE }
                val ins = workTracks
                    .filter { it.animeThemeType == AnimeThemeType.INSERT_SONG }
                val ost = workTracks
                    .filter { it.animeThemeType == AnimeThemeType.OST || (it.recognitionMode == RecognitionMode.OST && it.animeThemeType != AnimeThemeType.INSERT_SONG) }
                listOf(op, ed, ost, ins)
            } else {
                listOf(emptyList(), emptyList(), workTracks, emptyList())
            }

            val completeness = ProfileCompleteness(
                hasName = displayName.isNotBlank(),
                hasImage = !profile?.imageLocalPath.isNullOrBlank() || !profile?.imageRemoteUrl.isNullOrBlank()
            )

            AnimePlaylistGroup(
                profileId = profile?.id ?: 0L,
                animeTitle = displayName,
                workCategory = category,
                imageLocalPath = profile?.imageLocalPath,
                imageRemoteUrl = profile?.imageRemoteUrl,
                mediaType = profile?.mediaType ?: workTracks.firstNotNullOfOrNull { it.ostWorkType },
                researchAttempts = profile?.researchAttempts ?: 0,
                completeness = completeness,
                openings = openings,
                endings = endings,
                osts = osts,
                insertSongs = insertSongs,
                catalogTracks = ownerCatalogs
            )
        }.sortedBy { it.animeTitle.lowercase() }
    }

    private fun buildArtistPlaylistGroups(
        tracks: List<TrackEntity>,
        profiles: List<ArtistProfileEntity>,
        works: List<AnimeProfileEntity>,
        allCatalogs: List<CatalogTrackEntity>
    ): List<ArtistPlaylistGroup> {
        val forbiddenCorpus = AnimeArtistExclusionTracker.buildCorpus(works, tracks)

        val profilesByKey = profiles.associateBy { it.normalizedKey.trim().lowercase() }

        // Un morceau appartient à CHAQUE artiste crédité (principal + featuring) ;
        // à partir de 2 artistes, il appartient aussi à un groupe « collaboration » distinct.
        val groupedTracks = LinkedHashMap<String, MutableList<TrackEntity>>()
        val displayByKey = HashMap<String, String>()
        val collabTracks = LinkedHashMap<String, MutableList<TrackEntity>>()
        val collabParticipants = HashMap<String, List<String>>()
        val partnerCounts = HashMap<String, MutableMap<String, Int>>()
        for (track in tracks) {
            val people = CollabArtists.participants(track)
            if (people.isEmpty()) continue
            for (name in people) {
                val k = CollabArtists.key(name)
                displayByKey.putIfAbsent(k, name)
                groupedTracks.getOrPut(k) { mutableListOf() }.add(track)
            }
            if (people.size >= 2) {
                val ck = CollabArtists.collabKey(people)
                collabTracks.getOrPut(ck) { mutableListOf() }.add(track)
                collabParticipants.putIfAbsent(ck, people)
                for (name in people) {
                    val me = CollabArtists.key(name)
                    for (other in people) {
                        if (CollabArtists.key(other) == me) continue
                        val m = partnerCounts.getOrPut(me) { mutableMapOf() }
                        m[other] = (m[other] ?: 0) + 1
                    }
                }
            }
        }
        val artistCatalogsByKey = allCatalogs
            .filter { it.ownerType == CatalogOwnerType.ARTIST }
            .groupBy { it.ownerKey.trim().lowercase() }

        val allKeys = (groupedTracks.keys + profilesByKey.keys).map { it.trim().lowercase() }.distinct()
        val artistGroups = allKeys.mapNotNull { key ->
            val profile = profilesByKey[key]
            val artistTracks = groupedTracks[key].orEmpty()
            val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: displayByKey[key]?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null

            if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(displayName, forbiddenCorpus, associatedTracks = artistTracks)) {
                return@mapNotNull null
            }

            val completeness = ProfileCompleteness(
                hasName = displayName.isNotBlank(),
                hasImage = !profile?.imageLocalPath.isNullOrBlank() || !profile?.imageRemoteUrl.isNullOrBlank()
            )

            ArtistPlaylistGroup(
                profileId = profile?.id ?: 0L,
                artistName = displayName,
                imageLocalPath = profile?.imageLocalPath,
                imageRemoteUrl = profile?.imageRemoteUrl,
                researchAttempts = profile?.researchAttempts ?: 0,
                completeness = completeness,
                tracks = artistTracks,
                catalogTracks = artistCatalogsByKey[key].orEmpty(),
                collabPartners = partnerCounts[key].orEmpty().entries
                    .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
                    .map { it.key to it.value }
            )
        }
        val collabGroups = collabTracks.map { (ck, list) ->
            val people = collabParticipants.getValue(ck)
            ArtistPlaylistGroup(
                artistName = CollabArtists.collabDisplayName(people),
                completeness = ProfileCompleteness(hasName = true, hasImage = true),
                tracks = list,
                isCollab = true,
                participants = people
            )
        }
        return (artistGroups + collabGroups).sortedBy { it.artistName.lowercase() }
    }

    /** Doublons d'artistes uniquement (variantes d'orthographe). */
    suspend fun computeProbableEntityDuplicatesOnce(): List<ProbableEntityDuplicate> = withContext(Dispatchers.Default) {
        val tracks = dao.getAllActiveTracksOnce()
        val workProfiles = dao.getAnimeProfilesOnce()
        val artistProfiles = dao.getArtistProfilesOnce()
        val allCatalogs = dao.getAllCatalogTracksOnce()
        val dismissed = dao.getDismissedDuplicatePairsOnce().map { it.pairKey }.toSet()
        val artists = buildArtistPlaylistGroups(tracks, artistProfiles, workProfiles, allCatalogs)
        DuplicateAnalyzer.findProbableArtistDuplicates(artists, dismissed)
            .sortedByDescending { it.similarityPercent }
    }

    // Unified Works (Animes, Séries, Films) with 2-criteria completeness (Nom + Image) & catalog tracks
    val dynamicWorkPlaylistsFlow: Flow<List<AnimePlaylistGroup>> = combine(
        activeTracksFlow,
        animeProfilesFlow,
        catalogTracksFlow
    ) { tracks, profiles, allCatalogs ->
        buildWorkPlaylistGroups(tracks, profiles, allCatalogs)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    // Dynamic Category: Artists with persisted profile details, 2-criteria completeness & catalog tracks
    // Strictly excludes any registered Anime/Série/Film name so a Work NEVER appears as an Artist
    val dynamicArtistPlaylistsFlow: Flow<List<ArtistPlaylistGroup>> = combine(
        activeTracksFlow,
        artistProfilesFlow,
        animeProfilesFlow,
        catalogTracksFlow
    ) { tracks, profiles, works, allCatalogs ->
        buildArtistPlaylistGroups(tracks, profiles, works, allCatalogs)
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    val dynamicOstPlaylistsFlow: Flow<List<OstPlaylistGroup>> = activeTracksFlow.map { tracks ->
        tracks.filter { it.recognitionMode == RecognitionMode.OST }
            .groupBy { track ->
                val folderLeaf = track.folderPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
                val work = track.ostWorkTitle?.trim()?.takeIf { w ->
                    w.isNotBlank() && (track.confidenceStatus == ConfidenceStatus.CONFIRMED_USER || !w.equals(folderLeaf, ignoreCase = true))
                }
                work ?: "Œuvre non précisée"
            }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (work, workTracks) ->
                val sample = workTracks.firstOrNull()
                OstPlaylistGroup(
                    workTitle = work,
                    workType = sample?.ostWorkType ?: "Bande originale",
                    artworkPath = workTracks.firstNotNullOfOrNull { it.artworkLocalPath },
                    tracks = workTracks
                )
            }
    }.flowOn(Dispatchers.Default)

    fun observeTracksInPersonalPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        dao.observeTracksInPersonalPlaylist(playlistId)

    val smartPlaylistsFlow: Flow<List<SmartPlaylistGroup>> = activeTracksFlow.map { tracks ->
        listOf(
            SmartPlaylistGroup(
                type = SmartPlaylistType.MOST_PLAYED,
                tracks = tracks.filter { it.playCount > 0 }
                    .sortedWith(
                        compareByDescending<TrackEntity> { it.playCount }
                            .thenByDescending { it.totalListeningMs }
                            .thenByDescending { it.lastPlayedAt }
                    )
                    .take(50)
            ),
            SmartPlaylistGroup(
                type = SmartPlaylistType.RECENTLY_PLAYED,
                tracks = tracks.filter { it.lastPlayedAt > 0L }
                    .sortedByDescending { it.lastPlayedAt }
                    .take(50)
            ),
            SmartPlaylistGroup(
                type = SmartPlaylistType.RECENTLY_ADDED,
                tracks = tracks.sortedWith(
                    compareByDescending<TrackEntity> { it.addedAt }
                        .thenByDescending { it.dateModifiedSec }
                ).take(50)
            ),
            SmartPlaylistGroup(
                type = SmartPlaylistType.NEVER_PLAYED,
                tracks = tracks.filter { it.playCount == 0 }
                    .sortedBy { it.title.lowercase() }
            ),
            SmartPlaylistGroup(
                type = SmartPlaylistType.INCOMPLETE,
                tracks = tracks.filter { !it.computeCompleteness().isComplete }
                    .sortedBy { it.computeCompleteness().completedCount }
            )
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    val listeningStatsFlow: Flow<ListeningStatsSummary> = combine(
        activeTracksFlow,
        animeProfilesFlow,
        artistProfilesFlow
    ) { tracks, workProfiles, artistProfiles ->
        val worksByKey = workProfiles.associateBy { it.normalizedKey.trim().lowercase() }
        val artistsByKey = artistProfiles.associateBy { it.normalizedKey.trim().lowercase() }

        val topTracks = tracks
            .filter { it.playCount > 0 || it.totalListeningMs > 0L }
            .sortedWith(
                compareByDescending<TrackEntity> { it.playCount }
                    .thenByDescending { it.totalListeningMs }
                    .thenByDescending { it.lastPlayedAt }
            )
            .take(10)

        val workGroups = mutableMapOf<String, MutableList<TrackEntity>>()
        tracks.forEach { t ->
            if (t.playCount <= 0 && t.totalListeningMs <= 0L) return@forEach
            val wName = extractSafeAnimeOrOstName(t) ?: return@forEach
            workGroups.getOrPut(wName.trim().lowercase()) { mutableListOf() }.add(t)
        }
        val topWorks = workGroups.entries.map { (key, list) ->
            val profile = worksByKey[key]
            val name = profile?.displayName ?: extractSafeAnimeOrOstName(list.first()).orEmpty()
            val plays = list.sumOf { it.playCount }
            val ms = list.sumOf { it.totalListeningMs }
            RankedStatItem(
                name = name,
                subtitle = "${profile?.workCategory?.singularFr ?: "Œuvre"} • ${list.size} titre(s)",
                playCount = plays,
                totalListeningMs = ms,
                artworkLocalPath = profile?.imageLocalPath ?: list.firstNotNullOfOrNull { it.artworkLocalPath },
                artworkRemoteUrl = profile?.imageRemoteUrl ?: list.firstNotNullOfOrNull { it.artworkRemoteUrl },
                tracks = list.sortedByDescending { it.playCount }
            )
        }.sortedWith(
            compareByDescending<RankedStatItem> { it.playCount }
                .thenByDescending { it.totalListeningMs }
        ).take(10)

        val artistGroups = mutableMapOf<String, MutableList<TrackEntity>>()
        tracks.forEach { t ->
            if (t.playCount <= 0 && t.totalListeningMs <= 0L) return@forEach
            val aName = t.artist.trim()
            if (aName.isBlank()) return@forEach
            artistGroups.getOrPut(aName.lowercase()) { mutableListOf() }.add(t)
        }
        val topArtists = artistGroups.entries.map { (key, list) ->
            val profile = artistsByKey[key]
            val name = profile?.displayName ?: list.first().artist
            val plays = list.sumOf { it.playCount }
            val ms = list.sumOf { it.totalListeningMs }
            RankedStatItem(
                name = name,
                subtitle = "${list.size} titre(s) écouté(s)",
                playCount = plays,
                totalListeningMs = ms,
                artworkLocalPath = profile?.imageLocalPath ?: list.firstNotNullOfOrNull { it.artworkLocalPath },
                artworkRemoteUrl = profile?.imageRemoteUrl ?: list.firstNotNullOfOrNull { it.artworkRemoteUrl },
                tracks = list.sortedByDescending { it.playCount }
            )
        }.sortedWith(
            compareByDescending<RankedStatItem> { it.playCount }
                .thenByDescending { it.totalListeningMs }
        ).take(10)

        ListeningStatsSummary(
            totalPlays = tracks.sumOf { it.playCount },
            totalListeningMs = tracks.sumOf { it.totalListeningMs },
            playedTracksCount = tracks.count { it.playCount > 0 },
            totalTracksCount = tracks.size,
            topTracks = topTracks,
            topWorks = topWorks,
            topArtists = topArtists
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun runFullLibraryScanAndEnrich(
        triggerType: String,
        enrichNewAndUnidentified: Boolean = true
    ): ScanSummary = withContext(Dispatchers.IO) {
        val summary = scanner.scanIncremental()
        val settings = sleepDataStore.getCurrent()
        var identifiedCount = 0

        if (enrichNewAndUnidentified) {
            val candidates = dao.getAllActiveTracksOnce()
                .filter { !com.example.data.recognition.FilenameCanonicalizer.isMarkedNonMusic(it.researchAttempts) }
                .filter { !it.computeCompleteness().isComplete || it.lastAnalyzedAt == 0L }
                .sortedBy { it.researchAttempts }
                .take(25)

            for (track in candidates) {
                val identified = recognitionEngine.identifyTrack(
                    track = track,
                    modeOverride = if (track.modeValidated) track.recognitionMode else null
                )
                val comp = identified.computeCompleteness()
                val finalTrack = if (settings.autoWriteTags &&
                    comp.isComplete &&
                    identified.confidenceStatus == ConfidenceStatus.CONFIRMED_AUTO
                ) {
                    val writeRes = metadataEngine.writeTrackMetadata(identified)
                    identified.copy(
                        metadataWriteStatus = writeRes.status,
                        metadataWriteDetail = writeRes.detail
                    )
                } else identified

                dao.updateTrack(finalTrack)
                if (comp.isComplete) {
                    identifiedCount++
                }
            }
        }

        val logSummary = "Analysés: ${summary.scannedCount}, Nouveaux: ${summary.newlyAddedCount}, " +
            "Déplacés: ${summary.movedCount}, Complets (4/4): $identifiedCount"
        dao.insertAnalysisLog(
            AnalysisLogEntity(
                triggerType = triggerType,
                scannedCount = summary.scannedCount,
                newlyAddedCount = summary.newlyAddedCount,
                updatedCount = summary.updatedCount,
                identifiedCount = identifiedCount,
                summary = logSummary
            )
        )
        runCatching { runSilentAnimeAsArtistCleanup() }
        runCatching { rematchExistingCatalogsAgainstLibrary() }
        summary
    }

    suspend fun identifySingleTrack(
        track: TrackEntity,
        modeOverride: RecognitionMode? = null
    ): TrackEntity = withContext(Dispatchers.IO) {
        val settings = sleepDataStore.getCurrent()
        val updated = recognitionEngine.identifyTrack(track, modeOverride = modeOverride)
        val finalTrack = if (settings.autoWriteTags &&
            updated.computeCompleteness().isComplete &&
            updated.confidenceStatus == ConfidenceStatus.CONFIRMED_AUTO
        ) {
            val writeRes = metadataEngine.writeTrackMetadata(updated)
            updated.copy(
                metadataWriteStatus = writeRes.status,
                metadataWriteDetail = writeRes.detail
            )
        } else updated
        dao.updateTrack(finalTrack)
        ensureArtistProfileIfNotWork(finalTrack.artist)
        runCatching { runSilentAnimeAsArtistCleanup() }
        finalTrack
    }

    suspend fun reIdentifyTrackSingleField(
        track: TrackEntity,
        field: IdentificationField
    ): TrackEntity = withContext(Dispatchers.IO) {
        val updated = recognitionEngine.reIdentifySingleField(track, field)
        dao.updateTrack(updated)
        if (field == IdentificationField.ARTIST) {
            ensureArtistProfileIfNotWork(updated.artist)
        }
        runCatching { runSilentAnimeAsArtistCleanup() }
        dao.getTrackById(updated.id) ?: updated
    }

    suspend fun setTrackLocalArtwork(
        track: TrackEntity,
        localImagePath: String?
    ): TrackEntity = withContext(Dispatchers.IO) {
        val updated = track.copy(
            artworkLocalPath = localImagePath,
            artworkRemoteUrl = if (localImagePath == null) null else track.artworkRemoteUrl
        )
        val comp = updated.computeCompleteness()
        val finalTrack = updated.copy(
            confidenceScore = if (comp.isComplete) 100 else updated.confidenceScore.coerceAtLeast(comp.percent)
        )
        dao.updateTrack(finalTrack)
        finalTrack
    }

    suspend fun confirmAndSaveTrackEdit(
        edited: TrackEntity,
        writeToFile: Boolean,
        resetAssociatedMetadataOnRename: Boolean = false
    ): TrackEntity = withContext(Dispatchers.IO) {
        val existing = dao.getTrackById(edited.id)
        val newCleanTitle = edited.title.trim()
        val titleChanged = existing != null &&
            newCleanTitle.isNotBlank() &&
            newCleanTitle != existing.title.trim()

        if (titleChanged && resetAssociatedMetadataOnRename) {
            dao.clearCatalogMatchesForTrack(existing!!.id)
            val cleared = existing.copy(
                title = newCleanTitle,
                artist = "",
                singer = "",
                album = "",
                year = null,
                genre = "",
                modeValidated = false,
                researchAttempts = 0,
                animeTitle = null,
                animeSeasonOrArc = null,
                animeThemeType = null,
                animeThemeNumber = null,
                ostWorkTitle = null,
                ostWorkType = null,
                ostWorkSummary = null,
                versionTag = null,
                featuredArtists = "",
                manualOverrideFields = "",
                artworkLocalPath = null,
                artworkRemoteUrl = null,
                artworkIsThemeSpecific = false,
                syncedLyricsLrc = null,
                plainLyrics = null,
                lyricsSource = null,
                videoStreamUrl = null,
                videoTitle = null,
                videoSource = null,
                videoStatus = VideoAvailabilityStatus.UNAVAILABLE,
                videoLimitationReason = null,
                confidenceScore = 0,
                confidenceStatus = ConfidenceStatus.UNIDENTIFIED,
                identificationExplanation = "",
                rejectedSourcesJson = "",
                resolvedFieldSourcesJson = "",
                lastAnalyzedAt = 0L
            )
            dao.updateTrack(cleared)
            return@withContext if (recognitionEngine.isNetworkAvailable()) {
                identifySingleTrack(cleared, modeOverride = null)
            } else {
                cleared
            }
        }

        val existingHadArtwork = existing != null &&
            (!existing.artworkLocalPath.isNullOrBlank() || !existing.artworkRemoteUrl.isNullOrBlank())
        val editedClearedArtwork = edited.artworkLocalPath.isNullOrBlank() && edited.artworkRemoteUrl.isNullOrBlank()
        val existingHadLyrics = existing != null && SyncedLyricsCodec.hasValidSyncedTimecodes(existing.syncedLyricsLrc)
        val editedClearedLyrics = !SyncedLyricsCodec.hasValidSyncedTimecodes(edited.syncedLyricsLrc)

        val cleanedArtist = if (edited.artist.isNotBlank() && isWorkBlockedAsArtist(edited.artist)) {
            ""
        } else {
            edited.artist.trim()
        }
        val sanitized = edited.copy(
            title = newCleanTitle.ifBlank { edited.title },
            artist = cleanedArtist,
            singer = "",
            album = "",
            year = null,
            animeSeasonOrArc = null,
            plainLyrics = null,
            modeValidated = true,
            ostWorkSummary = null,
            identificationExplanation = ""
        ).let { base ->
            var rotated = SourceRotationCodec.pruneExpiredRejections(base)
            if (existingHadArtwork && editedClearedArtwork) {
                rotated = SourceRotationCodec.withRejectedCurrentSource(rotated, SourceFieldCategory.ARTWORK)
            }
            if (existingHadLyrics && editedClearedLyrics) {
                rotated = SourceRotationCodec.withRejectedCurrentSource(rotated, SourceFieldCategory.LYRICS)
            }
            rotated
        }.let { base ->
            val locksToAdd = buildSet {
                if (base.title.isNotBlank()) add(ManualLockField.TITLE)
                if (base.artist.isNotBlank()) add(ManualLockField.ARTIST)
                if (!base.animeTitle.isNullOrBlank() || !base.ostWorkTitle.isNullOrBlank()) add(ManualLockField.WORK)
                add(ManualLockField.CATEGORY)
                if (base.animeThemeNumber != null) add(ManualLockField.THEME_NUMBER)
                if (!base.versionTag.isNullOrBlank()) add(ManualLockField.VERSION)
            }
            base.withLockedManualFields(locksToAdd)
        }
        val comp = sanitized.computeCompleteness()
        val confirmed = sanitized.copy(
            confidenceStatus = if (comp.isComplete) ConfidenceStatus.CONFIRMED_USER else ConfidenceStatus.NEEDS_REVIEW,
            confidenceScore = if (comp.isComplete) 100 else comp.percent.coerceIn(20, 80),
            identificationExplanation = ""
        )
        val resultTrack = if (writeToFile) {
            val writeRes = metadataEngine.writeTrackMetadata(confirmed)
            confirmed.copy(
                metadataWriteStatus = writeRes.status,
                metadataWriteDetail = writeRes.detail
            )
        } else {
            confirmed
        }
        dao.updateTrack(resultTrack)
        ensureArtistProfileIfNotWork(resultTrack.artist)
        runCatching { runSilentAnimeAsArtistCleanup() }
        runCatching { rematchExistingCatalogsAgainstLibrary() }
        resultTrack
    }

    suspend fun countActiveTracksOnce(): Int = dao.countActiveTracksOnce()

    suspend fun unlockManualOverrides(trackId: Long): TrackEntity? = withContext(Dispatchers.IO) {
        val track = dao.getTrackById(trackId) ?: return@withContext null
        val unlocked = track.copy(manualOverrideFields = "")
        dao.updateTrack(unlocked)
        unlocked
    }

    suspend fun isWorkBlockedAsArtist(candidateName: String): Boolean = withContext(Dispatchers.IO) {
        val clean = candidateName.trim()
        if (clean.isBlank()) return@withContext false
        val works = dao.getAnimeProfilesOnce()
        val tracks = dao.getAllActiveTracksOnce()
        val associated = tracks.filter { it.artist.trim().equals(clean, ignoreCase = true) }
        val corpus = AnimeArtistExclusionTracker.buildCorpus(works, tracks)
        AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(
            candidateArtist = clean,
            corpus = corpus,
            minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
            associatedTracks = associated
        )
    }

    /**
     * Tracker silencieux (offscreen) : exécute les trackers locaux sans réseau et sans UI visible.
     */
    suspend fun runSilentAnimeAsArtistCleanup() {
        runAllLocalTrackersSilently(includeConsistency = false)
    }

    suspend fun runAllLocalTrackersSilently(
        includeConsistency: Boolean = true
    ): LocalTrackerRunSummary = withContext(Dispatchers.IO) {
        val audits = mutableListOf<InternalConflictAuditEntity>()
        var animeRemoved = 0
        var crossArtistResolved = 0
        var consistencyFixed = 0

        val works = dao.getAnimeProfilesOnce()
        var tracks = dao.getAllActiveTracksOnce()
        val corpus = AnimeArtistExclusionTracker.buildCorpus(works, tracks)

        // Tracker 1 : Probabiliste (>= 75 %) — supprime automatiquement les animés/œuvres détectés parmi les artistes
        if (works.isNotEmpty() || tracks.any { !it.animeTitle.isNullOrBlank() || !it.ostWorkTitle.isNullOrBlank() }) {
            val tracksByArtistKey = tracks.filter { it.artist.isNotBlank() }
                .groupBy { it.artist.trim().lowercase() }

            dao.getArtistProfilesOnce().forEach { artist ->
                val associated = tracksByArtistKey[artist.normalizedKey.trim().lowercase()]
                    ?: tracksByArtistKey[artist.displayName.trim().lowercase()]
                    ?: emptyList()
                val match = AnimeArtistExclusionTracker.findMatchingRegisteredWork(
                    candidateArtist = artist.displayName,
                    corpus = corpus,
                    minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
                    associatedTracks = associated
                ) ?: AnimeArtistExclusionTracker.findMatchingRegisteredWork(
                    candidateArtist = artist.normalizedKey,
                    corpus = corpus,
                    minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
                    associatedTracks = associated
                )
                if (match != null) {
                    dao.deleteArtistProfile(artist.id)
                    animeRemoved++
                    audits += InternalConflictAuditEntity(
                        trackerType = "ANIME_AS_ARTIST",
                        entityKey = artist.normalizedKey,
                        detailsSummary = "Profil artiste '${artist.displayName}' supprimé (${match.confidencePercent}% -> '${match.matchedDisplayName}')",
                        confidencePercent = match.confidencePercent,
                        actionTaken = "DELETED_ARTIST_PROFILE"
                    )
                }
            }

            dao.getAllCatalogTracksOnce()
                .filter { it.ownerType == CatalogOwnerType.ARTIST }
                .map { it.ownerKey to it.ownerDisplayName }
                .distinct()
                .forEach { (ownerKey, ownerDisplay) ->
                    val associated = tracksByArtistKey[ownerKey.trim().lowercase()].orEmpty()
                    val match = AnimeArtistExclusionTracker.findMatchingRegisteredWork(
                        candidateArtist = ownerDisplay,
                        corpus = corpus,
                        minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
                        associatedTracks = associated
                    ) ?: AnimeArtistExclusionTracker.findMatchingRegisteredWork(
                        candidateArtist = ownerKey,
                        corpus = corpus,
                        minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
                        associatedTracks = associated
                    )
                    if (match != null) {
                        dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, ownerKey)
                        animeRemoved++
                        audits += InternalConflictAuditEntity(
                            trackerType = "ANIME_AS_ARTIST",
                            entityKey = ownerKey,
                            detailsSummary = "Catalogue artiste '$ownerDisplay' supprimé (${match.confidencePercent}% -> '${match.matchedDisplayName}')",
                            confidencePercent = match.confidencePercent,
                            actionTaken = "DELETED_ARTIST_CATALOG"
                        )
                    }
                }

            tracks.forEach { track ->
                val sanitized = AnimeArtistExclusionTracker.sanitizeTrackIfArtistIsWork(track, corpus)
                if (sanitized != null && sanitized != track) {
                    dao.updateTrack(sanitized)
                    animeRemoved++
                    audits += InternalConflictAuditEntity(
                        trackerType = "ANIME_AS_ARTIST",
                        entityKey = track.artist.lowercase(),
                        detailsSummary = "Champ artiste '${track.artist}' retiré sur '${track.title}'",
                        confidencePercent = 85,
                        actionTaken = "SANITIZED_TRACK_ARTIST",
                        trackId = track.id
                    )
                }
            }
            tracks = dao.getAllActiveTracksOnce()
        }

        // Tracker 2 : Conflits inter-artistes (dissocie automatiquement sans confirmation)
        val crossRes = LocalConflictTrackers.resolveCrossArtistConflicts(
            tracks = tracks,
            catalogItems = dao.getAllCatalogTracksOnce(),
            artistMatchesFn = { a, b -> recognitionEngine.artistMatches(a, b) }
        )
        crossRes.clearedCatalogItems.forEach { dao.updateCatalogTrack(it) }
        crossRes.updatedTracks.forEach { dao.updateTrack(it) }
        crossArtistResolved = crossRes.clearedCatalogItems.size + crossRes.updatedTracks.size
        audits += crossRes.auditEntries

        // Tracker 3 : Vérification de cohérence purement locale (inversions, bruit, mode)
        if (includeConsistency) {
            val latestTracks = if (crossRes.updatedTracks.isNotEmpty()) dao.getAllActiveTracksOnce() else tracks
            val consistencyRes = LocalConflictTrackers.verifyLocalConsistency(
                tracks = latestTracks,
                workCorpus = corpus,
                artistMatchesFn = { a, b -> recognitionEngine.artistMatches(a, b) }
            )
            consistencyRes.updatedTracks.forEach { dao.updateTrack(it) }
            consistencyFixed = consistencyRes.updatedTracks.size
            audits += consistencyRes.auditEntries
        }

        if (audits.isNotEmpty()) {
            dao.insertConflictAudits(audits)
            dao.pruneOldConflictAudits(250)
        }

        LocalTrackerRunSummary(
            animeRemoved = animeRemoved,
            crossArtistResolved = crossArtistResolved,
            consistencyFixed = consistencyFixed
        )
    }

    private suspend fun ensureArtistProfileIfNotWork(artistName: String) {
        val cleanArtist = artistName.trim()
        if (cleanArtist.isBlank()) return
        val key = cleanArtist.lowercase()
        val works = dao.getAnimeProfilesOnce()
        val tracks = dao.getAllActiveTracksOnce()
        val associated = tracks.filter { it.artist.trim().equals(cleanArtist, ignoreCase = true) }
        val corpus = AnimeArtistExclusionTracker.buildCorpus(works, tracks)
        if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(
                candidateArtist = cleanArtist,
                corpus = corpus,
                minConfidencePercent = AnimeArtistExclusionTracker.DEFAULT_CONFIDENCE_THRESHOLD,
                associatedTracks = associated
            )
        ) {
            dao.deleteArtistProfileByKey(key)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, key)
            return
        }
        if (dao.getArtistProfileByKey(key) == null) {
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = key,
                    displayName = cleanArtist,
                    isManual = true
                )
            )
        }
    }

    // Personal Playlists (with cover images & multi-track batch support)
    suspend fun createPersonalPlaylist(name: String): Long =
        dao.insertPersonalPlaylist(PersonalPlaylistEntity(name = name.trim()))

    suspend fun savePersonalPlaylistProfile(
        playlistId: Long?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean
    ): Long = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val existing = playlistId?.let { dao.getPersonalPlaylistById(it) }
        val cleanImgUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }

        val finalRemoteUrl: String?
        val finalLocalPath: String?
        when {
            removeImage -> {
                finalRemoteUrl = null
                finalLocalPath = null
            }
            !localImagePath.isNullOrBlank() -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = localImagePath
            }
            cleanImgUrl != null && cleanImgUrl != existing?.imageRemoteUrl -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = recognitionEngine.downloadAndCacheArt(
                    cleanImgUrl,
                    "personal_pl_${cleanName.hashCode()}"
                ) ?: existing?.imageLocalPath
            }
            else -> {
                finalRemoteUrl = cleanImgUrl ?: existing?.imageRemoteUrl
                finalLocalPath = existing?.imageLocalPath
            }
        }

        if (existing == null) {
            dao.insertPersonalPlaylist(
                PersonalPlaylistEntity(
                    name = cleanName,
                    imageRemoteUrl = finalRemoteUrl,
                    imageLocalPath = finalLocalPath
                )
            )
        } else {
            dao.updatePersonalPlaylist(
                existing.copy(
                    name = cleanName,
                    imageRemoteUrl = finalRemoteUrl,
                    imageLocalPath = finalLocalPath
                )
            )
            existing.id
        }
    }

    suspend fun renamePersonalPlaylist(playlistId: Long, newName: String) =
        dao.renamePersonalPlaylist(playlistId, newName.trim())

    suspend fun deletePersonalPlaylist(playlistId: Long) =
        dao.deletePersonalPlaylist(playlistId)

    suspend fun deletePersonalPlaylists(playlistIds: List<Long>) {
        if (playlistIds.isNotEmpty()) {
            dao.deletePersonalPlaylists(playlistIds)
        }
    }

    suspend fun addTrackToPersonalPlaylist(playlistId: Long, trackId: Long) {
        val nextPos = dao.getMaxPlaylistPosition(playlistId) + 1
        dao.upsertPlaylistTrackRef(PlaylistTrackCrossRef(playlistId, trackId, nextPos))
    }

    suspend fun addTracksToPersonalPlaylist(playlistId: Long, trackIds: List<Long>) = withContext(Dispatchers.IO) {
        var nextPos = dao.getMaxPlaylistPosition(playlistId) + 1
        trackIds.distinct().forEach { trackId ->
            dao.upsertPlaylistTrackRef(PlaylistTrackCrossRef(playlistId, trackId, nextPos++))
        }
    }

    suspend fun removeTrackFromPersonalPlaylist(playlistId: Long, trackId: Long) =
        dao.removeTrackFromPersonalPlaylist(playlistId, trackId)

    suspend fun reorderPersonalPlaylist(playlistId: Long, orderedTrackIds: List<Long>) =
        dao.reorderPersonalPlaylist(playlistId, orderedTrackIds)

    // Temporary Up-Next Queue
    suspend fun replaceQueue(trackIds: List<Long>) = dao.replaceQueue(trackIds)

    suspend fun addTrackToQueue(trackId: Long) {
        val nextPos = dao.getMaxQueuePosition() + 1
        dao.insertQueueItem(QueueItemEntity(trackId = trackId, position = nextPos))
    }

    suspend fun addTracksToQueue(trackIds: List<Long>) {
        var nextPos = dao.getMaxQueuePosition() + 1
        trackIds.forEach { id ->
            dao.insertQueueItem(QueueItemEntity(trackId = id, position = nextPos++))
        }
    }

    suspend fun removeQueueItem(queueId: Long) = dao.deleteQueueItem(queueId)

    suspend fun clearQueue() = dao.clearQueue()

    suspend fun reorderQueue(items: List<QueueItemEntity>) = dao.reorderQueue(items)

    // Sources & Folders
    suspend fun addFolderRule(pathOrUri: String, displayName: String, ruleType: FolderRuleType, isSafTree: Boolean = false) {
        dao.insertFolderRule(
            FolderRuleEntity(
                pathOrUri = pathOrUri,
                displayName = displayName,
                ruleType = ruleType,
                isSystemDefault = false,
                isSafTree = isSafTree
            )
        )
    }

    suspend fun deleteFolderRule(ruleId: Long) = dao.deleteFolderRule(ruleId)

    // Library Removal vs Permanent Deletion
    suspend fun removeFromLibraryOnly(trackId: Long) = storageManager.removeFromLibraryOnly(trackId)

    suspend fun restoreExcludedTrack(excluded: ExcludedTrackEntity) =
        storageManager.restoreExcludedTrack(excluded)

    suspend fun deleteTracksPermanently(tracks: List<TrackEntity>): FileDeleteOutcome =
        storageManager.deletePermanentlyFromStorage(tracks)

    suspend fun finalizeDeletedTracks(tracks: List<TrackEntity>) =
        storageManager.finalizeDeletedRecords(tracks)

    // Duplicates Analysis & Probable Entity Duplicate Tracker
    suspend fun dismissProbableDuplicatePair(candidate: ProbableEntityDuplicate) = withContext(Dispatchers.IO) {
        dao.upsertDismissedDuplicatePair(
            DismissedDuplicatePairEntity(
                pairKey = candidate.pairKey,
                entityKind = candidate.entityKind,
                leftName = candidate.leftName,
                rightName = candidate.rightName,
                dismissedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun mergeArtistProfiles(keepName: String, removeName: String) = withContext(Dispatchers.IO) {
        val keepClean = keepName.trim()
        val keepKey = keepClean.lowercase()
        val removeKey = removeName.trim().lowercase()
        if (keepKey == removeKey || keepKey.isBlank() || removeKey.isBlank()) return@withContext

        dao.renameArtistOnTracks(removeKey, keepClean)
        val keepProfile = dao.getArtistProfileByKey(keepKey)
        val removeProfile = dao.getArtistProfileByKey(removeKey)
        if (keepProfile == null) {
            dao.upsertArtistProfile(
                ArtistProfileEntity(
                    normalizedKey = keepKey,
                    displayName = keepClean,
                    imageRemoteUrl = removeProfile?.imageRemoteUrl,
                    imageLocalPath = removeProfile?.imageLocalPath,
                    isManual = true
                )
            )
        } else if (keepProfile.imageLocalPath.isNullOrBlank() && keepProfile.imageRemoteUrl.isNullOrBlank() && removeProfile != null) {
            dao.upsertArtistProfile(
                keepProfile.copy(
                    imageRemoteUrl = removeProfile.imageRemoteUrl,
                    imageLocalPath = removeProfile.imageLocalPath
                )
            )
        }
        dao.deleteArtistProfileByKey(removeKey)
        dao.renameCatalogOwner(CatalogOwnerType.ARTIST, removeKey, keepKey, keepClean)
        rematchExistingCatalogsAgainstLibrary()
    }

    suspend fun mergeWorkProfiles(
        keepName: String,
        removeName: String,
        workCategory: WorkCategory
    ) = withContext(Dispatchers.IO) {
        val keepClean = keepName.trim()
        val keepKey = keepClean.lowercase()
        val removeKey = removeName.trim().lowercase()
        if (keepKey == removeKey || keepKey.isBlank() || removeKey.isBlank()) return@withContext

        dao.renameAnimeTitleOnTracks(removeKey, keepClean)
        dao.renameOstWorkTitleOnTracks(removeKey, keepClean)

        val keepProfile = dao.getAnimeProfileByKey(keepKey)
        val removeProfile = dao.getAnimeProfileByKey(removeKey)
        if (keepProfile == null) {
            dao.upsertAnimeProfile(
                AnimeProfileEntity(
                    normalizedKey = keepKey,
                    displayName = keepClean,
                    workCategory = removeProfile?.workCategory ?: workCategory,
                    imageRemoteUrl = removeProfile?.imageRemoteUrl,
                    imageLocalPath = removeProfile?.imageLocalPath,
                    year = null,
                    mediaType = removeProfile?.mediaType ?: workCategory.singularFr,
                    isManual = true
                )
            )
        } else if (removeProfile != null) {
            val missingArt = keepProfile.imageLocalPath.isNullOrBlank() && keepProfile.imageRemoteUrl.isNullOrBlank()
            val updated = keepProfile.copy(
                imageRemoteUrl = if (missingArt) removeProfile.imageRemoteUrl else keepProfile.imageRemoteUrl,
                imageLocalPath = if (missingArt) removeProfile.imageLocalPath else keepProfile.imageLocalPath,
                year = null,
                mediaType = keepProfile.mediaType ?: removeProfile.mediaType
            )
            if (updated != keepProfile) {
                dao.upsertAnimeProfile(updated)
            }
        }
        dao.deleteAnimeProfileByKey(removeKey)
        dao.renameCatalogOwner(workCategory.toCatalogOwnerType(), removeKey, keepKey, keepClean)
        rematchExistingCatalogsAgainstLibrary()
    }

    // Local Photo Picker copy to internal storage
    suspend fun copyPickedImageToLocalArt(uri: Uri, prefix: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "profile_art").apply { mkdirs() }
            val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40).ifBlank { "art" }
            val outFile = File(dir, "${safePrefix}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            outFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    // Work (Animes / Séries / Films) & Artist Profiles Sync, Enrichment & Manual Management
    suspend fun syncMissingProfilesFromTracks() = withContext(Dispatchers.IO) {
        val tracks = dao.getAllActiveTracksOnce()
        val existingAnimes = dao.getAnimeProfilesOnce()
            .associateBy { it.normalizedKey.trim().lowercase() }
            .toMutableMap()
        val existingArtists = dao.getArtistProfilesOnce()
            .associateBy { it.normalizedKey.trim().lowercase() }
            .toMutableMap()

        val newAnimes = mutableListOf<AnimeProfileEntity>()
        val removeArtistIds = mutableListOf<Long>()
        val newArtists = mutableListOf<ArtistProfileEntity>()

        tracks.forEach { track ->
            val workName = extractSafeAnimeOrOstName(track)
            if (!workName.isNullOrBlank()) {
                val key = workName.trim().lowercase()
                if (!existingAnimes.containsKey(key)) {
                    val cat = inferCategoryFromTracks(listOf(track))
                    val profile = AnimeProfileEntity(
                        normalizedKey = key,
                        displayName = workName,
                        workCategory = cat,
                        year = null,
                        mediaType = track.ostWorkType
                    )
                    newAnimes.add(profile)
                    existingAnimes[key] = profile
                }
            }
        }

        val forbiddenCorpus = AnimeArtistExclusionTracker.buildCorpus(existingAnimes.values.toList(), tracks)
        val tracksByArtistKey = tracks.filter { it.artist.isNotBlank() }
            .groupBy { it.artist.trim().lowercase() }

        // Silently remove any artist profile whose name/alias matches an Anime or Work on the device (>= 75%)
        val removedArtistKeys = mutableSetOf<String>()
        existingArtists.values.toList().forEach { artistProf ->
            val k = artistProf.normalizedKey.trim().lowercase()
            val associated = tracksByArtistKey[k]
                ?: tracksByArtistKey[artistProf.displayName.trim().lowercase()]
                ?: emptyList()
            if (AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(
                    candidateArtist = artistProf.displayName,
                    corpus = forbiddenCorpus,
                    associatedTracks = associated
                ) ||
                AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(
                    candidateArtist = artistProf.normalizedKey,
                    corpus = forbiddenCorpus,
                    associatedTracks = associated
                )
            ) {
                removeArtistIds.add(artistProf.id)
                existingArtists.remove(k)
                removedArtistKeys.add(k)
            }
        }

        // Clean any bogus track.artist equal to a registered anime/work
        val sanitizedTracks = mutableListOf<TrackEntity>()
        tracks.forEach { track ->
            val sanitized = AnimeArtistExclusionTracker.sanitizeTrackIfArtistIsWork(track, forbiddenCorpus)
            if (sanitized != null && sanitized != track) {
                sanitizedTracks.add(sanitized)
            } else {
                val artistName = track.artist.trim()
                if (artistName.isNotBlank()) {
                    val key = artistName.lowercase()
                    val associated = tracksByArtistKey[key].orEmpty()
                    if (!AnimeArtistExclusionTracker.isBlockedAnimeAsArtist(
                            candidateArtist = artistName,
                            corpus = forbiddenCorpus,
                            associatedTracks = associated
                        ) &&
                        !existingArtists.containsKey(key)
                    ) {
                        val prof = ArtistProfileEntity(normalizedKey = key, displayName = artistName)
                        newArtists.add(prof)
                        existingArtists[key] = prof
                    }
                }
            }
        }

        if (newAnimes.isNotEmpty() || removeArtistIds.isNotEmpty() || newArtists.isNotEmpty()) {
            dao.syncProfilesBatch(newAnimes, removeArtistIds, newArtists)
        }
        removedArtistKeys.forEach { k ->
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, k)
        }
        sanitizedTracks.forEach { updated ->
            dao.updateTrack(updated)
        }
    }

    suspend fun enrichSingleWorkProfile(workName: String, defaultCategory: WorkCategory = WorkCategory.ANIME): AnimeProfileEntity =
        withContext(Dispatchers.IO) {
            val clean = workName.trim()
            val key = clean.lowercase()
            val current = dao.getAnimeProfileByKey(key) ?: AnimeProfileEntity(
                normalizedKey = key,
                displayName = clean,
                workCategory = defaultCategory
            )
            val enriched = profileEnricher.enrichAnimeProfile(current)
            val id = dao.upsertAnimeProfile(enriched)
            runSilentAnimeAsArtistCleanup()
            if (enriched.id == 0L) enriched.copy(id = id) else enriched
        }

    suspend fun enrichSingleArtistProfile(artistName: String): ArtistProfileEntity = withContext(Dispatchers.IO) {
        val clean = artistName.trim()
        val key = clean.lowercase()
        if (isWorkBlockedAsArtist(clean)) {
            dao.deleteArtistProfileByKey(key)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, key)
            return@withContext ArtistProfileEntity(normalizedKey = key, displayName = clean)
        }
        val current = dao.getArtistProfileByKey(key) ?: ArtistProfileEntity(
            normalizedKey = key,
            displayName = clean
        )
        val enriched = profileEnricher.enrichArtistProfile(current)
        val id = dao.upsertArtistProfile(enriched)
        if (enriched.id == 0L) enriched.copy(id = id) else enriched
    }

    suspend fun saveManualWorkProfile(
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        mediaType: String?,
        workCategory: WorkCategory,
        autoSearchMissing: Boolean
    ): AnimeProfileEntity = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val newKey = cleanName.lowercase()
        val oldKey = originalKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val oldProfile = oldKey?.let { dao.getAnimeProfileByKey(it) }
        val targetExisting = dao.getAnimeProfileByKey(newKey)
        val base = targetExisting ?: oldProfile

        val cleanImgUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }
        val finalRemoteUrl: String?
        val finalLocalPath: String?

        when {
            removeImage -> {
                finalRemoteUrl = null
                finalLocalPath = null
            }
            !localImagePath.isNullOrBlank() -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = localImagePath
            }
            cleanImgUrl != null && cleanImgUrl != base?.imageRemoteUrl -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = recognitionEngine.downloadAndCacheArt(cleanImgUrl, "work_profile_${newKey.hashCode()}")
                    ?: base?.imageLocalPath
            }
            else -> {
                finalRemoteUrl = cleanImgUrl ?: base?.imageRemoteUrl
                finalLocalPath = base?.imageLocalPath
            }
        }

        val draft = AnimeProfileEntity(
            id = targetExisting?.id ?: oldProfile?.id ?: 0L,
            normalizedKey = newKey,
            displayName = cleanName,
            workCategory = workCategory,
            description = "",
            imageRemoteUrl = finalRemoteUrl,
            imageLocalPath = finalLocalPath,
            year = base?.year,
            mediaType = mediaType?.trim()?.takeIf { it.isNotBlank() } ?: base?.mediaType,
            isManual = true,
            researchAttempts = base?.researchAttempts ?: 0,
            lastResearchedAt = base?.lastResearchedAt ?: 0L
        )
        val savedId = dao.saveOrRenameAnimeProfileAtomically(draft, oldKey)
        // Ensure a saved Work (Anime / Série / Film) never lingers as an Artist profile
        dao.deleteArtistProfileByKey(newKey)
        runSilentAnimeAsArtistCleanup()
        val persisted = if (draft.id == 0L) draft.copy(id = savedId) else draft

        if (autoSearchMissing && !persisted.computeCompleteness().isComplete && recognitionEngine.isNetworkAvailable()) {
            val enriched = profileEnricher.enrichAnimeProfile(persisted)
            dao.upsertAnimeProfile(enriched)
            enriched
        } else {
            persisted
        }
    }

    suspend fun saveManualArtistProfile(
        originalKey: String?,
        name: String,
        imageUrl: String?,
        localImagePath: String?,
        removeImage: Boolean,
        autoSearchMissing: Boolean
    ): ArtistProfileEntity = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val newKey = cleanName.lowercase()
        val oldKey = originalKey?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

        // Automatically block offscreen if attempting to save a registered Anime/Work as an Artist
        if (isWorkBlockedAsArtist(cleanName)) {
            dao.deleteArtistProfileByKey(newKey)
            oldKey?.let { dao.deleteArtistProfileByKey(it) }
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, newKey)
            return@withContext ArtistProfileEntity(normalizedKey = newKey, displayName = cleanName)
        }

        val oldProfile = oldKey?.let { dao.getArtistProfileByKey(it) }
        val targetExisting = dao.getArtistProfileByKey(newKey)
        val base = targetExisting ?: oldProfile

        val cleanImgUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }
        val finalRemoteUrl: String?
        val finalLocalPath: String?

        when {
            removeImage -> {
                finalRemoteUrl = null
                finalLocalPath = null
            }
            !localImagePath.isNullOrBlank() -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = localImagePath
            }
            cleanImgUrl != null && cleanImgUrl != base?.imageRemoteUrl -> {
                finalRemoteUrl = cleanImgUrl
                finalLocalPath = recognitionEngine.downloadAndCacheArt(cleanImgUrl, "artist_profile_${newKey.hashCode()}")
                    ?: base?.imageLocalPath
            }
            else -> {
                finalRemoteUrl = cleanImgUrl ?: base?.imageRemoteUrl
                finalLocalPath = base?.imageLocalPath
            }
        }

        val draft = ArtistProfileEntity(
            id = targetExisting?.id ?: oldProfile?.id ?: 0L,
            normalizedKey = newKey,
            displayName = cleanName,
            description = "",
            imageRemoteUrl = finalRemoteUrl,
            imageLocalPath = finalLocalPath,
            isManual = true,
            researchAttempts = base?.researchAttempts ?: 0,
            lastResearchedAt = base?.lastResearchedAt ?: 0L
        )
        val savedId = dao.saveOrRenameArtistProfileAtomically(draft, oldKey)
        val persisted = if (draft.id == 0L) draft.copy(id = savedId) else draft

        if (autoSearchMissing && !persisted.computeCompleteness().isComplete && recognitionEngine.isNetworkAvailable()) {
            val enriched = profileEnricher.enrichArtistProfile(persisted)
            dao.upsertArtistProfile(enriched)
            enriched
        } else {
            persisted
        }
    }

    suspend fun deleteWorkProfilesKeepingTracks(workNames: List<String>) = withContext(Dispatchers.IO) {
        val keys = workNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        if (keys.isNotEmpty()) {
            dao.deleteWorkProfilesKeepingTracks(keys)
        }
    }

    /**
     * Supprime la fiche artiste et le détache réellement de ses morceaux :
     * - artiste principal : champ vidé ET verrouillé (sinon le scan/l'identification le réassigne) ;
     * - featuring : retiré de la liste (verrou `FEATURED`).
     * Les fichiers audio ne sont jamais touchés.
     */
    suspend fun deleteArtistProfilesKeepingTracks(artistNames: List<String>) = withContext(Dispatchers.IO) {
        val keys = artistNames.map { CollabArtists.key(it) }.filter { it.isNotBlank() }.distinct()
        if (keys.isEmpty()) return@withContext
        val affected = dao.getAllActiveTracksOnce().mapNotNull { t ->
            val people = CollabArtists.participants(t)
            // Trois façons d'être visé : un des artistes crédités, la chaîne artiste complète
            // (« A、B », « A - Titre »), ou le groupe collaboration affiché « A & B ».
            val hit = people.any { CollabArtists.key(it) in keys } ||
                CollabArtists.key(t.artist) in keys ||
                (people.size >= 2 && CollabArtists.key(CollabArtists.collabDisplayName(people)) in keys)
            if (hit) t to people else null
        }
        for ((t, people) in affected) {
            val wholeCredit = CollabArtists.key(t.artist) in keys ||
                (people.size >= 2 && CollabArtists.key(CollabArtists.collabDisplayName(people)) in keys)
            val updated = if (wholeCredit) {
                t.copy(artist = "", featuredArtists = "", singer = "")
                    .withLockedManualFields(setOf(ManualLockField.ARTIST, ManualLockField.FEATURED))
            } else {
                detachArtists(t, people, keys)
            }
            dao.updateTrack(updated)
        }
        keys.forEach { key ->
            dao.deleteArtistProfileByKey(key)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, key)
        }
    }

    /** Retire [keys] des crédits d'un morceau : si l'artiste principal part, le premier featuring le remplace. */
    private fun detachArtists(track: TrackEntity, people: List<String>, keys: List<String>): TrackEntity {
        val remaining = people.filter { CollabArtists.key(it) !in keys }
        return track.copy(
            artist = remaining.firstOrNull().orEmpty(),
            featuredArtists = remaining.drop(1).joinToString(", "),
            singer = ""
        ).withLockedManualFields(setOf(ManualLockField.ARTIST, ManualLockField.FEATURED))
    }

    suspend fun assignTrackToWork(
        track: TrackEntity,
        workName: String,
        role: AnimeThemeType,
        themeNumber: Int?,
        workCategory: WorkCategory = WorkCategory.ANIME
    ): TrackEntity = withContext(Dispatchers.IO) {
        val cleanWork = workName.trim()
        val key = cleanWork.lowercase()
        if (dao.getAnimeProfileByKey(key) == null) {
            dao.upsertAnimeProfile(
                AnimeProfileEntity(
                    normalizedKey = key,
                    displayName = cleanWork,
                    workCategory = workCategory,
                    mediaType = workCategory.singularFr
                )
            )
        }
        val effectiveRole = if (workCategory == WorkCategory.ANIME) role else AnimeThemeType.OST
        val effectiveNum = if (workCategory == WorkCategory.ANIME && effectiveRole != AnimeThemeType.OST && effectiveRole != AnimeThemeType.INSERT_SONG) themeNumber else null
        val updated = buildTrackAssignedToWork(track, cleanWork, effectiveRole, effectiveNum, workCategory)
        dao.updateTrack(updated)
        runSilentAnimeAsArtistCleanup()
        updated
    }

    suspend fun assignTracksToWork(
        assignments: List<AnimeTrackDraft>,
        workName: String,
        workCategory: WorkCategory = WorkCategory.ANIME
    ): Int = withContext(Dispatchers.IO) {
        if (assignments.isEmpty()) return@withContext 0
        val cleanWork = workName.trim()
        val key = cleanWork.lowercase()
        if (dao.getAnimeProfileByKey(key) == null) {
            dao.upsertAnimeProfile(
                AnimeProfileEntity(
                    normalizedKey = key,
                    displayName = cleanWork,
                    workCategory = workCategory,
                    mediaType = workCategory.singularFr
                )
            )
        }
        assignments.forEach { draft ->
            val effectiveRole = if (workCategory == WorkCategory.ANIME) draft.role else AnimeThemeType.OST
            val effectiveNum = if (workCategory == WorkCategory.ANIME && effectiveRole != AnimeThemeType.OST && effectiveRole != AnimeThemeType.INSERT_SONG) draft.themeNumber else null
            val updated = buildTrackAssignedToWork(draft.track, cleanWork, effectiveRole, effectiveNum, workCategory)
            dao.updateTrack(updated)
        }
        runSilentAnimeAsArtistCleanup()
        assignments.size
    }

    private fun buildTrackAssignedToWork(
        track: TrackEntity,
        cleanWork: String,
        role: AnimeThemeType,
        themeNumber: Int?,
        workCategory: WorkCategory
    ): TrackEntity = when (workCategory) {
        WorkCategory.ANIME -> track.copy(
            recognitionMode = RecognitionMode.ANIME,
            modeValidated = true,
            animeTitle = cleanWork,
            ostWorkTitle = if (role == AnimeThemeType.OST) cleanWork else track.ostWorkTitle,
            ostWorkType = "Animé",
            ostWorkSummary = null,
            animeThemeType = role,
            animeThemeNumber = if (role == AnimeThemeType.OST || role == AnimeThemeType.INSERT_SONG) null else themeNumber,
            confidenceStatus = ConfidenceStatus.CONFIRMED_USER
        ).withLockedManualFields(setOf(ManualLockField.WORK, ManualLockField.CATEGORY, ManualLockField.THEME_NUMBER))
        WorkCategory.SERIES, WorkCategory.FILM -> track.copy(
            recognitionMode = RecognitionMode.OST,
            modeValidated = true,
            animeTitle = null,
            ostWorkTitle = cleanWork,
            ostWorkType = workCategory.singularFr,
            ostWorkSummary = null,
            animeThemeType = AnimeThemeType.OST,
            animeThemeNumber = null,
            confidenceStatus = ConfidenceStatus.CONFIRMED_USER
        ).withLockedManualFields(setOf(ManualLockField.WORK, ManualLockField.CATEGORY))
    }

    suspend fun removeTrackFromWork(track: TrackEntity) = withContext(Dispatchers.IO) {
        val updated = track.copy(
            recognitionMode = RecognitionMode.CLASSIC_MUSIC,
            animeTitle = null,
            ostWorkTitle = null,
            ostWorkType = null,
            ostWorkSummary = null,
            animeThemeType = null,
            animeThemeNumber = null
        )
        dao.updateTrack(updated)
    }

    suspend fun assignTrackToArtist(track: TrackEntity, artistName: String): TrackEntity = withContext(Dispatchers.IO) {
        val cleanArtist = artistName.trim()
        val key = cleanArtist.lowercase()
        if (isWorkBlockedAsArtist(cleanArtist)) {
            dao.deleteArtistProfileByKey(key)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, key)
            return@withContext track
        }
        if (dao.getArtistProfileByKey(key) == null) {
            dao.upsertArtistProfile(ArtistProfileEntity(normalizedKey = key, displayName = cleanArtist))
        }
        val updated = track.copy(artist = cleanArtist, singer = "").withLockedManualFields(setOf(ManualLockField.ARTIST))
        dao.updateTrack(updated)
        runCatching { rematchExistingCatalogsAgainstLibrary() }
        updated
    }

    suspend fun assignTracksToArtist(tracks: List<TrackEntity>, artistName: String): Int = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext 0
        val cleanArtist = artistName.trim()
        val key = cleanArtist.lowercase()
        if (isWorkBlockedAsArtist(cleanArtist)) {
            dao.deleteArtistProfileByKey(key)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, key)
            return@withContext 0
        }
        if (dao.getArtistProfileByKey(key) == null) {
            dao.upsertArtistProfile(ArtistProfileEntity(normalizedKey = key, displayName = cleanArtist))
        }
        tracks.forEach { track ->
            val updated = track.copy(artist = cleanArtist, singer = "").withLockedManualFields(setOf(ManualLockField.ARTIST))
            dao.updateTrack(updated)
        }
        runCatching { rematchExistingCatalogsAgainstLibrary() }
        tracks.size
    }

    /**
     * Retire un morceau d'un artiste ([artistName]) de façon durable.
     * Pour une collaboration (plusieurs noms), le morceau est retiré de chaque participant listé.
     */
    suspend fun removeTrackFromArtist(track: TrackEntity, artistName: String) = withContext(Dispatchers.IO) {
        val fresh = dao.getTrackById(track.id) ?: track
        val people = CollabArtists.participants(fresh)
        val keys = CollabArtists.participants(fresh.copy(artist = artistName, featuredArtists = ""))
            .map { CollabArtists.key(it) }
            .ifEmpty { listOf(CollabArtists.key(artistName)) }
        // Groupe collab « A & B » : on retire le morceau de la collab seulement (les participants gardent leur crédit principal)
        val isCollabName = people.size >= 2 &&
            CollabArtists.collabKey(people) == CollabArtists.collabKey(CollabArtists.collabDisplayName(listOf(artistName)).split(" & "))
        val updated = if (isCollabName) {
            fresh.copy(featuredArtists = "").withLockedManualFields(setOf(ManualLockField.FEATURED))
        } else {
            detachArtists(fresh, people, keys)
        }
        dao.updateTrack(updated)
        runCatching { rematchExistingCatalogsAgainstLibrary() }
    }

    suspend fun fetchAndMatchCatalogForOwner(
        ownerType: CatalogOwnerType,
        ownerDisplayName: String
    ): List<CatalogTrackEntity> = withContext(Dispatchers.IO) {
        val cleanOwner = ownerDisplayName.trim()
        if (cleanOwner.isBlank()) return@withContext emptyList()
        val ownerKey = cleanOwner.lowercase()
        if (ownerType == CatalogOwnerType.ARTIST && isWorkBlockedAsArtist(cleanOwner)) {
            dao.deleteArtistProfileByKey(ownerKey)
            dao.deleteCatalogTracksForOwner(CatalogOwnerType.ARTIST, ownerKey)
            return@withContext emptyList()
        }
        val existing = dao.getCatalogTracksForOwnerOnce(ownerType, ownerKey)
        val fetched = catalogMatchingEngine.fetchRemoteCatalog(ownerType, cleanOwner)
        val localTracks = dao.getAllActiveTracksOnce()

        val merged = catalogMatchingEngine.mergeAndMatchCatalog(existing, fetched, localTracks)
        if (merged.isNotEmpty()) {
            dao.deleteCatalogTracksForOwner(ownerType, ownerKey)
            dao.upsertCatalogTracks(merged.map { it.copy(id = 0) })
        }
        val persisted = dao.getCatalogTracksForOwnerOnce(ownerType, ownerKey)
        promoteMatchedCatalogTracksToLibrary(persisted)
        runCatching { runAllLocalTrackersSilently(includeConsistency = false) }
        persisted
    }

    suspend fun rematchExistingCatalogsAgainstLibrary() = withContext(Dispatchers.IO) {
        val existing = dao.getAllCatalogTracksOnce()
        if (existing.isEmpty()) return@withContext
        val localTracks = dao.getAllActiveTracksOnce()
        val rematched = catalogMatchingEngine.matchCatalogWithLibrary(existing, localTracks)
        rematched.forEachIndexed { idx, updated ->
            if (updated != existing[idx]) {
                dao.updateCatalogTrack(updated)
            }
        }
        promoteMatchedCatalogTracksToLibrary(rematched)
    }

    /**
     * Promeut pleinement chaque morceau local identifié via un catalogue afin qu'il apparaisse
     * comme un morceau complet dans l'onglet Artistes / Bibliothèque (artiste, titre nettoyé, pochette, statut).
     */
    private suspend fun promoteMatchedCatalogTracksToLibrary(catalogItems: List<CatalogTrackEntity>) {
        if (catalogItems.isEmpty()) return
        val matched = catalogItems.filter {
            it.matchedTrackId != null &&
                (it.isManualMatch || it.matchScore >= catalogMatchingEngine.adaptiveMatchThresholdFor(it))
        }
        if (matched.isEmpty()) return

        val tracksById = dao.getAllActiveTracksOnce().associateBy { it.id }.toMutableMap()
        val artistsByKey = dao.getArtistProfilesOnce().associateBy { it.normalizedKey.trim().lowercase() }
        val worksByKey = dao.getAnimeProfilesOnce().associateBy { it.normalizedKey.trim().lowercase() }

        matched.forEach { cat ->
            val tid = cat.matchedTrackId ?: return@forEach
            val track = tracksById[tid] ?: return@forEach
            // Never steal a track locked or strongly owned by another artist
            if (cat.ownerType == CatalogOwnerType.ARTIST &&
                ManualLockField.ARTIST in track.lockedManualFields() &&
                track.artist.isNotBlank() &&
                !recognitionEngine.artistMatches(cat.ownerDisplayName, track.artist)
            ) {
                return@forEach
            }

            var promoted = catalogMatchingEngine.applyCatalogAssociationToTrack(
                track = track,
                catalog = cat,
                userConfirmed = cat.isManualMatch
            )

            // Inherit artwork from Artist or Work profile if track still lacks artwork
            val missingArt = promoted.artworkLocalPath.isNullOrBlank() && promoted.artworkRemoteUrl.isNullOrBlank()
            if (missingArt) {
                val ownerArtLocal: String?
                val ownerArtRemote: String?
                if (cat.ownerType == CatalogOwnerType.ARTIST) {
                    val prof = artistsByKey[cat.ownerKey.trim().lowercase()]
                    ownerArtLocal = prof?.imageLocalPath
                    ownerArtRemote = prof?.imageRemoteUrl
                } else {
                    val prof = worksByKey[cat.ownerKey.trim().lowercase()]
                    ownerArtLocal = prof?.imageLocalPath
                    ownerArtRemote = prof?.imageRemoteUrl
                }
                if (!ownerArtLocal.isNullOrBlank() || !ownerArtRemote.isNullOrBlank()) {
                    promoted = promoted.copy(
                        artworkLocalPath = promoted.artworkLocalPath ?: ownerArtLocal,
                        artworkRemoteUrl = promoted.artworkRemoteUrl ?: ownerArtRemote
                    )
                }
            }

            val comp = promoted.computeCompleteness()
            val updatedScore = maxOf(promoted.confidenceScore, comp.percent)
            val updatedStatus = when {
                promoted.confidenceStatus == ConfidenceStatus.CONFIRMED_USER -> ConfidenceStatus.CONFIRMED_USER
                comp.isComplete -> ConfidenceStatus.CONFIRMED_AUTO
                comp.completedCount >= 2 && promoted.confidenceStatus == ConfidenceStatus.UNIDENTIFIED -> ConfidenceStatus.NEEDS_REVIEW
                else -> promoted.confidenceStatus
            }
            promoted = promoted.copy(
                confidenceScore = updatedScore,
                confidenceStatus = updatedStatus
            )

            if (promoted != track) {
                dao.updateTrack(promoted)
                tracksById[tid] = promoted
                if (promoted.artist.isNotBlank()) {
                    ensureArtistProfileIfNotWork(promoted.artist)
                }
            }
        }
    }

    suspend fun linkLocalTrackToCatalogItem(catalogId: Long, trackId: Long): TrackEntity? = withContext(Dispatchers.IO) {
        val catalog = dao.getCatalogTrackById(catalogId) ?: return@withContext null
        val track = dao.getTrackById(trackId) ?: return@withContext null

        // Clear any other manual link on this same track inside this owner so mapping stays crisp
        val ownerItems = dao.getCatalogTracksForOwnerOnce(catalog.ownerType, catalog.ownerKey)
        ownerItems.forEach { item ->
            if (item.id != catalogId && item.matchedTrackId == trackId) {
                dao.updateCatalogTrack(item.copy(matchedTrackId = null, matchScore = 0, isManualMatch = false))
            }
        }

        dao.updateCatalogTrack(
            catalog.copy(
                matchedTrackId = trackId,
                matchScore = 100,
                isManualMatch = true,
                updatedAt = System.currentTimeMillis()
            )
        )

        val updatedTrack = catalogMatchingEngine.applyCatalogAssociationToTrack(track, catalog, userConfirmed = true)
        dao.updateTrack(updatedTrack)
        if (catalog.ownerType == CatalogOwnerType.ARTIST) {
            ensureArtistProfileIfNotWork(catalog.ownerDisplayName)
        } else {
            val key = catalog.ownerKey
            if (dao.getAnimeProfileByKey(key) == null) {
                val wc = when (catalog.ownerType) {
                    CatalogOwnerType.ANIME -> WorkCategory.ANIME
                    CatalogOwnerType.FILM -> WorkCategory.FILM
                    CatalogOwnerType.SERIES -> WorkCategory.SERIES
                    else -> WorkCategory.ANIME
                }
                dao.upsertAnimeProfile(
                    AnimeProfileEntity(
                        normalizedKey = key,
                        displayName = catalog.ownerDisplayName,
                        workCategory = wc,
                        mediaType = wc.singularFr
                    )
                )
            }
        }
        runCatching { rematchExistingCatalogsAgainstLibrary() }
        updatedTrack
    }

    suspend fun unlinkCatalogItem(catalogId: Long) = withContext(Dispatchers.IO) {
        val catalog = dao.getCatalogTrackById(catalogId) ?: return@withContext
        dao.updateCatalogTrack(
            catalog.copy(
                matchedTrackId = null,
                matchScore = 0,
                isManualMatch = false,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun fetchAnimeSongSuggestions(animeName: String): Set<String> =
        profileEnricher.suggestOfficialSongsForAnime(animeName)

    suspend fun exportAllToZip(destinationUri: Uri): BackupExportResult {
        val exporter = backupExporter
            ?: throw IllegalStateException("Module d'exportation non initialisé")
        return exporter.exportAllToZip(destinationUri)
    }

    suspend fun importAllFromZip(sourceUri: Uri): BackupImportResult {
        val importer = backupImporter
            ?: throw IllegalStateException("Module d'importation non initialisé")
        return importer.importAllFromZip(sourceUri)
    }

    suspend fun recordTrackPlay(trackId: Long) = withContext(Dispatchers.IO) {
        if (trackId > 0L) {
            dao.recordTrackPlay(trackId, System.currentTimeMillis())
        }
    }

    suspend fun addListeningDuration(trackId: Long, deltaMs: Long) = withContext(Dispatchers.IO) {
        if (trackId > 0L && deltaMs > 0L) {
            dao.addListeningDuration(trackId, deltaMs, System.currentTimeMillis())
        }
    }

    suspend fun resetAllListeningStats() = withContext(Dispatchers.IO) {
        dao.resetAllListeningStats()
    }

    suspend fun exportLrcSidecarOrNull(track: TrackEntity): String? = withContext(Dispatchers.IO) {
        val safUris = dao.getFolderRulesOnce()
            .filter { it.isSafTree && it.ruleType == FolderRuleType.INCLUDE }
            .map { it.pathOrUri }
        if (safUris.isEmpty()) return@withContext null
        LrcExporter.tryExportSidecarInSafTree(context, track, safUris)
    }

    suspend fun exportLyricsToUri(
        destinationUri: Uri,
        track: TrackEntity,
        format: LyricsFormat = LyricsFormat.LRC
    ): Result<String> = LrcExporter.exportToUri(context, destinationUri, track, format)

    suspend fun importSyncedLyricsForTrack(
        track: TrackEntity,
        sourceUri: Uri
    ): Result<TrackEntity> = withContext(Dispatchers.IO) {
        val importedLrc = LrcExporter.importFromUri(context, sourceUri)
        if (importedLrc.isFailure) {
            return@withContext Result.failure(
                importedLrc.exceptionOrNull()
                    ?: IllegalArgumentException("Paroles non synchronisées refusées")
            )
        }
        val normalizedLrc = importedLrc.getOrThrow()
        if (!SyncedLyricsCodec.hasValidSyncedTimecodes(normalizedLrc)) {
            return@withContext Result.failure(
                IllegalArgumentException("Paroles refusées : aucune synchronisation temporelle valide.")
            )
        }
        val base = track.copy(
            syncedLyricsLrc = normalizedLrc,
            plainLyrics = null,
            lyricsSource = "Importé",
            identificationExplanation = ""
        )
        val comp = base.computeCompleteness()
        val updated = base.copy(
            confidenceScore = if (comp.isComplete) 100 else maxOf(base.confidenceScore, comp.percent),
            confidenceStatus = if (comp.isComplete) ConfidenceStatus.CONFIRMED_USER else base.confidenceStatus
        )
        dao.updateTrack(updated)
        Result.success(updated)
    }

    suspend fun saveSyncedLyricsLines(
        track: TrackEntity,
        lines: List<com.example.domain.model.LrcLine>
    ): TrackEntity = withContext(Dispatchers.IO) {
        val sorted = lines
            .filter { it.text.isNotBlank() }
            .sortedBy { it.timestampMs.coerceAtLeast(0L) }
        val newLrc = if (sorted.isEmpty()) null else SyncedLyricsCodec.toCanonicalLrc(sorted)
        val base = track.copy(
            syncedLyricsLrc = newLrc,
            lyricsSource = if (newLrc != null) "Modifié" else null
        )
        val comp = base.computeCompleteness()
        val updated = base.copy(
            confidenceScore = if (comp.isComplete) 100 else comp.percent,
            confidenceStatus = if (comp.isComplete) ConfidenceStatus.CONFIRMED_USER else base.confidenceStatus
        )
        dao.updateTrack(updated)
        updated
    }

    suspend fun updateTrackLyricLine(
        track: TrackEntity,
        lineIndex: Int,
        newText: String,
        newTimestampMs: Long
    ): TrackEntity? = withContext(Dispatchers.IO) {
        val currentLines = SyncedLyricsCodec.parse(track.syncedLyricsLrc)
        if (lineIndex !in currentLines.indices) return@withContext null
        val cleanedText = newText.trim()
        val updatedLines = currentLines.toMutableList()
        if (cleanedText.isBlank()) {
            updatedLines.removeAt(lineIndex)
        } else {
            val safeTs = newTimestampMs.coerceAtLeast(0L)
            val original = updatedLines[lineIndex]
            val delta = safeTs - original.timestampMs
            val adjustedWords = if (original.hasNativeWordTimings && original.words.isNotEmpty() && cleanedText == original.text) {
                original.words.map { w ->
                    w.copy(
                        startMs = (w.startMs + delta).coerceAtLeast(0L),
                        endMs = (w.endMs + delta).coerceAtLeast((w.startMs + delta).coerceAtLeast(0L) + 60L)
                    )
                }
            } else {
                emptyList()
            }
            updatedLines[lineIndex] = original.copy(
                timestampMs = safeTs,
                endTimestampMs = original.endTimestampMs?.let { (it + delta).coerceAtLeast(safeTs + 120L) },
                text = cleanedText,
                words = adjustedWords,
                hasNativeWordTimings = adjustedWords.isNotEmpty()
            )
            // Le décalage se répercute sur toutes les lignes suivantes de la chanson
            val shifted = SyncedLyricsCodec.shiftLinesAfter(updatedLines, lineIndex, delta)
            return@withContext saveSyncedLyricsLines(track, shifted)
        }
        saveSyncedLyricsLines(track, updatedLines)
    }

    suspend fun deleteTrackLyricLine(
        track: TrackEntity,
        lineIndex: Int
    ): TrackEntity? = withContext(Dispatchers.IO) {
        val currentLines = SyncedLyricsCodec.parse(track.syncedLyricsLrc)
        if (lineIndex !in currentLines.indices) return@withContext null
        val updatedLines = currentLines.toMutableList().apply { removeAt(lineIndex) }
        saveSyncedLyricsLines(track, updatedLines)
    }
}
