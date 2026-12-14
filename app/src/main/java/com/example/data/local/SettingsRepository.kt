package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.i18n.AppLanguage
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "short_app_prefs")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hasSelectedLanguage: Boolean = false,
    val isDarkMode: Boolean = true,
    val defaultResolution: ExportResolution = ExportResolution.P1080,
    val defaultFps: ExportFps = ExportFps.FPS_30,
    val defaultQuality: ExportQuality = ExportQuality.HIGH,
    val aiCallsToday: Int = 0,
    val dailyAiQuota: Int = 25
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val HAS_SELECTED_LANG = booleanPreferencesKey("has_selected_language")
        val DARK_MODE = booleanPreferencesKey("is_dark_mode")
        val EXPORT_RES = stringPreferencesKey("default_export_res")
        val EXPORT_FPS = intPreferencesKey("default_export_fps")
        val EXPORT_QUALITY = stringPreferencesKey("default_export_quality")
        val AI_CALLS_COUNT = intPreferencesKey("ai_calls_count")
        val AI_CALLS_DATE = stringPreferencesKey("ai_calls_date")
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val today = todayKey()
        val storedDate = prefs[Keys.AI_CALLS_DATE]
        val callsToday = if (storedDate == today) (prefs[Keys.AI_CALLS_COUNT] ?: 0) else 0
        UserPreferences(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            hasSelectedLanguage = prefs[Keys.HAS_SELECTED_LANG] ?: false,
            isDarkMode = prefs[Keys.DARK_MODE] ?: true,
            defaultResolution = runCatching {
                ExportResolution.valueOf(prefs[Keys.EXPORT_RES] ?: ExportResolution.P1080.name)
            }.getOrDefault(ExportResolution.P1080),
            defaultFps = when (prefs[Keys.EXPORT_FPS]) {
                24 -> ExportFps.FPS_24
                60 -> ExportFps.FPS_60
                else -> ExportFps.FPS_30
            },
            defaultQuality = runCatching {
                ExportQuality.valueOf(prefs[Keys.EXPORT_QUALITY] ?: ExportQuality.HIGH.name)
            }.getOrDefault(ExportQuality.HIGH),
            aiCallsToday = callsToday
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
            prefs[Keys.HAS_SELECTED_LANG] = true
        }
    }

    suspend fun setDarkMode(dark: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = dark
        }
    }

    suspend fun setExportDefaults(res: ExportResolution, fps: ExportFps, quality: ExportQuality) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EXPORT_RES] = res.name
            prefs[Keys.EXPORT_FPS] = fps.fps
            prefs[Keys.EXPORT_QUALITY] = quality.name
        }
    }

    suspend fun recordAiUsage() {
        val today = todayKey()
        context.dataStore.edit { prefs ->
            val current = if (prefs[Keys.AI_CALLS_DATE] == today) (prefs[Keys.AI_CALLS_COUNT] ?: 0) else 0
            prefs[Keys.AI_CALLS_DATE] = today
            prefs[Keys.AI_CALLS_COUNT] = current + 1
        }
    }
}
