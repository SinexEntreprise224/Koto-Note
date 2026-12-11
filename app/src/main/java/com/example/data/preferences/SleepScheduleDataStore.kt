package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.RecognitionMode
import com.example.domain.model.SleepScheduleConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kotonote_settings")

class SleepScheduleDataStore(private val context: Context) {

    private object Keys {
        val SLEEP_ENABLED = booleanPreferencesKey("sleep_enabled")
        val START_HOUR = intPreferencesKey("sleep_start_hour")
        val START_MINUTE = intPreferencesKey("sleep_start_minute")
        val END_HOUR = intPreferencesKey("sleep_end_hour")
        val END_MINUTE = intPreferencesKey("sleep_end_minute")
        val REQUIRE_WIFI = booleanPreferencesKey("sleep_require_wifi")
        val REQUIRE_CHARGING = booleanPreferencesKey("sleep_require_charging")
        val AUTO_WRITE_TAGS = booleanPreferencesKey("auto_write_tags")
        val LOCK_SCREEN_PLAYER = booleanPreferencesKey("lock_screen_player_enabled")
        val DEFAULT_MODE = stringPreferencesKey("default_recognition_mode")
        val LAST_RUN_TS = longPreferencesKey("last_sleep_scan_ts")
        val LAST_RUN_SUMMARY = stringPreferencesKey("last_sleep_scan_summary")
    }

    val configFlow: Flow<SleepScheduleConfig> = context.dataStore.data.map { prefs ->
        SleepScheduleConfig(
            enabled = prefs[Keys.SLEEP_ENABLED] ?: false,
            startHour = prefs[Keys.START_HOUR] ?: 23,
            startMinute = prefs[Keys.START_MINUTE] ?: 30,
            endHour = prefs[Keys.END_HOUR] ?: 6,
            endMinute = prefs[Keys.END_MINUTE] ?: 30,
            requireWifi = prefs[Keys.REQUIRE_WIFI] ?: true,
            requireCharging = prefs[Keys.REQUIRE_CHARGING] ?: false,
            autoWriteTags = prefs[Keys.AUTO_WRITE_TAGS] ?: true,
            lockScreenPlayerEnabled = prefs[Keys.LOCK_SCREEN_PLAYER] ?: true,
            defaultMode = prefs[Keys.DEFAULT_MODE]?.let {
                runCatching { RecognitionMode.valueOf(it) }.getOrNull()
            } ?: RecognitionMode.CLASSIC_MUSIC,
            lastRunTimestamp = prefs[Keys.LAST_RUN_TS] ?: 0L,
            lastRunSummary = prefs[Keys.LAST_RUN_SUMMARY] ?: "Aucune analyse nocturne exécutée"
        )
    }

    suspend fun getCurrent(): SleepScheduleConfig = configFlow.first()

    suspend fun updateSleepSchedule(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        requireWifi: Boolean,
        requireCharging: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SLEEP_ENABLED] = enabled
            prefs[Keys.START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.START_MINUTE] = startMinute.coerceIn(0, 59)
            prefs[Keys.END_HOUR] = endHour.coerceIn(0, 23)
            prefs[Keys.END_MINUTE] = endMinute.coerceIn(0, 59)
            prefs[Keys.REQUIRE_WIFI] = requireWifi
            prefs[Keys.REQUIRE_CHARGING] = requireCharging
        }
    }

    suspend fun updatePreferences(autoWriteTags: Boolean, defaultMode: RecognitionMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_WRITE_TAGS] = autoWriteTags
            prefs[Keys.DEFAULT_MODE] = defaultMode.name
        }
    }

    suspend fun updateLockScreenPlayerEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCK_SCREEN_PLAYER] = enabled
        }
    }

    suspend fun recordSleepRun(summary: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_RUN_TS] = System.currentTimeMillis()
            prefs[Keys.LAST_RUN_SUMMARY] = summary
        }
    }
}
