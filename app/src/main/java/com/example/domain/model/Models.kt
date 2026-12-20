package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class RecognitionMode(val labelFr: String, val shortLabel: String) {
    ANIME("Mode A — Animé (OP / ED)", "Animé"),
    CLASSIC_MUSIC("Mode B — Musique classique", "Musique"),
    OST("Mode C — OST (Œuvres)", "OST")
}

@Serializable
enum class AnimeThemeType(val labelFr: String) {
    OPENING("Opening"),
    ENDING("Ending"),
    OST("OST"),
    INSERT_SONG("Insert Song")
}

@Serializable
enum class WorkCategory(val labelFr: String, val singularFr: String) {
    ANIME("Animes", "Animé"),
    SERIES("Séries", "Série"),
    FILM("Films", "Film")
}

@Serializable
enum class SortOption(val labelFr: String, val shortLabelFr: String) {
    A_TO_Z("De A à Z", "A-Z"),
    Z_TO_A("De Z à A", "Z-A"),
    RECENT_FIRST("Du plus récent au moins récent", "Plus récents")
}

@Serializable
enum class IdentificationFilter(val labelFr: String, val shortLabelFr: String) {
    ALL("Tous", "Tous"),
    COMPLETE("Totalement identifié", "Totalement (100%)"),
    PARTIAL("Partiellement identifié", "Partiel"),
    FAR_FROM_COMPLETE("Loin d'être identifié", "Peu identifié")
}

@Serializable
enum class IdentificationField(val labelFr: String) {
    ARTWORK("Image"),
    ARTIST("Artiste"),
    TYPE("Type"),
    LYRICS("Paroles")
}

data class AnimeTrackDraft(
    val track: com.example.data.local.TrackEntity,
    val role: AnimeThemeType,
    val themeNumber: Int? = null
)

@Serializable
enum class ConfidenceStatus(val labelFr: String) {
    CONFIRMED_AUTO("Fiable (auto)"),
    CONFIRMED_USER("Confirmé"),
    NEEDS_REVIEW("À vérifier"),
    UNIDENTIFIED("Non identifié")
}

@Serializable
enum class MetadataWriteStatus(val labelFr: String) {
    NOT_WRITTEN("Non écrit"),
    WRITTEN_IN_FILE("Écrit dans le fichier"),
    SIDECAR_ONLY("Stockage complémentaire (format/accès)")
}

@Serializable
enum class VideoAvailabilityStatus(val labelFr: String) {
    AVAILABLE_IN_APP("Vidéo intégrée disponible"),
    PREVIEW_ONLY_IN_APP("Extrait vidéo intégré"),
    UNAVAILABLE("Aucune vidéo disponible"),
    RESTRICTED_EXTERNAL("Lecture intégrée restreinte")
}

@Serializable
enum class FolderRuleType {
    INCLUDE,
    EXCLUDE
}

@Serializable
enum class DuplicateCategory(val labelFr: String, val descriptionFr: String) {
    EXACT_DUPLICATE(
        "Doublons exacts",
        "Fichiers binaires identiques (même taille et empreinte SHA-256)."
    ),
    FORMAT_QUALITY_VARIANT(
        "Même morceau, format ou qualité différente",
        "Même titre et artiste dans un autre codec ou débit (ex: FLAC vs MP3)."
    ),
    PROBABLE_SIMILAR(
        "Doublons probables (nom & technique)",
        "Titres/artistes proches avec durée et paramètres audio compatibles."
    ),
    DISTINCT_VERSION(
        "Versions musicales distinctes",
        "Versions différentes (TV Size, Full, Instrumental, Remaster, Live) — jamais supprimées automatiquement."
    )
}

data class LrcWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class LrcLine(
    val timestampMs: Long,
    val text: String,
    val endTimestampMs: Long? = null,
    val words: List<LrcWord> = emptyList(),
    val hasNativeWordTimings: Boolean = false
)

@Serializable
enum class LyricsFormat(
    val extension: String,
    val mimeType: String,
    val labelFr: String
) {
    LRC("lrc", "application/octet-stream", "LRC (.lrc)"),
    SRT("srt", "application/x-subrip", "SubRip (.srt)"),
    VTT("vtt", "text/vtt", "WebVTT (.vtt)"),
    CSV("csv", "text/csv", "CSV (.csv)"),
    TXT("txt", "text/plain", "TXT horodaté (.txt)"),
    TTML("ttml", "application/ttml+xml", "TTML (.ttml)")
}

@Serializable
enum class LyricsFontPreset(val labelFr: String) {
    MODERNE("Moderne (Outfit)"),
    EDITORIAL("Éditorial (Lora)"),
    TECHNIQUE("Géométrique (Space Grotesk)"),
    MANUSCRITE("Manuscrite (Caveat)"),
    CLAIRE("Lisible (Jakarta)"),
    MONOSPACE("Monospace (JetBrains)")
}

@Serializable
enum class LyricsHighlightStyle(val labelFr: String) {
    KARAOKE_FILL("Balayage karaoké"),
    GLOW_PULSE("Halo lumineux"),
    MINIMAL_FOCUS("Minimaliste")
}

@Serializable
enum class LyricsAlignment(val labelFr: String) {
    CENTER("Centré"),
    START("Aligné à gauche")
}

@Serializable
data class LyricsAppearanceConfig(
    val fontPreset: LyricsFontPreset = LyricsFontPreset.MODERNE,
    val fontSizeSp: Float = 20f,
    val lineSpacingMultiplier: Float = 1.35f,
    val isBold: Boolean = true,
    val highlightStyle: LyricsHighlightStyle = LyricsHighlightStyle.KARAOKE_FILL,
    val alignment: LyricsAlignment = LyricsAlignment.CENTER
)

@Serializable
enum class CatalogOwnerType {
    ARTIST,
    ANIME,
    FILM,
    SERIES
}

@Serializable
data class ScrollPositionState(
    val index: Int = 0,
    val offset: Int = 0
)

data class SleepScheduleConfig(
    val enabled: Boolean = true,
    val startHour: Int = 23,
    val startMinute: Int = 30,
    val endHour: Int = 6,
    val endMinute: Int = 30,
    val requireWifi: Boolean = true,
    val requireCharging: Boolean = true,
    val respectThermalGuard: Boolean = true,
    val minBatteryPercent: Int = 20,
    val autoWriteTags: Boolean = true,
    val lockScreenPlayerEnabled: Boolean = true,
    val defaultMode: RecognitionMode = RecognitionMode.CLASSIC_MUSIC,
    val lastRunTimestamp: Long = 0L,
    val lastRunSummary: String = "Aucune maintenance nocturne exécutée"
)

data class ProfileCompleteness(
    val hasName: Boolean,
    val hasImage: Boolean
) {
    val completedCount: Int
        get() = listOf(hasName, hasImage).count { it }

    val totalCount: Int get() = 2

    val progress: Float
        get() = completedCount / 2f

    val percent: Int
        get() = (completedCount * 100) / 2

    val isComplete: Boolean
        get() = completedCount == 2

    val missingLabels: List<String>
        get() = buildList {
            if (!hasName) add("Nom")
            if (!hasImage) add("Image")
        }
}

data class AnimePlaylistGroup(
    val profileId: Long = 0L,
    val animeTitle: String,
    val workCategory: WorkCategory = WorkCategory.ANIME,
    val imageLocalPath: String? = null,
    val imageRemoteUrl: String? = null,
    val mediaType: String? = null,
    val researchAttempts: Int = 0,
    val completeness: ProfileCompleteness = ProfileCompleteness(
        hasName = animeTitle.isNotBlank(),
        hasImage = !imageLocalPath.isNullOrBlank() || !imageRemoteUrl.isNullOrBlank()
    ),
    val openings: List<com.example.data.local.TrackEntity> = emptyList(),
    val endings: List<com.example.data.local.TrackEntity> = emptyList(),
    val osts: List<com.example.data.local.TrackEntity> = emptyList(),
    val insertSongs: List<com.example.data.local.TrackEntity> = emptyList(),
    val catalogTracks: List<com.example.data.local.CatalogTrackEntity> = emptyList()
) {
    val allTracks: List<com.example.data.local.TrackEntity>
        get() = openings + endings + osts + insertSongs

    val totalCount: Int
        get() = openings.size + endings.size + osts.size + insertSongs.size
}

data class ArtistPlaylistGroup(
    val profileId: Long = 0L,
    val artistName: String,
    val imageLocalPath: String? = null,
    val imageRemoteUrl: String? = null,
    val researchAttempts: Int = 0,
    val completeness: ProfileCompleteness = ProfileCompleteness(
        hasName = artistName.isNotBlank(),
        hasImage = !imageLocalPath.isNullOrBlank() || !imageRemoteUrl.isNullOrBlank()
    ),
    val tracks: List<com.example.data.local.TrackEntity> = emptyList(),
    val catalogTracks: List<com.example.data.local.CatalogTrackEntity> = emptyList(),
    /** Vrai pour un groupe « collaboration » (2 artistes ou plus), calculé et non persisté. */
    val isCollab: Boolean = false,
    /** Participants d'une collaboration (artiste principal en premier). */
    val participants: List<String> = emptyList(),
    /** Pour un artiste : avec qui il a chanté, et combien de morceaux (tri décroissant). */
    val collabPartners: List<Pair<String, Int>> = emptyList()
)

data class PersonalPlaylistGroup(
    val playlist: com.example.data.local.PersonalPlaylistEntity,
    val tracks: List<com.example.data.local.TrackEntity> = emptyList()
) {
    val completeness: ProfileCompleteness
        get() = ProfileCompleteness(
            hasName = playlist.name.isNotBlank(),
            hasImage = !playlist.imageLocalPath.isNullOrBlank() || !playlist.imageRemoteUrl.isNullOrBlank()
        )
}

data class ProbableEntityDuplicate(
    val pairKey: String,
    val entityKind: String,
    val leftName: String,
    val rightName: String,
    val similarityPercent: Int,
    val reasons: List<String>,
    val leftTrackCount: Int,
    val rightTrackCount: Int
)

data class OstPlaylistGroup(
    val workTitle: String,
    val workType: String,
    val artworkPath: String?,
    val tracks: List<com.example.data.local.TrackEntity>
)

data class DuplicateGroup(
    val id: String,
    val category: DuplicateCategory,
    val title: String,
    val subtitle: String,
    val tracks: List<com.example.data.local.TrackEntity>
)

data class IdentificationCompleteness(
    val hasArtwork: Boolean,
    val hasArtist: Boolean,
    val hasValidatedType: Boolean,
    val hasLyrics: Boolean
) {
    val completedCount: Int
        get() = listOf(hasArtwork, hasArtist, hasValidatedType, hasLyrics).count { it }

    val totalCount: Int get() = 4

    val progress: Float
        get() = completedCount / 4f

    val percent: Int
        get() = (completedCount * 100) / 4

    val isComplete: Boolean
        get() = completedCount == 4

    val missingLabels: List<String>
        get() = buildList {
            if (!hasArtwork) add("Image")
            if (!hasArtist) add("Artiste")
            if (!hasValidatedType) add("Type")
            if (!hasLyrics) add("Paroles")
        }
}

@Serializable
enum class SmartPlaylistType(
    val titleFr: String,
    val subtitleFr: String
) {
    MOST_PLAYED("Les plus écoutés", "Vos titres favoris du moment"),
    RECENTLY_PLAYED("Écoutés récemment", "Dernières écoutes"),
    RECENTLY_ADDED("Ajouts récents", "Nouveaux morceaux détectés"),
    NEVER_PLAYED("Jamais écoutés", "À découvrir dans votre bibliothèque"),
    INCOMPLETE("À compléter", "Fiches incomplètes à enrichir")
}

data class SmartPlaylistGroup(
    val type: SmartPlaylistType,
    val tracks: List<com.example.data.local.TrackEntity>
)

data class RankedStatItem(
    val name: String,
    val subtitle: String,
    val playCount: Int,
    val totalListeningMs: Long,
    val artworkLocalPath: String? = null,
    val artworkRemoteUrl: String? = null,
    val tracks: List<com.example.data.local.TrackEntity> = emptyList()
)

data class ListeningStatsSummary(
    val totalPlays: Int = 0,
    val totalListeningMs: Long = 0L,
    val playedTracksCount: Int = 0,
    val totalTracksCount: Int = 0,
    val topTracks: List<com.example.data.local.TrackEntity> = emptyList(),
    val topWorks: List<RankedStatItem> = emptyList(),
    val topArtists: List<RankedStatItem> = emptyList()
)

data class FolderGroup(
    val rawPath: String,
    val name: String,
    val displayPath: String,
    val latestTimestampSec: Long,
    val tracks: List<com.example.data.local.TrackEntity>,
    val sampleTrack: com.example.data.local.TrackEntity?
)
