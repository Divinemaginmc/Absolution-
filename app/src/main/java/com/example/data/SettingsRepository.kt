package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AlarmSoundPreference
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.MemoriesLayoutMode
import com.example.model.SearchEngineOption
import com.example.model.YouTubePlaybackMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.maginSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "magin_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val MEMORIES_LAYOUT = stringPreferencesKey("memories_layout")
        val AI_AUTO_ORGANIZE = booleanPreferencesKey("ai_auto_organize")
        val AI_PROACTIVE_REMINDERS = booleanPreferencesKey("ai_proactive_reminders")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val YOUTUBE_PLAYBACK_MODE = stringPreferencesKey("youtube_playback_mode")
        val ALARM_SOUND = stringPreferencesKey("alarm_sound")
    }

    val settingsFlow: Flow<AppSettings> = context.maginSettingsDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            AppSettings(
                themeMode = AppThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                memoriesLayout = MemoriesLayoutMode.fromRaw(prefs[Keys.MEMORIES_LAYOUT]),
                aiAutoOrganize = prefs[Keys.AI_AUTO_ORGANIZE] ?: true,
                aiProactiveReminders = prefs[Keys.AI_PROACTIVE_REMINDERS] ?: true,
                searchEngine = SearchEngineOption.fromRaw(prefs[Keys.SEARCH_ENGINE]),
                youtubePlaybackMode = YouTubePlaybackMode.fromRaw(prefs[Keys.YOUTUBE_PLAYBACK_MODE]),
                alarmSound = AlarmSoundPreference.fromRaw(prefs[Keys.ALARM_SOUND])
            )
        }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.maginSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.maginSettingsDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setMemoriesLayout(layout: MemoriesLayoutMode) {
        context.maginSettingsDataStore.edit { it[Keys.MEMORIES_LAYOUT] = layout.name }
    }

    suspend fun setAiAutoOrganize(enabled: Boolean) {
        context.maginSettingsDataStore.edit { it[Keys.AI_AUTO_ORGANIZE] = enabled }
    }

    suspend fun setAiProactiveReminders(enabled: Boolean) {
        context.maginSettingsDataStore.edit { it[Keys.AI_PROACTIVE_REMINDERS] = enabled }
    }

    suspend fun setSearchEngine(engine: SearchEngineOption) {
        context.maginSettingsDataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setYouTubePlaybackMode(mode: YouTubePlaybackMode) {
        context.maginSettingsDataStore.edit { it[Keys.YOUTUBE_PLAYBACK_MODE] = mode.name }
    }

    suspend fun setAlarmSound(sound: AlarmSoundPreference) {
        context.maginSettingsDataStore.edit { it[Keys.ALARM_SOUND] = sound.name }
    }
}
