package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.RecognitionMode
import kotlinx.coroutines.flow.Flow

data class PlaylistTrackCount(
    val playlistId: Long,
    val trackCount: Int
)

@Dao
interface KotoNoteDao {

    // Tracks
    @Query("SELECT * FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0 ORDER BY title COLLATE NOCASE ASC")
    fun observeActiveTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0 ORDER BY addedAt DESC LIMIT 12")
    fun observeRecentTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0")
    suspend fun getAllActiveTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksIncludingHiddenOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun getTrackById(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE contentUri = :uri LIMIT 1")
    suspend fun getTrackByUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE partialHash = :hash AND isHiddenFromLibrary = 0 LIMIT 1")
    suspend fun findByPartialHash(hash: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0 AND confidenceStatus IN (:statuses) ORDER BY confidenceScore DESC, title ASC")
    fun observeTracksByConfidence(statuses: List<ConfidenceStatus>): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0 AND recognitionMode = :mode AND confidenceStatus IN ('CONFIRMED_AUTO', 'CONFIRMED_USER', 'NEEDS_REVIEW')")
    fun observeTracksForMode(mode: RecognitionMode): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Update
    suspend fun updateTracks(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET isHiddenFromLibrary = 1 WHERE id = :trackId")
    suspend fun hideTrackFromLibrary(trackId: Long)

    @Query("UPDATE tracks SET isHiddenFromLibrary = 0 WHERE id = :trackId")
    suspend fun restoreTrackToLibrary(trackId: Long)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackRecord(trackId: Long)

    @Query("UPDATE tracks SET fileMissing = 1 WHERE id IN (:ids)")
    suspend fun markTracksMissing(ids: List<Long>)

    // Listening Statistics
    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :trackId")
    suspend fun recordTrackPlay(trackId: Long, playedAt: Long)

    @Query("UPDATE tracks SET totalListeningMs = totalListeningMs + :deltaMs, lastPlayedAt = CASE WHEN :playedAt > lastPlayedAt THEN :playedAt ELSE lastPlayedAt END WHERE id = :trackId")
    suspend fun addListeningDuration(trackId: Long, deltaMs: Long, playedAt: Long)

    @Query("UPDATE tracks SET playCount = 0, lastPlayedAt = 0, totalListeningMs = 0")
    suspend fun resetAllListeningStats()

    // Folder Rules
    @Query("SELECT * FROM folder_rules ORDER BY isSystemDefault DESC, createdAt DESC")
    fun observeFolderRules(): Flow<List<FolderRuleEntity>>

    @Query("SELECT * FROM folder_rules")
    suspend fun getFolderRulesOnce(): List<FolderRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolderRule(rule: FolderRuleEntity): Long

    @Query("DELETE FROM folder_rules WHERE id = :ruleId")
    suspend fun deleteFolderRule(ruleId: Long)

    // Personal Playlists
    @Query("SELECT * FROM personal_playlists ORDER BY createdAt DESC")
    fun observePersonalPlaylists(): Flow<List<PersonalPlaylistEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId
        WHERE ref.playlistId = :playlistId AND t.isHiddenFromLibrary = 0 AND t.fileMissing = 0
        ORDER BY ref.position ASC
        """
    )
    fun observeTracksInPersonalPlaylist(playlistId: Long): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId
        WHERE ref.playlistId = :playlistId AND t.isHiddenFromLibrary = 0 AND t.fileMissing = 0
        ORDER BY ref.position ASC
        """
    )
    suspend fun getTracksInPersonalPlaylistOnce(playlistId: Long): List<TrackEntity>

    @Query(
        """
        SELECT ref.playlistId AS playlistId, COUNT(t.id) AS trackCount
        FROM playlist_track_cross_ref ref
        INNER JOIN tracks t ON t.id = ref.trackId
        WHERE t.isHiddenFromLibrary = 0 AND t.fileMissing = 0
        GROUP BY ref.playlistId
        """
    )
    fun observePersonalPlaylistTrackCounts(): Flow<List<PlaylistTrackCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersonalPlaylist(playlist: PersonalPlaylistEntity): Long

    @Update
    suspend fun updatePersonalPlaylist(playlist: PersonalPlaylistEntity)

    @Query("SELECT * FROM personal_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPersonalPlaylistById(playlistId: Long): PersonalPlaylistEntity?

    @Query("UPDATE personal_playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePersonalPlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM personal_playlists WHERE id = :playlistId")
    suspend fun deletePersonalPlaylist(playlistId: Long)

    @Transaction
    suspend fun deletePersonalPlaylists(ids: List<Long>) {
        ids.forEach { deletePersonalPlaylist(it) }
    }

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrackRef(ref: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPersonalPlaylist(playlistId: Long, trackId: Long)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun clearPersonalPlaylistRefs(playlistId: Long)

    @Transaction
    suspend fun reorderPersonalPlaylist(playlistId: Long, orderedTrackIds: List<Long>) {
        clearPersonalPlaylistRefs(playlistId)
        orderedTrackIds.forEachIndexed { index, trackId ->
            upsertPlaylistTrackRef(PlaylistTrackCrossRef(playlistId, trackId, index))
        }
    }

    // Up-Next Queue
    @Transaction
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    fun observeQueue(): Flow<List<QueueItemWithTrack>>

    @Transaction
    @Query("SELECT * FROM queue_items ORDER BY position ASC")
    suspend fun getQueueOnce(): List<QueueItemWithTrack>

    @Query("SELECT COALESCE(MAX(position), -1) FROM queue_items")
    suspend fun getMaxQueuePosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItem(item: QueueItemEntity): Long

    @Query("DELETE FROM queue_items WHERE queueId = :queueId")
    suspend fun deleteQueueItem(queueId: Long)

    @Query("DELETE FROM queue_items")
    suspend fun clearQueue()

    @Transaction
    suspend fun replaceQueue(trackIds: List<Long>) {
        clearQueue()
        trackIds.forEachIndexed { index, trackId ->
            insertQueueItem(QueueItemEntity(trackId = trackId, position = index))
        }
    }

    @Transaction
    suspend fun reorderQueue(orderedItems: List<QueueItemEntity>) {
        clearQueue()
        orderedItems.forEachIndexed { index, item ->
            insertQueueItem(QueueItemEntity(trackId = item.trackId, position = index))
        }
    }

    // Analysis Logs
    @Query("SELECT * FROM analysis_logs ORDER BY timestamp DESC LIMIT 20")
    fun observeAnalysisLogs(): Flow<List<AnalysisLogEntity>>

    @Insert
    suspend fun insertAnalysisLog(log: AnalysisLogEntity)

    // Anime Profiles
    @Query("SELECT * FROM anime_profiles ORDER BY displayName COLLATE NOCASE ASC")
    fun observeAnimeProfiles(): Flow<List<AnimeProfileEntity>>

    @Query("SELECT * FROM anime_profiles")
    suspend fun getAnimeProfilesOnce(): List<AnimeProfileEntity>

    @Query("SELECT * FROM anime_profiles WHERE normalizedKey = :key LIMIT 1")
    suspend fun getAnimeProfileByKey(key: String): AnimeProfileEntity?

    @Query("SELECT * FROM anime_profiles WHERE id = :id LIMIT 1")
    suspend fun getAnimeProfileById(id: Long): AnimeProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnimeProfile(profile: AnimeProfileEntity): Long

    @Query("DELETE FROM anime_profiles WHERE id = :id")
    suspend fun deleteAnimeProfile(id: Long)

    @Query("DELETE FROM anime_profiles WHERE normalizedKey = :key")
    suspend fun deleteAnimeProfileByKey(key: String)

    @Query("UPDATE tracks SET animeTitle = :newName WHERE LOWER(TRIM(COALESCE(animeTitle, ''))) = :oldKey")
    suspend fun renameAnimeTitleOnTracks(oldKey: String, newName: String)

    @Query("UPDATE tracks SET ostWorkTitle = :newName WHERE LOWER(TRIM(COALESCE(ostWorkTitle, ''))) = :oldKey")
    suspend fun renameOstWorkTitleOnTracks(oldKey: String, newName: String)

    @Query(
        """
        UPDATE tracks SET
            animeTitle = NULL,
            ostWorkTitle = NULL,
            ostWorkType = NULL,
            ostWorkSummary = NULL,
            animeSeasonOrArc = NULL,
            animeThemeType = NULL,
            animeThemeNumber = NULL,
            recognitionMode = 'CLASSIC_MUSIC'
        WHERE LOWER(TRIM(COALESCE(animeTitle, ''))) = :oldKey
           OR LOWER(TRIM(COALESCE(ostWorkTitle, ''))) = :oldKey
        """
    )
    suspend fun clearWorkAssignmentFromTracks(oldKey: String)

    @Transaction
    suspend fun saveOrRenameAnimeProfileAtomically(
        profile: AnimeProfileEntity,
        oldKey: String?
    ): Long {
        if (oldKey != null && oldKey != profile.normalizedKey) {
            renameAnimeTitleOnTracks(oldKey, profile.displayName)
            renameOstWorkTitleOnTracks(oldKey, profile.displayName)
            val oldRow = getAnimeProfileByKey(oldKey)
            val targetRow = getAnimeProfileByKey(profile.normalizedKey)
            if (oldRow != null && targetRow != null && oldRow.id != targetRow.id) {
                deleteAnimeProfile(oldRow.id)
                return upsertAnimeProfile(profile.copy(id = targetRow.id))
            }
        }
        return upsertAnimeProfile(profile)
    }

    @Transaction
    suspend fun deleteWorkProfilesKeepingTracks(normalizedKeys: List<String>) {
        normalizedKeys.forEach { key ->
            clearWorkAssignmentFromTracks(key)
            deleteAnimeProfileByKey(key)
        }
    }

    // Artist Profiles
    @Query("SELECT * FROM artist_profiles ORDER BY displayName COLLATE NOCASE ASC")
    fun observeArtistProfiles(): Flow<List<ArtistProfileEntity>>

    @Query("SELECT * FROM artist_profiles")
    suspend fun getArtistProfilesOnce(): List<ArtistProfileEntity>

    @Query("SELECT * FROM artist_profiles WHERE normalizedKey = :key LIMIT 1")
    suspend fun getArtistProfileByKey(key: String): ArtistProfileEntity?

    @Query("SELECT * FROM artist_profiles WHERE id = :id LIMIT 1")
    suspend fun getArtistProfileById(id: Long): ArtistProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtistProfile(profile: ArtistProfileEntity): Long

    @Query("DELETE FROM artist_profiles WHERE id = :id")
    suspend fun deleteArtistProfile(id: Long)

    @Query("DELETE FROM artist_profiles WHERE normalizedKey = :key")
    suspend fun deleteArtistProfileByKey(key: String)

    @Query("UPDATE tracks SET artist = :newName WHERE LOWER(TRIM(artist)) = :oldKey")
    suspend fun renameArtistOnTracks(oldKey: String, newName: String)

    @Query("UPDATE tracks SET artist = '' WHERE LOWER(TRIM(artist)) = :oldKey")
    suspend fun clearArtistFromTracks(oldKey: String)

    @Transaction
    suspend fun saveOrRenameArtistProfileAtomically(
        profile: ArtistProfileEntity,
        oldKey: String?
    ): Long {
        if (oldKey != null && oldKey != profile.normalizedKey) {
            renameArtistOnTracks(oldKey, profile.displayName)
            val oldRow = getArtistProfileByKey(oldKey)
            val targetRow = getArtistProfileByKey(profile.normalizedKey)
            if (oldRow != null && targetRow != null && oldRow.id != targetRow.id) {
                deleteArtistProfile(oldRow.id)
                return upsertArtistProfile(profile.copy(id = targetRow.id))
            }
        }
        return upsertArtistProfile(profile)
    }

    @Transaction
    suspend fun deleteArtistProfilesKeepingTracks(normalizedKeys: List<String>) {
        normalizedKeys.forEach { key ->
            clearArtistFromTracks(key)
            deleteArtistProfileByKey(key)
        }
    }

    @Transaction
    suspend fun syncProfilesBatch(
        newAnimes: List<AnimeProfileEntity>,
        removeArtistIds: List<Long>,
        newArtists: List<ArtistProfileEntity>
    ) {
        newAnimes.forEach { upsertAnimeProfile(it) }
        removeArtistIds.forEach { deleteArtistProfile(it) }
        newArtists.forEach { upsertArtistProfile(it) }
    }

    @Query("SELECT * FROM personal_playlists")
    suspend fun getPersonalPlaylistsOnce(): List<PersonalPlaylistEntity>

    @Query("SELECT * FROM playlist_track_cross_ref")
    suspend fun getAllPlaylistTrackRefsOnce(): List<PlaylistTrackCrossRef>

    @Query("SELECT * FROM analysis_logs ORDER BY timestamp DESC")
    suspend fun getAllAnalysisLogsOnce(): List<AnalysisLogEntity>

    // Excluded Tracks (never re-added on scan after user removes from library)
    @Query("SELECT * FROM excluded_tracks ORDER BY excludedAt DESC")
    fun observeExcludedTracks(): Flow<List<ExcludedTrackEntity>>

    @Query("SELECT * FROM excluded_tracks")
    suspend fun getExcludedTracksOnce(): List<ExcludedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedTrack(excluded: ExcludedTrackEntity): Long

    @Query("DELETE FROM excluded_tracks WHERE id = :id")
    suspend fun deleteExcludedTrackById(id: Long)

    @Query("DELETE FROM excluded_tracks WHERE contentUri = :uri")
    suspend fun deleteExcludedTrackByUri(uri: String)

    // Dismissed Duplicate Pairs (never suggested again as probable duplicates)
    @Query("SELECT * FROM dismissed_duplicate_pairs ORDER BY dismissedAt DESC")
    fun observeDismissedDuplicatePairs(): Flow<List<DismissedDuplicatePairEntity>>

    @Query("SELECT * FROM dismissed_duplicate_pairs")
    suspend fun getDismissedDuplicatePairsOnce(): List<DismissedDuplicatePairEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDismissedDuplicatePair(pair: DismissedDuplicatePairEntity): Long

    @Query("DELETE FROM dismissed_duplicate_pairs WHERE id = :id")
    suspend fun deleteDismissedDuplicatePair(id: Long)

    // Catalog Tracks (Artists, Animes OP/ED/OST/Insert, Films & Series OST)
    @Query("SELECT * FROM catalog_tracks ORDER BY ownerType ASC, ownerKey ASC, CASE themeType WHEN 'OPENING' THEN 1 WHEN 'ENDING' THEN 2 WHEN 'INSERT_SONG' THEN 3 WHEN 'OST' THEN 4 ELSE 5 END, COALESCE(themeNumber, 999) ASC, title COLLATE NOCASE ASC")
    fun observeAllCatalogTracks(): Flow<List<CatalogTrackEntity>>

    @Query("SELECT * FROM catalog_tracks")
    suspend fun getAllCatalogTracksOnce(): List<CatalogTrackEntity>

    @Query("SELECT * FROM catalog_tracks WHERE ownerType = :ownerType AND ownerKey = :ownerKey ORDER BY CASE themeType WHEN 'OPENING' THEN 1 WHEN 'ENDING' THEN 2 WHEN 'INSERT_SONG' THEN 3 WHEN 'OST' THEN 4 ELSE 5 END, COALESCE(themeNumber, 999) ASC, title COLLATE NOCASE ASC")
    suspend fun getCatalogTracksForOwnerOnce(ownerType: CatalogOwnerType, ownerKey: String): List<CatalogTrackEntity>

    @Query("SELECT * FROM catalog_tracks WHERE id = :id LIMIT 1")
    suspend fun getCatalogTrackById(id: Long): CatalogTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogTracks(items: List<CatalogTrackEntity>)

    @Update
    suspend fun updateCatalogTrack(item: CatalogTrackEntity)

    @Query("DELETE FROM catalog_tracks WHERE ownerType = :ownerType AND ownerKey = :ownerKey")
    suspend fun deleteCatalogTracksForOwner(ownerType: CatalogOwnerType, ownerKey: String)

    @Query("UPDATE catalog_tracks SET matchedTrackId = NULL, matchScore = 0, isManualMatch = 0 WHERE matchedTrackId = :trackId")
    suspend fun clearCatalogMatchesForTrack(trackId: Long)

    @Query("UPDATE catalog_tracks SET ownerKey = :newKey, ownerDisplayName = :newName WHERE ownerType = :ownerType AND ownerKey = :oldKey")
    suspend fun renameCatalogOwner(ownerType: CatalogOwnerType, oldKey: String, newKey: String, newName: String)

    // Nocturnal Maintenance Checkpoints & Cached Duplicate Snapshot
    @Query("SELECT * FROM maintenance_checkpoints WHERE id = 1 LIMIT 1")
    fun observeMaintenanceCheckpoint(): Flow<MaintenanceCheckpointEntity?>

    @Query("SELECT * FROM maintenance_checkpoints WHERE id = 1 LIMIT 1")
    suspend fun getMaintenanceCheckpointOnce(): MaintenanceCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaintenanceCheckpoint(checkpoint: MaintenanceCheckpointEntity)

    // Internal Conflict Audit (strictly hidden / offscreen)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConflictAudit(entry: InternalConflictAuditEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConflictAudits(entries: List<InternalConflictAuditEntity>)

    @Query("SELECT * FROM internal_conflict_audit ORDER BY detectedAt DESC LIMIT :limit")
    suspend fun getConflictAuditsOnce(limit: Int = 200): List<InternalConflictAuditEntity>

    @Query(
        """
        DELETE FROM internal_conflict_audit
        WHERE id NOT IN (
            SELECT id FROM internal_conflict_audit ORDER BY detectedAt DESC LIMIT :keepLatest
        )
        """
    )
    suspend fun pruneOldConflictAudits(keepLatest: Int = 250)

    @Query("SELECT COUNT(*) FROM tracks WHERE isHiddenFromLibrary = 0 AND fileMissing = 0")
    suspend fun countActiveTracksOnce(): Int
}
