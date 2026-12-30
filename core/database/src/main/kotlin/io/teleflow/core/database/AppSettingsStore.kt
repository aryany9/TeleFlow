package io.teleflow.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.AppSettings
import io.teleflow.core.models.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.teleFlowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "teleflow_settings"
)

class AppSettingsStore(private val context: Context) {

    val settings: Flow<AppSettings> = context.teleFlowDataStore.data.map { prefs ->
        AppSettings(
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
            scriptTimeoutMs = prefs[KEY_SCRIPT_TIMEOUT_MS] ?: TeleFlowConstants.DEFAULT_SCRIPT_TIMEOUT_MS,
            maxQueueSize = prefs[KEY_MAX_QUEUE_SIZE] ?: TeleFlowConstants.DEFAULT_MAX_QUEUE_SIZE,
            maxScriptBytes = prefs[KEY_MAX_SCRIPT_BYTES] ?: TeleFlowConstants.DEFAULT_MAX_SCRIPT_BYTES,
            maxLogRetentionCount = prefs[KEY_MAX_LOG_RETENTION] ?: TeleFlowConstants.DEFAULT_MAX_LOG_RETENTION,
            darkThemePreference = prefs[KEY_THEME]
                ?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
                ?: ThemePreference.SYSTEM,
            customApiId = prefs[KEY_CUSTOM_API_ID] ?: 0,
            customApiHash = prefs[KEY_CUSTOM_API_HASH] ?: ""
        )
    }

    suspend fun getCurrent(): AppSettings = settings.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.teleFlowDataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.teleFlowDataStore.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setScriptTimeoutMs(timeoutMs: Long) {
        val clamped = timeoutMs.coerceIn(
            TeleFlowConstants.MIN_SCRIPT_TIMEOUT_MS,
            TeleFlowConstants.MAX_SCRIPT_TIMEOUT_MS
        )
        context.teleFlowDataStore.edit { it[KEY_SCRIPT_TIMEOUT_MS] = clamped }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.teleFlowDataStore.edit { it[KEY_THEME] = preference.name }
    }

    suspend fun setCustomApiCredentials(apiId: Int, apiHash: String) {
        context.teleFlowDataStore.edit {
            it[KEY_CUSTOM_API_ID] = apiId
            it[KEY_CUSTOM_API_HASH] = apiHash.trim()
        }
    }

    suspend fun clearCustomApiCredentials() {
        context.teleFlowDataStore.edit {
            it.remove(KEY_CUSTOM_API_ID)
            it.remove(KEY_CUSTOM_API_HASH)
        }
    }

    private companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_SCRIPT_TIMEOUT_MS = longPreferencesKey("script_timeout_ms")
        val KEY_MAX_QUEUE_SIZE = intPreferencesKey("max_queue_size")
        val KEY_MAX_SCRIPT_BYTES = intPreferencesKey("max_script_bytes")
        val KEY_MAX_LOG_RETENTION = intPreferencesKey("max_log_retention")
        val KEY_THEME = stringPreferencesKey("theme_preference")
        val KEY_CUSTOM_API_ID = intPreferencesKey("custom_api_id")
        val KEY_CUSTOM_API_HASH = stringPreferencesKey("custom_api_hash")
    }
}
