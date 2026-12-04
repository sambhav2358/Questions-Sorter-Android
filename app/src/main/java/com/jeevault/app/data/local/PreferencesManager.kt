package com.jeevault.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore by preferencesDataStore(name = "jee_vault_prefs")

data class VaultPrefs(
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-3.8-flash",
    val githubPat: String = "",
    val cloudAutoSync: Boolean = true,
    val autoSolveHints: Boolean = true,
    val isDarkTheme: Boolean = true,
    val seedHex: String = "#4F46E5",
    val darkPaperMode: Boolean = false,
    val padTop: Int = 10,
    val padBottom: Int = 10,
    val localAiServerUrl: String = "",
    val lastKnownCloudUpdatedAt: String = "",
    val lastCloudSyncDisplay: String = "",
    val rateLimitCacheJson: String = "",
    val learningMemoryJson: String = ""
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val GEMINI_API_KEY = stringPreferencesKey("jee_gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("jee_gemini_model")
        val GITHUB_PAT = stringPreferencesKey("jee_github_pat")
        val CLOUD_AUTO_SYNC = booleanPreferencesKey("jee_cloud_autosync")
        val AUTO_SOLVE_HINTS = booleanPreferencesKey("jee_auto_solve_hints")
        val THEME_MODE = stringPreferencesKey("jee_m3_theme_mode")
        val SEED_HEX = stringPreferencesKey("jee_m3_seed_color")
        val DARK_PAPER = booleanPreferencesKey("jee_dark_paper_mode")
        val PAD_TOP = intPreferencesKey("jee_pad_top")
        val PAD_BOTTOM = intPreferencesKey("jee_pad_bottom")
        val LOCAL_AI_URL = stringPreferencesKey("jee_local_ai_borders_url_v3")
        val CLOUD_UPDATED_AT = stringPreferencesKey("jee_cloud_updated_at")
        val CLOUD_LAST_SYNC = stringPreferencesKey("jee_cloud_last_sync")
        val RATE_LIMIT_CACHE = stringPreferencesKey("jee_rate_limit_cache")
        val LEARNING_MEMORY = stringPreferencesKey("jee_local_chapter_nb_v5")
    }

    val prefsFlow: Flow<VaultPrefs> = context.vaultDataStore.data.map { p ->
        val rawModel = p[Keys.GEMINI_MODEL]
        val model = if (rawModel == "gemini-3.8-flash" || rawModel == "gemini-3.8-flash-lite") {
            rawModel
        } else {
            "gemini-3.8-flash"
        }
        VaultPrefs(
            geminiApiKey = p[Keys.GEMINI_API_KEY] ?: "",
            geminiModel = model,
            githubPat = p[Keys.GITHUB_PAT] ?: "",
            cloudAutoSync = p[Keys.CLOUD_AUTO_SYNC] ?: true,
            autoSolveHints = p[Keys.AUTO_SOLVE_HINTS] ?: true,
            isDarkTheme = (p[Keys.THEME_MODE] ?: "dark") == "dark",
            seedHex = p[Keys.SEED_HEX] ?: "#4F46E5",
            darkPaperMode = p[Keys.DARK_PAPER] ?: false,
            padTop = p[Keys.PAD_TOP] ?: 10,
            padBottom = p[Keys.PAD_BOTTOM] ?: 10,
            localAiServerUrl = p[Keys.LOCAL_AI_URL] ?: "",
            lastKnownCloudUpdatedAt = p[Keys.CLOUD_UPDATED_AT] ?: "",
            lastCloudSyncDisplay = p[Keys.CLOUD_LAST_SYNC] ?: "",
            rateLimitCacheJson = p[Keys.RATE_LIMIT_CACHE] ?: "",
            learningMemoryJson = p[Keys.LEARNING_MEMORY] ?: ""
        )
    }

    suspend fun current(): VaultPrefs = prefsFlow.first()

    suspend fun updateThemeMode(isDark: Boolean) {
        context.vaultDataStore.edit { it[Keys.THEME_MODE] = if (isDark) "dark" else "light" }
    }

    suspend fun updateSeedColor(hex: String) {
        context.vaultDataStore.edit { it[Keys.SEED_HEX] = hex.uppercase() }
    }

    suspend fun updateDarkPaperMode(enabled: Boolean) {
        context.vaultDataStore.edit { it[Keys.DARK_PAPER] = enabled }
    }

    suspend fun saveSettings(
        geminiKey: String,
        geminiModel: String,
        githubPat: String,
        cloudAutoSync: Boolean,
        autoSolveHints: Boolean,
        padTop: Int,
        padBottom: Int,
        localAiUrl: String
    ) {
        context.vaultDataStore.edit {
            it[Keys.GEMINI_API_KEY] = geminiKey.trim()
            it[Keys.GEMINI_MODEL] = geminiModel
            it[Keys.GITHUB_PAT] = githubPat.trim()
            it[Keys.CLOUD_AUTO_SYNC] = cloudAutoSync
            it[Keys.AUTO_SOLVE_HINTS] = autoSolveHints
            it[Keys.PAD_TOP] = padTop.coerceIn(0, 40)
            it[Keys.PAD_BOTTOM] = padBottom.coerceIn(0, 40)
            it[Keys.LOCAL_AI_URL] = localAiUrl.trim()
        }
    }

    suspend fun saveCloudSyncMeta(updatedAtIso: String, displayTime: String) {
        context.vaultDataStore.edit {
            if (updatedAtIso.isNotBlank()) it[Keys.CLOUD_UPDATED_AT] = updatedAtIso
            it[Keys.CLOUD_LAST_SYNC] = displayTime
        }
    }

    suspend fun saveRateLimitJson(json: String) {
        context.vaultDataStore.edit { it[Keys.RATE_LIMIT_CACHE] = json }
    }

    suspend fun saveLearningMemoryJson(json: String) {
        context.vaultDataStore.edit { it[Keys.LEARNING_MEMORY] = json }
    }
}
