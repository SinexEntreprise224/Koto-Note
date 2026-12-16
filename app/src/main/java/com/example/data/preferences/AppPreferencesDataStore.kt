package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.media3.common.Player
import com.example.domain.model.IdentificationFilter
import com.example.domain.model.LyricsAppearanceConfig
import com.example.domain.model.ScrollPositionState
import com.example.domain.model.SortOption
import com.example.domain.model.WorkCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

private val Context.uiStateDataStore by preferencesDataStore(name = "kotonote_ui_state")

@Serializable
data class PersistedPlaybackPrefs(
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val lastTrackId: Long? = null,
    val lastPositionMs: Long = 0L
)

@Serializable
data class PersistedUiState(
    val playback: PersistedPlaybackPrefs = PersistedPlaybackPrefs(),
    val libraryActiveTab: Int = 0,
    val playlistsActiveTab: Int = 0,
    val playerSelectedTab: Int = 0,
    val trackSortOption: SortOption = SortOption.A_TO_Z,
    val folderSortOption: SortOption = SortOption.A_TO_Z,
    val workSortOption: SortOption = SortOption.A_TO_Z,
    val artistSortOption: SortOption = SortOption.A_TO_Z,
    val personalSortOption: SortOption = SortOption.A_TO_Z,
    val trackIdentificationFilter: IdentificationFilter = IdentificationFilter.ALL,
    val workIdentificationFilter: IdentificationFilter = IdentificationFilter.ALL,
    val idScreenFilter: String = "ALL",
    val workSelectedCategory: WorkCategory = WorkCategory.ANIME,
    val lyricsAppearance: LyricsAppearanceConfig = LyricsAppearanceConfig(),
    val scrollPositions: Map<String, ScrollPositionState> = emptyMap()
)

class AppPreferencesDataStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val lastSavedScrollByKey = ConcurrentHashMap<String, ScrollPositionState>()

    private object Keys {
        val SHUFFLE_ENABLED = booleanPreferencesKey("playback_shuffle")
        val REPEAT_MODE = intPreferencesKey("playback_repeat")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val LAST_TRACK_ID = longPreferencesKey("playback_last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("playback_last_position_ms")

        val LIBRARY_TAB = intPreferencesKey("ui_library_tab")
        val PLAYLISTS_TAB = intPreferencesKey("ui_playlists_tab")
        val PLAYER_TAB = intPreferencesKey("ui_player_tab")
        val TRACK_SORT = stringPreferencesKey("ui_track_sort")
        val FOLDER_SORT = stringPreferencesKey("ui_folder_sort")
        val WORK_SORT = stringPreferencesKey("ui_work_sort")
        val ARTIST_SORT = stringPreferencesKey("ui_artist_sort")
        val PERSONAL_SORT = stringPreferencesKey("ui_personal_sort")
        val TRACK_ID_FILTER = stringPreferencesKey("ui_track_id_filter")
        val WORK_ID_FILTER = stringPreferencesKey("ui_work_id_filter")
        val ID_SCREEN_FILTER = stringPreferencesKey("ui_id_screen_filter")
        val WORK_CATEGORY = stringPreferencesKey("ui_work_category")
        val LYRICS_APPEARANCE_JSON = stringPreferencesKey("ui_lyrics_appearance_json")
        val SCROLL_POSITIONS_JSON = stringPreferencesKey("ui_scroll_positions_json")
    }

    val stateFlow: Flow<PersistedUiState> = context.uiStateDataStore.data.map { prefs ->
        val lyricsConfig = prefs[Keys.LYRICS_APPEARANCE_JSON]?.let { raw ->
            runCatching { json.decodeFromString<LyricsAppearanceConfig>(raw) }.getOrNull()
        } ?: LyricsAppearanceConfig()

        val scrollMap = prefs[Keys.SCROLL_POSITIONS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, ScrollPositionState>>(raw) }.getOrNull()
        } ?: emptyMap()

        val lastId = prefs[Keys.LAST_TRACK_ID]?.takeIf { it > 0L }
        PersistedUiState(
            playback = PersistedPlaybackPrefs(
                shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
                repeatMode = prefs[Keys.REPEAT_MODE] ?: Player.REPEAT_MODE_OFF,
                playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
                lastTrackId = lastId,
                lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L
            ),
            libraryActiveTab = prefs[Keys.LIBRARY_TAB] ?: 0,
            playlistsActiveTab = prefs[Keys.PLAYLISTS_TAB] ?: 0,
            playerSelectedTab = prefs[Keys.PLAYER_TAB] ?: 0,
            trackSortOption = parseEnum(prefs[Keys.TRACK_SORT], SortOption.A_TO_Z),
            folderSortOption = parseEnum(prefs[Keys.FOLDER_SORT], SortOption.A_TO_Z),
            workSortOption = parseEnum(prefs[Keys.WORK_SORT], SortOption.A_TO_Z),
            artistSortOption = parseEnum(prefs[Keys.ARTIST_SORT], SortOption.A_TO_Z),
            personalSortOption = parseEnum(prefs[Keys.PERSONAL_SORT], SortOption.A_TO_Z),
            trackIdentificationFilter = parseEnum(prefs[Keys.TRACK_ID_FILTER], IdentificationFilter.ALL),
            workIdentificationFilter = parseEnum(prefs[Keys.WORK_ID_FILTER], IdentificationFilter.ALL),
            idScreenFilter = prefs[Keys.ID_SCREEN_FILTER] ?: "ALL",
            workSelectedCategory = parseEnum(prefs[Keys.WORK_CATEGORY], WorkCategory.ANIME),
            lyricsAppearance = lyricsConfig,
            scrollPositions = scrollMap
        )
    }

    /**
     * Flux UI pur : ignore les mises à jour fréquentes de position de lecture (lastTrackId / lastPositionMs)
     * afin qu'une sauvegarde de position à la pause ou toutes les 30s ne recompose jamais l'arborescence UI.
     */
    val uiSettingsFlow: Flow<PersistedUiState> = stateFlow
        .distinctUntilChanged { old, new ->
            old.copy(playback = PersistedPlaybackPrefs()) == new.copy(playback = PersistedPlaybackPrefs())
        }

    suspend fun getCurrent(): PersistedUiState = stateFlow.first()

    suspend fun updatePlaybackState(
        shuffleEnabled: Boolean,
        repeatMode: Int,
        playbackSpeed: Float,
        lastTrackId: Long?,
        lastPositionMs: Long
    ) {
        context.uiStateDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = shuffleEnabled
            prefs[Keys.REPEAT_MODE] = repeatMode
            prefs[Keys.PLAYBACK_SPEED] = playbackSpeed.coerceIn(0.5f, 2.0f)
            if (lastTrackId != null && lastTrackId > 0L) {
                prefs[Keys.LAST_TRACK_ID] = lastTrackId
            }
            prefs[Keys.LAST_POSITION_MS] = lastPositionMs.coerceAtLeast(0L)
        }
    }

    suspend fun updateLibraryTab(tab: Int) {
        context.uiStateDataStore.edit { it[Keys.LIBRARY_TAB] = tab }
    }

    suspend fun updatePlaylistsTab(tab: Int) {
        context.uiStateDataStore.edit { it[Keys.PLAYLISTS_TAB] = tab }
    }

    suspend fun updatePlayerTab(tab: Int) {
        context.uiStateDataStore.edit { it[Keys.PLAYER_TAB] = tab }
    }

    suspend fun updateTrackSort(sort: SortOption) {
        context.uiStateDataStore.edit { it[Keys.TRACK_SORT] = sort.name }
    }

    suspend fun updateFolderSort(sort: SortOption) {
        context.uiStateDataStore.edit { it[Keys.FOLDER_SORT] = sort.name }
    }

    suspend fun updateWorkSort(sort: SortOption) {
        context.uiStateDataStore.edit { it[Keys.WORK_SORT] = sort.name }
    }

    suspend fun updateArtistSort(sort: SortOption) {
        context.uiStateDataStore.edit { it[Keys.ARTIST_SORT] = sort.name }
    }

    suspend fun updatePersonalSort(sort: SortOption) {
        context.uiStateDataStore.edit { it[Keys.PERSONAL_SORT] = sort.name }
    }

    suspend fun updateTrackIdentificationFilter(filter: IdentificationFilter) {
        context.uiStateDataStore.edit { it[Keys.TRACK_ID_FILTER] = filter.name }
    }

    suspend fun updateWorkIdentificationFilter(filter: IdentificationFilter) {
        context.uiStateDataStore.edit { it[Keys.WORK_ID_FILTER] = filter.name }
    }

    suspend fun updateIdScreenFilter(filterKey: String) {
        context.uiStateDataStore.edit { it[Keys.ID_SCREEN_FILTER] = filterKey }
    }

    suspend fun updateWorkCategory(category: WorkCategory) {
        context.uiStateDataStore.edit { it[Keys.WORK_CATEGORY] = category.name }
    }

    suspend fun updateLyricsAppearance(config: LyricsAppearanceConfig) {
        context.uiStateDataStore.edit { prefs ->
            prefs[Keys.LYRICS_APPEARANCE_JSON] = json.encodeToString(config)
        }
    }

    suspend fun saveScrollPosition(key: String, index: Int, offset: Int) {
        if (key.isBlank()) return
        val next = ScrollPositionState(index = index.coerceAtLeast(0), offset = offset.coerceAtLeast(0))
        if (lastSavedScrollByKey[key] == next) return
        lastSavedScrollByKey[key] = next
        context.uiStateDataStore.edit { prefs ->
            val currentMap = prefs[Keys.SCROLL_POSITIONS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, ScrollPositionState>>(raw) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            if (currentMap[key] == next) return@edit
            currentMap[key] = next
            // Keep bounded size (most recent 160 routes/pages)
            if (currentMap.size > 160) {
                val oldestKey = currentMap.keys.firstOrNull()
                if (oldestKey != null && oldestKey != key) currentMap.remove(oldestKey)
            }
            prefs[Keys.SCROLL_POSITIONS_JSON] = json.encodeToString(currentMap)
        }
    }

    suspend fun restoreFullSnapshot(snapshot: PersistedUiState) {
        context.uiStateDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = snapshot.playback.shuffleEnabled
            prefs[Keys.REPEAT_MODE] = snapshot.playback.repeatMode
            prefs[Keys.PLAYBACK_SPEED] = snapshot.playback.playbackSpeed.coerceIn(0.5f, 2.0f)
            snapshot.playback.lastTrackId?.takeIf { it > 0L }?.let { prefs[Keys.LAST_TRACK_ID] = it }
            prefs[Keys.LAST_POSITION_MS] = snapshot.playback.lastPositionMs.coerceAtLeast(0L)
            prefs[Keys.LIBRARY_TAB] = snapshot.libraryActiveTab
            prefs[Keys.PLAYLISTS_TAB] = snapshot.playlistsActiveTab
            prefs[Keys.PLAYER_TAB] = snapshot.playerSelectedTab
            prefs[Keys.TRACK_SORT] = snapshot.trackSortOption.name
            prefs[Keys.FOLDER_SORT] = snapshot.folderSortOption.name
            prefs[Keys.WORK_SORT] = snapshot.workSortOption.name
            prefs[Keys.ARTIST_SORT] = snapshot.artistSortOption.name
            prefs[Keys.PERSONAL_SORT] = snapshot.personalSortOption.name
            prefs[Keys.TRACK_ID_FILTER] = snapshot.trackIdentificationFilter.name
            prefs[Keys.WORK_ID_FILTER] = snapshot.workIdentificationFilter.name
            prefs[Keys.ID_SCREEN_FILTER] = snapshot.idScreenFilter
            prefs[Keys.WORK_CATEGORY] = snapshot.workSelectedCategory.name
            prefs[Keys.LYRICS_APPEARANCE_JSON] = json.encodeToString(snapshot.lyricsAppearance)
            prefs[Keys.SCROLL_POSITIONS_JSON] = json.encodeToString(snapshot.scrollPositions)
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
