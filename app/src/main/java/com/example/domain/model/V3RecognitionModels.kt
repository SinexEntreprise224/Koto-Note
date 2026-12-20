package com.example.domain.model

import com.example.data.local.CatalogTrackEntity
import kotlinx.serialization.Serializable

@Serializable
enum class WorkTypeV3(val labelFr: String) {
    ANIME("Animé"),
    FILM("Film"),
    SERIES("Série"),
    ARTIST("Artiste"),
    UNKNOWN("Inconnu")
}

@Serializable
enum class MusicTypeV3(val labelFr: String) {
    OP("Opening"),
    ED("Ending"),
    OST("OST"),
    INSERT_SONG("Insert Song"),
    STANDARD("Classique")
}

@Serializable
enum class CatalogAssociationStatus(val labelFr: String) {
    ASSOCIATED_CONFIRMED("Présent associé"),
    PRESENT_UNASSOCIATED("Présent non associé"),
    UNCERTAIN("Correspondance incertaine"),
    ABSENT("Absent")
}

@Serializable
enum class ManualLockField {
    TITLE,
    ARTIST,
    WORK,
    CATEGORY,
    THEME_NUMBER,
    VERSION,
    FEATURED
}

data class StructuredTrackAnalysis(
    val originalFilename: String,
    val normalizedFilename: String,
    val title: String,
    val artist: String?,
    val featuredArtists: List<String> = emptyList(),
    val workTitle: String? = null,
    val workType: WorkTypeV3 = WorkTypeV3.UNKNOWN,
    val musicType: MusicTypeV3 = MusicTypeV3.STANDARD,
    val openingNumber: Int? = null,
    val endingNumber: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val version: String? = null,
    val composer: String? = null,
    val album: String? = null,
    val metadataSource: String = "None",
    val filenameSource: String = "Filename",
    val confidenceScore: Int = 0,
    val matchedCatalogEntry: CatalogTrackEntity? = null,
    val associationStatus: CatalogAssociationStatus = CatalogAssociationStatus.ABSENT,
    val diagnostics: List<String> = emptyList()
)

@Serializable
enum class MaintenancePhase(val labelFr: String, val order: Int) {
    IDLE("En attente", 0),
    SCAN_INCREMENTAL("Scan incrémental des fichiers", 1),
    DUPLICATES_AND_FINGERPRINTS("Empreintes & détection des doublons", 2),
    TRACK_RECOGNITION_AND_LYRICS("Identification & paroles synchronisées", 3),
    CATALOG_SYNC_AND_MATCH("Catalogues artistes/œuvres & rapprochement", 4),
    PROFILE_ENRICHMENT("Enrichissement des fiches & visuels", 5),
    CONSISTENCY_STATS_AND_TAGS("Cohérence, statistiques & écriture ID3", 6),
    COMPLETED("Maintenance nocturne terminée", 7)
}

data class MaintenanceStatusSnapshot(
    val activePhase: MaintenancePhase = MaintenancePhase.IDLE,
    val isRunning: Boolean = false,
    val isSuspendedForForeground: Boolean = false,
    val phaseCursor: Long = 0L,
    val totalItemsInPhase: Int = 0,
    val processedInRun: Int = 0,
    val lastStatusMessage: String = "Aucune maintenance exécutée",
    val deviceReady: Boolean = false,
    val blockReason: String? = null,
    val lastUpdatedAt: Long = 0L,
    val lastCompletedAt: Long = 0L
)
