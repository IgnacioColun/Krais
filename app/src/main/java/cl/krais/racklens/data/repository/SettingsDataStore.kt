package cl.krais.racklens.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.KraisSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "krais_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val COLOR_BY = stringPreferencesKey("color_by")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val SHOW_PATCH_CABLES = booleanPreferencesKey("show_patch_cables")
        val ACTIVE_RACK_ID = stringPreferencesKey("active_rack_id")
        val PING_COUNT = intPreferencesKey("ping_count")
        val PING_TIMEOUT_MS = intPreferencesKey("ping_timeout_ms")
        val ALLOW_DEMO_PING = booleanPreferencesKey("allow_demo_ping")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
    }

    val settingsFlow: Flow<KraisSettings> = context.dataStore.data.map { prefs ->
        KraisSettings(
            themeMode = prefs[Keys.THEME]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.DARK_NOC,
            colorByMode = prefs[Keys.COLOR_BY]?.let {
                runCatching { ColorByMode.valueOf(it) }.getOrNull()
            } ?: ColorByMode.STATUS,
            showPortLabels = prefs[Keys.SHOW_LABELS] ?: true,
            showPatchCables = prefs[Keys.SHOW_PATCH_CABLES] ?: true,
            activeRackId = prefs[Keys.ACTIVE_RACK_ID] ?: "",
            pingCount = (prefs[Keys.PING_COUNT] ?: 4).coerceIn(1, 10),
            pingTimeoutMs = (prefs[Keys.PING_TIMEOUT_MS] ?: 1500).coerceIn(500, 5000),
            allowDemoPingOnDemoRacks = prefs[Keys.ALLOW_DEMO_PING] ?: false,
            geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: ""
        )
    }

    suspend fun updateTheme(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME] = mode.name }
    }

    suspend fun updateColorBy(mode: ColorByMode) {
        context.dataStore.edit { it[Keys.COLOR_BY] = mode.name }
    }

    suspend fun updateShowLabels(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_LABELS] = show }
    }

    suspend fun updateShowPatchCables(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_PATCH_CABLES] = show }
    }

    suspend fun updateActiveRackId(rackId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_RACK_ID] = rackId }
    }

    suspend fun updatePingConfig(count: Int, timeoutMs: Int, allowDemoPing: Boolean) {
        context.dataStore.edit {
            it[Keys.PING_COUNT] = count.coerceIn(1, 10)
            it[Keys.PING_TIMEOUT_MS] = timeoutMs.coerceIn(500, 5000)
            it[Keys.ALLOW_DEMO_PING] = allowDemoPing
        }
    }

    suspend fun updateGeminiApiKey(apiKey: String) {
        context.dataStore.edit { it[Keys.GEMINI_API_KEY] = apiKey.trim() }
    }
}
