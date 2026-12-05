package com.fitdecoded.india.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("fd_settings")

/**
 * AI provider selection. NONE = fully offline (rules + on-device OCR only).
 * Cloud use additionally requires [Settings.cloudAiConsent] to be true.
 */
enum class AiProvider(val label: String) { NONE("Offline only"), GEMINI("Google Gemini (cloud)"), OLLAMA("Ollama (local server)") }

data class Settings(
    val onboarded: Boolean = false,
    val aiProvider: AiProvider = AiProvider.NONE,
    val cloudAiConsent: Boolean = false,
    val ollamaUrl: String = "http://192.168.1.1:11434",
    val ollamaModel: String = "llama3.2",
    val ollamaVisionModel: String = "llava",
    val geminiModel: String = "gemini-flash-latest",
    val biometricLock: Boolean = false,
    val healthConnectEnabled: Boolean = false,
    val barcodeLookupConsent: Boolean = false,
    /** User chose "Continue without account" on the welcome screen. */
    val authSkipped: Boolean = false,
    /** Daily step goal shown on Home and Activity. */
    val stepGoal: Int = 8000,
    /** App appearance: follow the phone, or always light / dark. */
    val themeMode: com.fitdecoded.india.ui.theme.ThemeMode = com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM,
)

class SettingsStore(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val aiProvider = stringPreferencesKey("ai_provider")
        val cloudConsent = booleanPreferencesKey("cloud_ai_consent")
        val ollamaUrl = stringPreferencesKey("ollama_url")
        val ollamaModel = stringPreferencesKey("ollama_model")
        val ollamaVision = stringPreferencesKey("ollama_vision_model")
        val geminiModel = stringPreferencesKey("gemini_model")
        val biometric = booleanPreferencesKey("biometric_lock")
        val health = booleanPreferencesKey("health_connect")
        val barcode = booleanPreferencesKey("barcode_consent")
        val authSkipped = booleanPreferencesKey("auth_skipped")
        val stepGoal = androidx.datastore.preferences.core.intPreferencesKey("step_goal")
        val themeMode = stringPreferencesKey("theme_mode")
    }

    val settings: Flow<Settings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    private fun Preferences.toSettings() = Settings(
        onboarded = this[K.onboarded] ?: false,
        aiProvider = runCatching { AiProvider.valueOf(this[K.aiProvider] ?: "NONE") }.getOrDefault(AiProvider.NONE),
        cloudAiConsent = this[K.cloudConsent] ?: false,
        ollamaUrl = this[K.ollamaUrl] ?: Settings().ollamaUrl,
        ollamaModel = this[K.ollamaModel] ?: Settings().ollamaModel,
        ollamaVisionModel = this[K.ollamaVision] ?: Settings().ollamaVisionModel,
        geminiModel = this[K.geminiModel] ?: Settings().geminiModel,
        biometricLock = this[K.biometric] ?: false,
        healthConnectEnabled = this[K.health] ?: false,
        barcodeLookupConsent = this[K.barcode] ?: false,
        authSkipped = this[K.authSkipped] ?: false,
        stepGoal = this[K.stepGoal] ?: 8000,
        themeMode = runCatching { com.fitdecoded.india.ui.theme.ThemeMode.valueOf(this[K.themeMode] ?: "SYSTEM") }.getOrDefault(com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM),
    )

    suspend fun setOnboarded(v: Boolean) = context.dataStore.edit { it[K.onboarded] = v }
    suspend fun setAiProvider(p: AiProvider) = context.dataStore.edit { it[K.aiProvider] = p.name }
    suspend fun setCloudConsent(v: Boolean) = context.dataStore.edit { it[K.cloudConsent] = v }
    suspend fun setOllama(url: String, model: String, vision: String) = context.dataStore.edit {
        it[K.ollamaUrl] = url.trim(); it[K.ollamaModel] = model.trim(); it[K.ollamaVision] = vision.trim()
    }
    suspend fun setGeminiModel(m: String) = context.dataStore.edit { it[K.geminiModel] = m.trim() }
    suspend fun setBiometric(v: Boolean) = context.dataStore.edit { it[K.biometric] = v }
    suspend fun setHealthConnect(v: Boolean) = context.dataStore.edit { it[K.health] = v }
    suspend fun setBarcodeConsent(v: Boolean) = context.dataStore.edit { it[K.barcode] = v }
    suspend fun setAuthSkipped(v: Boolean) = context.dataStore.edit { it[K.authSkipped] = v }
    suspend fun setStepGoal(v: Int) = context.dataStore.edit { it[K.stepGoal] = v.coerceIn(1000, 50000) }
    suspend fun setThemeMode(m: com.fitdecoded.india.ui.theme.ThemeMode) = context.dataStore.edit { it[K.themeMode] = m.name }
    suspend fun clear() = context.dataStore.edit { it.clear() }
}
