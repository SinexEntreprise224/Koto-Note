package com.example.worker

import android.content.Context
import android.net.Uri
import com.example.data.KotoNoteRepository
import com.example.data.duplicates.DuplicateAnalyzer
import com.example.data.local.AnalysisLogEntity
import com.example.data.local.KotoNoteDao
import com.example.data.local.MaintenanceCheckpointEntity
import com.example.data.local.computeCompleteness
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.DuplicateCategory
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.MaintenancePhase
import com.example.domain.model.MaintenanceStatusSnapshot
import com.example.domain.model.MetadataWriteStatus
import com.example.domain.model.ProbableEntityDuplicate
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
data class CachedDuplicateGroupDto(
    val id: String,
    val categoryName: String,
    val title: String,
    val subtitle: String,
    val trackIds: List<Long>
)

@Serializable
data class CachedProbableDuplicateDto(
    val pairKey: String,
    val entityKind: String,
    val leftName: String,
    val rightName: String,
    val similarityPercent: Int,
    val reasons: List<String> = emptyList(),
    val leftTrackCount: Int = 0,
    val rightTrackCount: Int = 0
)

data class MaintenanceCycleOutcome(
    val completed: Boolean,
    val suspended: Boolean,
    val stoppedReason: String?,
    val processedItems: Int,
    val lastPhase: MaintenancePhase,
    val hasRemainingWork: Boolean = false
)

private class MaintenanceSuspendedException(val reason: String) : CancellationException(reason)

/**
 * Coordinates heavy automatic background maintenance inside the configured nocturnal window
 * with strict foreground preemption, checkpoint persistence, and small resumable batches.
 */
class MaintenanceCoordinator(
    private val context: Context,
    private val dao: KotoNoteDao,
    private val repository: KotoNoteRepository,
    private val lifecycleMonitor: AppLifecycleMonitor,
    val guard: DeviceMaintenanceGuard
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runMutex = Mutex()
    private val suspendRequested = AtomicBoolean(false)

    @Volatile
    private var activeRunJob: Job? = null

    private val jsonCodec = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow(MaintenanceStatusSnapshot())
    val status: StateFlow<MaintenanceStatusSnapshot> = _status.asStateFlow()

    init {
        lifecycleMonitor.registerOnEnterForeground {
            suspendImmediatelyForForeground()
        }
        lifecycleMonitor.registerOnEnterBackground {
            scope.launch {
                val cfg = runCatching { repository.sleepDataStore.getCurrent() }.getOrNull() ?: return@launch
                SleepScanScheduler.applySchedule(context, cfg)
                refreshStatusSnapshot()
            }
        }
    }

    suspend fun refreshStatusSnapshot(): MaintenanceStatusSnapshot {
        val cp = runCatching { dao.getMaintenanceCheckpointOnce() }.getOrNull()
        val cfg = runCatching { repository.sleepDataStore.getCurrent() }.getOrNull()
        val eval = cfg?.let { guard.evaluate(it, requireNetworkForStep = false) }
        val phase = cp?.activePhase?.let { runCatching { MaintenancePhase.valueOf(it) }.getOrNull() }
            ?: MaintenancePhase.IDLE
        val snapshot = MaintenanceStatusSnapshot(
            activePhase = phase,
            isRunning = activeRunJob?.isActive == true,
            isSuspendedForForeground = lifecycleMonitor.isForegroundNow(),
            phaseCursor = cp?.phaseCursor ?: 0L,
            totalItemsInPhase = cp?.totalItemsInPhase ?: 0,
            processedInRun = cp?.processedInRun ?: 0,
            lastStatusMessage = cp?.statusMessage ?: cfg?.lastRunSummary ?: "Aucune maintenance exécutée",
            deviceReady = eval?.canRun == true,
            blockReason = eval?.blockReason,
            lastUpdatedAt = cp?.lastUpdatedAt ?: 0L,
            lastCompletedAt = cp?.lastCompletedAt ?: 0L
        )
        _status.value = snapshot
        return snapshot
    }

    /**
     * Immediately interrupts any active heavy automatic maintenance when the user opens KotoNote.
     * Progress has already been persisted per small batch, and active Job cancellation finishes cleanly.
     */
    fun suspendImmediatelyForForeground() {
        suspendRequested.set(true)
        activeRunJob?.cancel(MaintenanceSuspendedException("Application ouverte au premier plan"))
        SleepScanScheduler.cancelActiveWorkOnly(context)
        scope.launch(NonCancellable) {
            val currentCp = runCatching { dao.getMaintenanceCheckpointOnce() }.getOrNull()
                ?: MaintenanceCheckpointEntity()
            val updatedCp = currentCp.copy(
                statusMessage = "Suspendue pour priorité à l'interface",
                lastUpdatedAt = System.currentTimeMillis()
            )
            runCatching { dao.upsertMaintenanceCheckpoint(updatedCp) }
            refreshStatusSnapshot()
        }
    }

    fun observeCachedDuplicateGroups(): Flow<List<DuplicateGroup>> =
        dao.observeMaintenanceCheckpoint().map { cp ->
            val rawJson = cp?.cachedDuplicatesJson.orEmpty()
            if (rawJson.isBlank()) return@map emptyList()
            val dtos = runCatching { jsonCodec.decodeFromString<List<CachedDuplicateGroupDto>>(rawJson) }
                .getOrNull().orEmpty()
            if (dtos.isEmpty()) return@map emptyList()
            val tracksById = dao.getAllActiveTracksOnce().associateBy { it.id }
            dtos.mapNotNull { dto ->
                val cat = runCatching { DuplicateCategory.valueOf(dto.categoryName) }.getOrNull()
                    ?: return@mapNotNull null
                val tracks = dto.trackIds.mapNotNull { tracksById[it] }
                if (tracks.size < 2) null else DuplicateGroup(
                    id = dto.id,
                    category = cat,
                    title = dto.title,
                    subtitle = dto.subtitle,
                    tracks = tracks
                )
            }
        }

    suspend fun saveCachedDuplicateGroups(groups: List<DuplicateGroup>) {
        val dtos = groups.map { g ->
            CachedDuplicateGroupDto(
                id = g.id,
                categoryName = g.category.name,
                title = g.title,
                subtitle = g.subtitle,
                trackIds = g.tracks.map { it.id }
            )
        }
        val encoded = runCatching { jsonCodec.encodeToString(dtos) }.getOrDefault("[]")
        val existing = dao.getMaintenanceCheckpointOnce() ?: MaintenanceCheckpointEntity()
        dao.upsertMaintenanceCheckpoint(
            existing.copy(
                cachedDuplicatesJson = encoded,
                lastUpdatedAt = System.currentTimeMillis()
            )
        )
    }

    fun observeCachedProbableDuplicates(): Flow<List<ProbableEntityDuplicate>> =
        dao.observeMaintenanceCheckpoint().map { cp ->
            val rawJson = cp?.cachedProbableDuplicatesJson.orEmpty()
            if (rawJson.isBlank()) return@map emptyList()
            val dtos = runCatching { jsonCodec.decodeFromString<List<CachedProbableDuplicateDto>>(rawJson) }
                .getOrNull().orEmpty()
            dtos.map { dto ->
                ProbableEntityDuplicate(
                    pairKey = dto.pairKey,
                    entityKind = dto.entityKind,
                    leftName = dto.leftName,
                    rightName = dto.rightName,
                    similarityPercent = dto.similarityPercent,
                    reasons = dto.reasons,
                    leftTrackCount = dto.leftTrackCount,
                    rightTrackCount = dto.rightTrackCount
                )
            }
        }

    suspend fun saveCachedProbableDuplicates(list: List<ProbableEntityDuplicate>) {
        val dtos = list.map { item ->
            CachedProbableDuplicateDto(
                pairKey = item.pairKey,
                entityKind = item.entityKind,
                leftName = item.leftName,
                rightName = item.rightName,
                similarityPercent = item.similarityPercent,
                reasons = item.reasons,
                leftTrackCount = item.leftTrackCount,
                rightTrackCount = item.rightTrackCount
            )
        }
        val encoded = runCatching { jsonCodec.encodeToString(dtos) }.getOrDefault("[]")
        val existing = dao.getMaintenanceCheckpointOnce() ?: MaintenanceCheckpointEntity()
        dao.upsertMaintenanceCheckpoint(
            existing.copy(
                cachedProbableDuplicatesJson = encoded,
                lastUpdatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeCachedProbableDuplicatePair(pairKey: String) {
        val existing = dao.getMaintenanceCheckpointOnce() ?: return
        val rawJson = existing.cachedProbableDuplicatesJson
        if (rawJson.isBlank()) return
        val dtos = runCatching { jsonCodec.decodeFromString<List<CachedProbableDuplicateDto>>(rawJson) }
            .getOrNull().orEmpty()
        val filtered = dtos.filterNot { it.pairKey == pairKey }
        val encoded = runCatching { jsonCodec.encodeToString(filtered) }.getOrDefault("[]")
        dao.upsertMaintenanceCheckpoint(
            existing.copy(
                cachedProbableDuplicatesJson = encoded,
                lastUpdatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun runMaintenanceCycle(
        trigger: String = "MAINTENANCE_NOCTURNE"
    ): MaintenanceCycleOutcome = withContext(Dispatchers.IO) {
        runMutex.withLock {
            suspendRequested.set(false)
            val callerJob = coroutineContext[Job]
            val cycleJob = Job(callerJob)
            activeRunJob = cycleJob

            val config = repository.sleepDataStore.getCurrent()
            val initialCheck = guard.evaluate(config, requireNetworkForStep = false)
            if (!initialCheck.canRun) {
                refreshStatusSnapshot()
                return@withLock MaintenanceCycleOutcome(
                    completed = false,
                    suspended = true,
                    stoppedReason = initialCheck.blockReason,
                    processedItems = 0,
                    lastPhase = MaintenancePhase.IDLE
                )
            }

            val loaded = dao.getMaintenanceCheckpointOnce() ?: MaintenanceCheckpointEntity()
            var phase = runCatching { MaintenancePhase.valueOf(loaded.activePhase) }
                .getOrDefault(MaintenancePhase.IDLE)
            if (phase == MaintenancePhase.IDLE || phase == MaintenancePhase.COMPLETED) {
                phase = MaintenancePhase.SCAN_INCREMENTAL
            }

            var cursor = loaded.phaseCursor
            var processed = loaded.processedInRun
            val cycleId = if (loaded.cycleId > 0L && loaded.activePhase != MaintenancePhase.COMPLETED.name) {
                loaded.cycleId
            } else {
                System.currentTimeMillis()
            }
            var cachedDupJson = loaded.cachedDuplicatesJson
            var cachedProbableDupJson = loaded.cachedProbableDuplicatesJson

            suspend fun persistCheckpoint(
                p: MaintenancePhase,
                cur: Long,
                total: Int,
                proc: Int,
                msg: String,
                dupJson: String = cachedDupJson,
                probDupJson: String = cachedProbableDupJson,
                completedAt: Long = loaded.lastCompletedAt
            ) = withContext(NonCancellable) {
                dao.upsertMaintenanceCheckpoint(
                    MaintenanceCheckpointEntity(
                        id = 1L,
                        activePhase = p.name,
                        phaseCursor = cur,
                        totalItemsInPhase = total,
                        processedInRun = proc,
                        cycleId = cycleId,
                        statusMessage = msg,
                        cachedDuplicatesJson = dupJson,
                        cachedProbableDuplicatesJson = probDupJson,
                        lastUpdatedAt = System.currentTimeMillis(),
                        lastCompletedAt = completedAt
                    )
                )
                _status.value = MaintenanceStatusSnapshot(
                    activePhase = p,
                    isRunning = activeRunJob?.isActive == true && !suspendRequested.get(),
                    isSuspendedForForeground = lifecycleMonitor.isForegroundNow(),
                    phaseCursor = cur,
                    totalItemsInPhase = total,
                    processedInRun = proc,
                    lastStatusMessage = msg,
                    deviceReady = true,
                    blockReason = null,
                    lastUpdatedAt = System.currentTimeMillis(),
                    lastCompletedAt = completedAt
                )
            }

            fun ensureAllowed(needNetwork: Boolean = false) {
                if (suspendRequested.get() || lifecycleMonitor.isForegroundNow()) {
                    throw MaintenanceSuspendedException("Suspendue : retour utilisateur au premier plan")
                }
                val eval = guard.evaluate(config, requireNetworkForStep = needNetwork)
                if (!eval.canRun) {
                    throw MaintenanceSuspendedException(eval.blockReason ?: "Conditions appareil non réunies")
                }
            }

            try {
                withContext(cycleJob) {
                // Phase 1: Incremental Scan
                if (phase == MaintenancePhase.SCAN_INCREMENTAL) {
                    ensureAllowed(needNetwork = false)
                    persistCheckpoint(phase, 0L, 1, processed, "Scan incrémental des fichiers audio…")
                    val summary = repository.scanner.scanIncremental()
                    processed += summary.newlyAddedCount + summary.updatedCount
                    dao.insertAnalysisLog(
                        AnalysisLogEntity(
                            triggerType = trigger,
                            scannedCount = summary.scannedCount,
                            newlyAddedCount = summary.newlyAddedCount,
                            updatedCount = summary.updatedCount,
                            identifiedCount = 0,
                            summary = "Maintenance nocturne : ${summary.scannedCount} vérifié(s), ${summary.newlyAddedCount} nouveau(x)"
                        )
                    )
                    phase = MaintenancePhase.DUPLICATES_AND_FINGERPRINTS
                    cursor = 0L
                    persistCheckpoint(phase, cursor, 0, processed, "Préparation de l'analyse des doublons…")
                }

                // Phase 2: Full SHA-256 on same-size groups + Duplicate cache
                if (phase == MaintenancePhase.DUPLICATES_AND_FINGERPRINTS) {
                    ensureAllowed(needNetwork = false)
                    val activeTracks = dao.getAllActiveTracksOnce().sortedBy { it.id }
                    val sameSizeCandidates = activeTracks
                        .filter { it.sizeBytes > 0L && it.fullHash.isBlank() && it.id > cursor }
                        .groupBy { it.sizeBytes }
                        .values
                        .filter { it.size > 1 }
                        .flatten()
                        .sortedBy { it.id }

                    for ((idx, track) in sameSizeCandidates.withIndex()) {
                        ensureAllowed(needNetwork = false)
                        val hash = repository.scanner.computeFullSha256(Uri.parse(track.contentUri))
                        if (!hash.isNullOrBlank()) {
                            dao.updateTrack(track.copy(fullHash = hash))
                        }
                        cursor = track.id
                        processed++
                        if ((idx + 1) % 5 == 0 || idx == sameSizeCandidates.lastIndex) {
                            persistCheckpoint(
                                phase,
                                cursor,
                                sameSizeCandidates.size,
                                processed,
                                "Empreintes binaires (${idx + 1}/${sameSizeCandidates.size})…"
                            )
                        }
                        delay(40L)
                    }

                    ensureAllowed(needNetwork = false)
                    val refreshed = dao.getAllActiveTracksOnce()
                    val groups = DuplicateAnalyzer.analyze(refreshed) { uriStr ->
                        ensureAllowed(needNetwork = false)
                        repository.scanner.computeFullSha256(Uri.parse(uriStr))
                    }
                    val dtos = groups.map { g ->
                        CachedDuplicateGroupDto(
                            id = g.id,
                            categoryName = g.category.name,
                            title = g.title,
                            subtitle = g.subtitle,
                            trackIds = g.tracks.map { it.id }
                        )
                    }
                    cachedDupJson = runCatching { jsonCodec.encodeToString(dtos) }.getOrDefault("[]")
                    val probableList = runCatching { repository.computeProbableEntityDuplicatesOnce() }
                        .getOrDefault(emptyList())
                    val probableDtos = probableList.map { item ->
                        CachedProbableDuplicateDto(
                            pairKey = item.pairKey,
                            entityKind = item.entityKind,
                            leftName = item.leftName,
                            rightName = item.rightName,
                            similarityPercent = item.similarityPercent,
                            reasons = item.reasons,
                            leftTrackCount = item.leftTrackCount,
                            rightTrackCount = item.rightTrackCount
                        )
                    }
                    cachedProbableDupJson = runCatching { jsonCodec.encodeToString(probableDtos) }.getOrDefault("[]")
                    phase = MaintenancePhase.TRACK_RECOGNITION_AND_LYRICS
                    cursor = 0L
                    persistCheckpoint(
                        phase,
                        cursor,
                        0,
                        processed,
                        "Cache doublons actualisé (${groups.size} groupe(s))",
                        dupJson = cachedDupJson,
                        probDupJson = cachedProbableDupJson
                    )
                }

                // Phase 3: Track Recognition + Synced Lyrics + Artwork Caching (resumable by track.id)
                if (phase == MaintenancePhase.TRACK_RECOGNITION_AND_LYRICS) {
                    val networkEval = guard.evaluate(config, requireNetworkForStep = true)
                    if (networkEval.canRun) {
                        val candidates = dao.getAllActiveTracksOnce()
                            .filter { it.id > cursor && (!it.computeCompleteness().isComplete || it.lastAnalyzedAt == 0L) }
                            .sortedBy { it.id }
                            .take(25)

                        for ((idx, track) in candidates.withIndex()) {
                            ensureAllowed(needNetwork = true)
                            val updated = repository.recognitionEngine.identifyTrack(
                                track = track,
                                modeOverride = if (track.modeValidated) track.recognitionMode else null
                            )
                            dao.updateTrack(updated)
                            cursor = track.id
                            processed++
                            if ((idx + 1) % 3 == 0 || idx == candidates.lastIndex) {
                                persistCheckpoint(
                                    phase,
                                    cursor,
                                    candidates.size,
                                    processed,
                                    "Identification V3 & paroles (${idx + 1}/${candidates.size})…"
                                )
                            }
                            delay(350L)
                        }
                    }
                    phase = MaintenancePhase.CATALOG_SYNC_AND_MATCH
                    cursor = 0L
                    persistCheckpoint(phase, cursor, 0, processed, "Synchronisation des catalogues…")
                }

                // Phase 4: Catalog Sync (Artists, Anime OP/ED/OST/Insert, Film/Series OST) & Matching
                if (phase == MaintenancePhase.CATALOG_SYNC_AND_MATCH) {
                    val networkEval = guard.evaluate(config, requireNetworkForStep = true)
                    if (networkEval.canRun) {
                        ensureAllowed(needNetwork = true)
                        repository.syncMissingProfilesFromTracks()
                        runCatching { repository.runSilentAnimeAsArtistCleanup() }
                        val staleCutoffMs = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
                        val allCatalogs = dao.getAllCatalogTracksOnce()
                        val latestByOwner = allCatalogs.groupBy { "${it.ownerType.name}|${it.ownerKey}" }
                            .mapValues { (_, list) -> list.maxOfOrNull { it.updatedAt } ?: 0L }

                        val owners = buildList {
                            dao.getArtistProfilesOnce().forEach { a ->
                                add(CatalogOwnerType.ARTIST to a.displayName)
                            }
                            dao.getAnimeProfilesOnce().forEach { w ->
                                val oType = when (w.workCategory) {
                                    WorkCategory.ANIME -> CatalogOwnerType.ANIME
                                    WorkCategory.FILM -> CatalogOwnerType.FILM
                                    WorkCategory.SERIES -> CatalogOwnerType.SERIES
                                }
                                add(oType to w.displayName)
                            }
                        }.filter { (oType, name) ->
                            val lastSync = latestByOwner["${oType.name}|${name.trim().lowercase()}"] ?: 0L
                            lastSync < staleCutoffMs
                        }.sortedBy { "${it.first.name}|${it.second.lowercase()}" }

                        val startIdx = cursor.toInt().coerceIn(0, owners.size)
                        val slice = owners.drop(startIdx).take(12)
                        for ((offset, ownerPair) in slice.withIndex()) {
                            ensureAllowed(needNetwork = true)
                            runCatching {
                                repository.fetchAndMatchCatalogForOwner(ownerPair.first, ownerPair.second)
                            }
                            cursor = (startIdx + offset + 1).toLong()
                            processed++
                            persistCheckpoint(
                                phase,
                                cursor,
                                owners.size,
                                processed,
                                "Catalogue ${ownerPair.second} ($cursor/${owners.size})…"
                            )
                            delay(400L)
                        }
                    }
                    ensureAllowed(needNetwork = false)
                    repository.rematchExistingCatalogsAgainstLibrary()
                    phase = MaintenancePhase.PROFILE_ENRICHMENT
                    cursor = 0L
                    persistCheckpoint(phase, cursor, 0, processed, "Enrichissement des fiches…")
                }

                // Phase 5: Profile Art Enrichment
                if (phase == MaintenancePhase.PROFILE_ENRICHMENT) {
                    val networkEval = guard.evaluate(config, requireNetworkForStep = true)
                    if (networkEval.canRun) {
                        val incompleteWorks = dao.getAnimeProfilesOnce()
                            .filter { !it.computeCompleteness().isComplete }
                            .sortedBy { it.id }
                        val incompleteArtists = dao.getArtistProfilesOnce()
                            .filter { !it.computeCompleteness().isComplete }
                            .sortedBy { it.id }
                        val workSlice = incompleteWorks.take(10)
                        for ((idx, work) in workSlice.withIndex()) {
                            ensureAllowed(needNetwork = true)
                            runCatching {
                                repository.enrichSingleWorkProfile(work.displayName, work.workCategory)
                            }
                            processed++
                            cursor = work.id
                            persistCheckpoint(
                                phase,
                                cursor,
                                workSlice.size + incompleteArtists.size,
                                processed,
                                "Illustration œuvre ${idx + 1}/${workSlice.size}…"
                            )
                            delay(350L)
                        }
                        val artistSlice = incompleteArtists.take(10)
                        for ((idx, artist) in artistSlice.withIndex()) {
                            ensureAllowed(needNetwork = true)
                            runCatching {
                                repository.enrichSingleArtistProfile(artist.displayName)
                            }
                            processed++
                            cursor = artist.id
                            persistCheckpoint(
                                phase,
                                cursor,
                                workSlice.size + artistSlice.size,
                                processed,
                                "Illustration artiste ${idx + 1}/${artistSlice.size}…"
                            )
                            delay(350L)
                        }
                    }
                    phase = MaintenancePhase.CONSISTENCY_STATS_AND_TAGS
                    cursor = 0L
                    persistCheckpoint(phase, cursor, 0, processed, "Cohérence & écriture ID3…")
                }

                // Phase 6: Consistency, Cache Pruning & Batch ID3 Tag Writing
                if (phase == MaintenancePhase.CONSISTENCY_STATS_AND_TAGS) {
                    ensureAllowed(needNetwork = false)
                    val activeTracks = dao.getAllActiveTracksOnce().sortedBy { it.id }
                    val validTrackIds = activeTracks.map { it.id }.toSet()

                    // Prune stale non-existent cached artwork paths on tracks
                    activeTracks.forEach { t ->
                        ensureAllowed(needNetwork = false)
                        val artPath = t.artworkLocalPath
                        if (!artPath.isNullOrBlank() && !File(artPath).exists()) {
                            dao.updateTrack(t.copy(artworkLocalPath = null))
                        }
                    }

                    // Clear dangling catalog matchedTrackIds pointing to deleted tracks
                    dao.getAllCatalogTracksOnce().forEach { cat ->
                        val tid = cat.matchedTrackId
                        if (tid != null && tid !in validTrackIds) {
                            dao.updateCatalogTrack(cat.copy(matchedTrackId = null, matchScore = 0, isManualMatch = false))
                        }
                    }

                    // Silent offscreen trackers: anime-as-artist removal, cross-artist conflicts, local consistency audit
                    runCatching { repository.runAllLocalTrackersSilently(includeConsistency = true) }

                    // Batch write tags only when autoWriteTags is enabled and not already written
                    if (config.autoWriteTags) {
                        val toWrite = activeTracks.filter {
                            it.id > cursor &&
                                it.metadataWriteStatus == MetadataWriteStatus.NOT_WRITTEN &&
                                (it.confidenceStatus == ConfidenceStatus.CONFIRMED_AUTO ||
                                    it.confidenceStatus == ConfidenceStatus.CONFIRMED_USER) &&
                                it.computeCompleteness().completedCount >= 3
                        }.take(15)

                        for ((idx, track) in toWrite.withIndex()) {
                            ensureAllowed(needNetwork = false)
                            val writeRes = repository.metadataEngine.writeTrackMetadata(track)
                            dao.updateTrack(
                                track.copy(
                                    metadataWriteStatus = writeRes.status,
                                    metadataWriteDetail = writeRes.detail
                                )
                            )
                            cursor = track.id
                            processed++
                            if ((idx + 1) % 3 == 0 || idx == toWrite.lastIndex) {
                                persistCheckpoint(
                                    phase,
                                    cursor,
                                    toWrite.size,
                                    processed,
                                    "Écriture ID3 (${idx + 1}/${toWrite.size})…"
                                )
                            }
                            delay(50L)
                        }
                    }

                    val completedNow = System.currentTimeMillis()
                    val summaryMsg = "Maintenance nocturne terminée ($processed opération(s))"
                    repository.sleepDataStore.recordSleepRun(summaryMsg)
                    persistCheckpoint(
                        MaintenancePhase.COMPLETED,
                        0L,
                        0,
                        processed,
                        summaryMsg,
                        completedAt = completedNow
                    )
                }

                }
                cycleJob.complete()
                val canDoNetworkBatch = guard.evaluate(config, requireNetworkForStep = true).canRun
                val hasMoreWork = if (canDoNetworkBatch && processed > 0) {
                    val remainingIncompleteTracks = dao.getAllActiveTracksOnce()
                        .any { !it.computeCompleteness().isComplete || it.lastAnalyzedAt == 0L }
                    remainingIncompleteTracks
                } else false
                MaintenanceCycleOutcome(
                    completed = true,
                    suspended = false,
                    stoppedReason = null,
                    processedItems = processed,
                    lastPhase = MaintenancePhase.COMPLETED,
                    hasRemainingWork = hasMoreWork
                )
            } catch (suspended: MaintenanceSuspendedException) {
                val msg = suspended.reason
                persistCheckpoint(phase, cursor, 0, processed, msg)
                MaintenanceCycleOutcome(
                    completed = false,
                    suspended = true,
                    stoppedReason = msg,
                    processedItems = processed,
                    lastPhase = phase
                )
            } catch (ce: CancellationException) {
                if (callerJob?.isActive == false && !suspendRequested.get()) {
                    throw ce
                }
                val msg = "Suspendue pour utilisation prioritaire"
                persistCheckpoint(phase, cursor, 0, processed, msg)
                MaintenanceCycleOutcome(
                    completed = false,
                    suspended = true,
                    stoppedReason = msg,
                    processedItems = processed,
                    lastPhase = phase
                )
            } finally {
                cycleJob.cancel()
                if (activeRunJob === cycleJob) {
                    activeRunJob = null
                }
                scope.launch { refreshStatusSnapshot() }
            }
        }
    }
}
