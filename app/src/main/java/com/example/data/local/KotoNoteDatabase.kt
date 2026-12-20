package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.model.AnimeThemeType
import com.example.domain.model.CatalogOwnerType
import com.example.domain.model.ConfidenceStatus
import com.example.domain.model.FolderRuleType
import com.example.domain.model.MetadataWriteStatus
import com.example.domain.model.RecognitionMode
import com.example.domain.model.VideoAvailabilityStatus
import com.example.domain.model.WorkCategory

class KotoNoteConverters {
    @TypeConverter fun fromRecognitionMode(v: RecognitionMode): String = v.name
    @TypeConverter fun toRecognitionMode(v: String): RecognitionMode =
        runCatching { RecognitionMode.valueOf(v) }.getOrDefault(RecognitionMode.CLASSIC_MUSIC)

    @TypeConverter fun fromAnimeThemeType(v: AnimeThemeType?): String? = v?.name
    @TypeConverter fun toAnimeThemeType(v: String?): AnimeThemeType? =
        v?.let { runCatching { AnimeThemeType.valueOf(it) }.getOrNull() }

    @TypeConverter fun fromWorkCategory(v: WorkCategory): String = v.name
    @TypeConverter fun toWorkCategory(v: String?): WorkCategory =
        v?.let { runCatching { WorkCategory.valueOf(it) }.getOrNull() } ?: WorkCategory.ANIME

    @TypeConverter fun fromConfidenceStatus(v: ConfidenceStatus): String = v.name
    @TypeConverter fun toConfidenceStatus(v: String): ConfidenceStatus =
        runCatching { ConfidenceStatus.valueOf(v) }.getOrDefault(ConfidenceStatus.UNIDENTIFIED)

    @TypeConverter fun fromMetadataWriteStatus(v: MetadataWriteStatus): String = v.name
    @TypeConverter fun toMetadataWriteStatus(v: String): MetadataWriteStatus =
        runCatching { MetadataWriteStatus.valueOf(v) }.getOrDefault(MetadataWriteStatus.NOT_WRITTEN)

    @TypeConverter fun fromVideoStatus(v: VideoAvailabilityStatus): String = v.name
    @TypeConverter fun toVideoStatus(v: String): VideoAvailabilityStatus =
        runCatching { VideoAvailabilityStatus.valueOf(v) }.getOrDefault(VideoAvailabilityStatus.UNAVAILABLE)

    @TypeConverter fun fromFolderRuleType(v: FolderRuleType): String = v.name
    @TypeConverter fun toFolderRuleType(v: String): FolderRuleType =
        runCatching { FolderRuleType.valueOf(v) }.getOrDefault(FolderRuleType.EXCLUDE)

    @TypeConverter fun fromCatalogOwnerType(v: CatalogOwnerType): String = v.name
    @TypeConverter fun toCatalogOwnerType(v: String): CatalogOwnerType =
        runCatching { CatalogOwnerType.valueOf(v) }.getOrDefault(CatalogOwnerType.ARTIST)
}

@Database(
    entities = [
        TrackEntity::class,
        FolderRuleEntity::class,
        PersonalPlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        QueueItemEntity::class,
        AnalysisLogEntity::class,
        AnimeProfileEntity::class,
        ArtistProfileEntity::class,
        ExcludedTrackEntity::class,
        DismissedDuplicatePairEntity::class,
        CatalogTrackEntity::class,
        MaintenanceCheckpointEntity::class,
        InternalConflictAuditEntity::class
    ],
    version = 10,
    exportSchema = false
)
@TypeConverters(KotoNoteConverters::class)
abstract class KotoNoteDatabase : RoomDatabase() {
    abstract fun dao(): KotoNoteDao

    companion object {
        @Volatile private var INSTANCE: KotoNoteDatabase? = null

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            alterStatement: String
        ) {
            val exists = db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                var found = false
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }
            if (!exists) {
                db.execSQL(alterStatement)
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tracks", "singer", "ALTER TABLE tracks ADD COLUMN singer TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "modeValidated", "ALTER TABLE tracks ADD COLUMN modeValidated INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "tracks", "researchAttempts", "ALTER TABLE tracks ADD COLUMN researchAttempts INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `anime_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `imageRemoteUrl` TEXT,
                        `imageLocalPath` TEXT,
                        `year` INTEGER,
                        `mediaType` TEXT,
                        `isManual` INTEGER NOT NULL DEFAULT 0,
                        `researchAttempts` INTEGER NOT NULL DEFAULT 0,
                        `lastResearchedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_anime_profiles_normalizedKey` ON `anime_profiles` (`normalizedKey`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `artist_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `normalizedKey` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `description` TEXT NOT NULL DEFAULT '',
                        `imageRemoteUrl` TEXT,
                        `imageLocalPath` TEXT,
                        `isManual` INTEGER NOT NULL DEFAULT 0,
                        `researchAttempts` INTEGER NOT NULL DEFAULT 0,
                        `lastResearchedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_profiles_normalizedKey` ON `artist_profiles` (`normalizedKey`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(
                    db,
                    "anime_profiles",
                    "workCategory",
                    "ALTER TABLE anime_profiles ADD COLUMN workCategory TEXT NOT NULL DEFAULT 'ANIME'"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "personal_playlists", "imageRemoteUrl", "ALTER TABLE personal_playlists ADD COLUMN imageRemoteUrl TEXT")
                addColumnIfMissing(db, "personal_playlists", "imageLocalPath", "ALTER TABLE personal_playlists ADD COLUMN imageLocalPath TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `excluded_tracks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `contentUri` TEXT NOT NULL,
                        `filePath` TEXT NOT NULL,
                        `partialHash` TEXT NOT NULL DEFAULT '',
                        `title` TEXT NOT NULL DEFAULT '',
                        `artist` TEXT NOT NULL DEFAULT '',
                        `excludedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_excluded_tracks_contentUri` ON `excluded_tracks` (`contentUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_excluded_tracks_filePath` ON `excluded_tracks` (`filePath`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_excluded_tracks_partialHash` ON `excluded_tracks` (`partialHash`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dismissed_duplicate_pairs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `pairKey` TEXT NOT NULL,
                        `entityKind` TEXT NOT NULL DEFAULT 'ARTIST',
                        `leftName` TEXT NOT NULL,
                        `rightName` TEXT NOT NULL,
                        `dismissedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_dismissed_duplicate_pairs_pairKey` ON `dismissed_duplicate_pairs` (`pairKey`)")
                runCatching {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `excluded_tracks` (`contentUri`, `filePath`, `partialHash`, `title`, `artist`, `excludedAt`)
                        SELECT `contentUri`, `filePath`, `partialHash`, `title`, `artist`, `addedAt`
                        FROM `tracks` WHERE `isHiddenFromLibrary` = 1
                        """.trimIndent()
                    )
                }
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tracks", "playCount", "ALTER TABLE tracks ADD COLUMN playCount INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "tracks", "lastPlayedAt", "ALTER TABLE tracks ADD COLUMN lastPlayedAt INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "tracks", "totalListeningMs", "ALTER TABLE tracks ADD COLUMN totalListeningMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `catalog_tracks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerType` TEXT NOT NULL,
                        `ownerKey` TEXT NOT NULL,
                        `ownerDisplayName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `normalizedTitle` TEXT NOT NULL,
                        `themeType` TEXT,
                        `themeNumber` INTEGER,
                        `episodeNote` TEXT,
                        `artistCredit` TEXT NOT NULL DEFAULT '',
                        `durationMs` INTEGER NOT NULL DEFAULT 0,
                        `matchedTrackId` INTEGER,
                        `matchScore` INTEGER NOT NULL DEFAULT 0,
                        `isManualMatch` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_tracks_ownerType_ownerKey` ON `catalog_tracks` (`ownerType`, `ownerKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_catalog_tracks_matchedTrackId` ON `catalog_tracks` (`matchedTrackId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_catalog_tracks_ownerType_ownerKey_normalizedTitle_themeType_themeNumber` ON `catalog_tracks` (`ownerType`, `ownerKey`, `normalizedTitle`, `themeType`, `themeNumber`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tracks", "versionTag", "ALTER TABLE tracks ADD COLUMN versionTag TEXT")
                addColumnIfMissing(db, "tracks", "featuredArtists", "ALTER TABLE tracks ADD COLUMN featuredArtists TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "composer", "ALTER TABLE tracks ADD COLUMN composer TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "albumArtist", "ALTER TABLE tracks ADD COLUMN albumArtist TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "grouping", "ALTER TABLE tracks ADD COLUMN grouping TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "trackNumberTag", "ALTER TABLE tracks ADD COLUMN trackNumberTag INTEGER")
                addColumnIfMissing(db, "tracks", "discNumberTag", "ALTER TABLE tracks ADD COLUMN discNumberTag INTEGER")
                addColumnIfMissing(db, "tracks", "metadataSource", "ALTER TABLE tracks ADD COLUMN metadataSource TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "filenameSource", "ALTER TABLE tracks ADD COLUMN filenameSource TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "manualOverrideFields", "ALTER TABLE tracks ADD COLUMN manualOverrideFields TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `maintenance_checkpoints` (
                        `id` INTEGER PRIMARY KEY NOT NULL,
                        `activePhase` TEXT NOT NULL DEFAULT 'IDLE',
                        `phaseCursor` INTEGER NOT NULL DEFAULT 0,
                        `totalItemsInPhase` INTEGER NOT NULL DEFAULT 0,
                        `processedInRun` INTEGER NOT NULL DEFAULT 0,
                        `cycleId` INTEGER NOT NULL DEFAULT 0,
                        `statusMessage` TEXT NOT NULL DEFAULT 'Aucune maintenance exécutée',
                        `cachedDuplicatesJson` TEXT NOT NULL DEFAULT '',
                        `lastUpdatedAt` INTEGER NOT NULL DEFAULT 0,
                        `lastCompletedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tracks", "isrc", "ALTER TABLE tracks ADD COLUMN isrc TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "tracks", "rejectedSourcesJson", "ALTER TABLE tracks ADD COLUMN rejectedSourcesJson TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "tracks", "resolvedFieldSourcesJson", "ALTER TABLE tracks ADD COLUMN resolvedFieldSourcesJson TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "maintenance_checkpoints", "cachedProbableDuplicatesJson", "ALTER TABLE maintenance_checkpoints ADD COLUMN cachedProbableDuplicatesJson TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `internal_conflict_audit` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `trackerType` TEXT NOT NULL,
                        `entityKey` TEXT NOT NULL,
                        `detailsSummary` TEXT NOT NULL,
                        `confidencePercent` INTEGER NOT NULL,
                        `actionTaken` TEXT NOT NULL,
                        `trackId` INTEGER,
                        `detectedAt` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_internal_conflict_audit_detectedAt` ON `internal_conflict_audit` (`detectedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_internal_conflict_audit_trackerType` ON `internal_conflict_audit` (`trackerType`)")
            }
        }

        fun getInstance(context: Context): KotoNoteDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KotoNoteDatabase::class.java,
                    "kotonote_local.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
