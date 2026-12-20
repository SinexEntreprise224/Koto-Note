package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.lyrics.SyncedLyricsCodec
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.FolderRuleType
import com.example.domain.model.IdentificationCompleteness
import com.example.domain.model.MetadataWriteStatus
import com.example.domain.model.ProfileCompleteness
import com.example.domain.model.RecognitionMode
import com.example.domain.model.VideoAvailabilityStatus
import com.example.domain.model.WorkCategory

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["filePath"], unique = false),
        Index(value = ["contentUri"], unique = true),
        Index(value = ["partialHash"]),
        Index(value = ["recognitionMode"]),
        Index(value = ["confidenceStatus"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaStoreId: Long? = null,
    val contentUri: String,
    val filePath: String,
    val fileName: String,
    val folderPath: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val format: String,
    val mimeType: String,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val durationMs: Long = 0L,
    val partialHash: String = "",
    val fullHash: String = "",
    val audioSignature: String = "",
    val isHiddenFromLibrary: Boolean = false,
    val fileMissing: Boolean = false,
    val recognitionMode: RecognitionMode = RecognitionMode.CLASSIC_MUSIC,
    val confidenceScore: Int = 0,
    val confidenceStatus: ConfidenceStatus = ConfidenceStatus.UNIDENTIFIED,
    val identificationExplanation: String = "",
    /** ISRC de l'enregistrement (tag du fichier ou catalogue), vide si inconnu. */
    val isrc: String = "",
    val title: String,
    val artist: String = "",
    val singer: String = "",
    val album: String = "",
    val year: Int? = null,
    val genre: String = "",
    val modeValidated: Boolean = false,
    val researchAttempts: Int = 0,
    val animeTitle: String? = null,
    val animeSeasonOrArc: String? = null,
    val animeThemeType: AnimeThemeType? = null,
    val animeThemeNumber: Int? = null,
    val ostWorkTitle: String? = null,
    val ostWorkType: String? = null,
    val ostWorkSummary: String? = null,
    val artworkLocalPath: String? = null,
    val artworkRemoteUrl: String? = null,
    val artworkIsThemeSpecific: Boolean = false,
    val syncedLyricsLrc: String? = null,
    val plainLyrics: String? = null,
    val lyricsSource: String? = null,
    val videoStreamUrl: String? = null,
    val videoTitle: String? = null,
    val videoSource: String? = null,
    val videoStatus: VideoAvailabilityStatus = VideoAvailabilityStatus.UNAVAILABLE,
    val videoLimitationReason: String? = null,
    val metadataWriteStatus: MetadataWriteStatus = MetadataWriteStatus.NOT_WRITTEN,
    val metadataWriteDetail: String = "",
    val lastAnalyzedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val totalListeningMs: Long = 0L,
    val versionTag: String? = null,
    val featuredArtists: String = "",
    val composer: String = "",
    val albumArtist: String = "",
    val grouping: String = "",
    val trackNumberTag: Int? = null,
    val discNumberTag: Int? = null,
    val metadataSource: String = "",
    val filenameSource: String = "",
    val manualOverrideFields: String = "",
    val rejectedSourcesJson: String = "",
    val resolvedFieldSourcesJson: String = ""
)

fun TrackEntity.lockedManualFields(): Set<com.example.domain.model.ManualLockField> {
    if (manualOverrideFields.isBlank()) return emptySet()
    return manualOverrideFields.split(',')
        .mapNotNull { token ->
            runCatching { com.example.domain.model.ManualLockField.valueOf(token.trim()) }.getOrNull()
        }
        .toSet()
}

fun TrackEntity.withLockedManualFields(fields: Set<com.example.domain.model.ManualLockField>): TrackEntity {
    val merged = (lockedManualFields() + fields)
        .map { it.name }
        .sorted()
        .joinToString(",")
    return copy(manualOverrideFields = merged)
}

/** Artistes en featuring : respecte le verrou manuel (`FEATURED`) au lieu de re-remplir depuis le nom de fichier. */
fun TrackEntity.featsOrParsed(parsed: String): String =
    if (com.example.domain.model.ManualLockField.FEATURED in lockedManualFields()) featuredArtists
    else featuredArtists.ifBlank { parsed }

fun TrackEntity.withLockedManualFields(vararg fields: com.example.domain.model.ManualLockField): TrackEntity =
    withLockedManualFields(fields.toSet())

fun TrackEntity.computeCompleteness(): IdentificationCompleteness = IdentificationCompleteness(
    hasArtwork = !artworkLocalPath.isNullOrBlank() || !artworkRemoteUrl.isNullOrBlank(),
    hasArtist = artist.isNotBlank(),
    hasValidatedType = modeValidated,
    hasLyrics = !syncedLyricsLrc.isNullOrBlank() && SyncedLyricsCodec.hasValidSyncedTimecodes(syncedLyricsLrc)
)

@Entity(tableName = "maintenance_checkpoints")
data class MaintenanceCheckpointEntity(
    @PrimaryKey val id: Long = 1L,
    val activePhase: String = com.example.domain.model.MaintenancePhase.IDLE.name,
    val phaseCursor: Long = 0L,
    val totalItemsInPhase: Int = 0,
    val processedInRun: Int = 0,
    val cycleId: Long = 0L,
    val statusMessage: String = "Aucune maintenance exécutée",
    val cachedDuplicatesJson: String = "",
    val cachedProbableDuplicatesJson: String = "",
    val lastUpdatedAt: Long = 0L,
    val lastCompletedAt: Long = 0L
)

@Entity(
    tableName = "internal_conflict_audit",
    indices = [
        Index(value = ["detectedAt"]),
        Index(value = ["trackerType"])
    ]
)
data class InternalConflictAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackerType: String,
    val entityKey: String,
    val detailsSummary: String,
    val confidencePercent: Int,
    val actionTaken: String,
    val trackId: Long? = null,
    val detectedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "folder_rules")
data class FolderRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pathOrUri: String,
    val displayName: String,
    val ruleType: FolderRuleType,
    val isSystemDefault: Boolean = false,
    val isSafTree: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "personal_playlists")
data class PersonalPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val imageRemoteUrl: String? = null,
    val imageLocalPath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

fun PersonalPlaylistEntity.computeCompleteness(): ProfileCompleteness = ProfileCompleteness(
    hasName = name.isNotBlank(),
    hasImage = !imageLocalPath.isNullOrBlank() || !imageRemoteUrl.isNullOrBlank()
)

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PersonalPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId"), Index("playlistId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int
)

data class PersonalPlaylistWithTracks(
    @Embedded val playlist: PersonalPlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistTrackCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "trackId"
        )
    )
    val tracks: List<TrackEntity>
)

@Entity(
    tableName = "queue_items",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId")]
)
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val queueId: Long = 0,
    val trackId: Long,
    val position: Int
)

data class QueueItemWithTrack(
    @Embedded val queueItem: QueueItemEntity,
    @Relation(
        parentColumn = "trackId",
        entityColumn = "id"
    )
    val track: TrackEntity
)

@Entity(tableName = "analysis_logs")
data class AnalysisLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val triggerType: String,
    val scannedCount: Int,
    val newlyAddedCount: Int,
    val updatedCount: Int,
    val identifiedCount: Int,
    val summary: String
)

@Entity(
    tableName = "anime_profiles",
    indices = [Index(value = ["normalizedKey"], unique = true)]
)
data class AnimeProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val normalizedKey: String,
    val displayName: String,
    val workCategory: WorkCategory = WorkCategory.ANIME,
    val description: String = "",
    val imageRemoteUrl: String? = null,
    val imageLocalPath: String? = null,
    val year: Int? = null,
    val mediaType: String? = null,
    val isManual: Boolean = false,
    val researchAttempts: Int = 0,
    val lastResearchedAt: Long = 0L
)

fun AnimeProfileEntity.computeCompleteness(): ProfileCompleteness = ProfileCompleteness(
    hasName = displayName.isNotBlank(),
    hasImage = !imageLocalPath.isNullOrBlank() || !imageRemoteUrl.isNullOrBlank()
)

@Entity(
    tableName = "artist_profiles",
    indices = [Index(value = ["normalizedKey"], unique = true)]
)
data class ArtistProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val normalizedKey: String,
    val displayName: String,
    val description: String = "",
    val imageRemoteUrl: String? = null,
    val imageLocalPath: String? = null,
    val isManual: Boolean = false,
    val researchAttempts: Int = 0,
    val lastResearchedAt: Long = 0L
)

fun ArtistProfileEntity.computeCompleteness(): ProfileCompleteness = ProfileCompleteness(
    hasName = displayName.isNotBlank(),
    hasImage = !imageLocalPath.isNullOrBlank() || !imageRemoteUrl.isNullOrBlank()
)

@Entity(
    tableName = "excluded_tracks",
    indices = [
        Index(value = ["contentUri"], unique = true),
        Index(value = ["filePath"]),
        Index(value = ["partialHash"])
    ]
)
data class ExcludedTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contentUri: String,
    val filePath: String,
    val partialHash: String = "",
    val title: String = "",
    val artist: String = "",
    val excludedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "dismissed_duplicate_pairs",
    indices = [Index(value = ["pairKey"], unique = true)]
)
data class DismissedDuplicatePairEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pairKey: String,
    val entityKind: String = "ARTIST",
    val leftName: String,
    val rightName: String,
    val dismissedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "catalog_tracks",
    indices = [
        Index(value = ["ownerType", "ownerKey"]),
        Index(value = ["matchedTrackId"]),
        Index(value = ["ownerType", "ownerKey", "normalizedTitle", "themeType", "themeNumber"], unique = true)
    ]
)
data class CatalogTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerType: CatalogOwnerType,
    val ownerKey: String,
    val ownerDisplayName: String,
    val title: String,
    val normalizedTitle: String,
    val themeType: AnimeThemeType? = null,
    val themeNumber: Int? = null,
    val episodeNote: String? = null,
    val artistCredit: String = "",
    val durationMs: Long = 0L,
    val matchedTrackId: Long? = null,
    val matchScore: Int = 0,
    val isManualMatch: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
