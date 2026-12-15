package com.fitdecoded.india.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    /** Daily step goal shown on Home and Activity. */
    val stepGoal: Int = 8000,
    /** App appearance: follow the phone, or always light / dark. */
    val themeMode: com.fitdecoded.india.ui.theme.ThemeMode = com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM,
    /** Opt-in menstrual cycle tracking section. */
    val cycleTrackingEnabled: Boolean = false,
    /** MacroFactor-style training-day vs rest-day calorie cycling. */
    val calorieCyclingEnabled: Boolean = false,
    val calorieCyclingBonusKcal: Int = 250,
    /** Percent of Health Connect active calories added to daily calorie target (0, 50, or 100). */
    val activeCalorieCreditPct: Int = 0,
    /** Epoch day of last weekly adaptive coaching check-in. */
    val lastAdaptiveCheckInDay: Long = 0L,
    /** "metric" (kg, cm, ml, km) or "imperial" (lb, ft/in, fl oz, mi). */
    val unitSystem: String = "metric",
    /** Encoded per-plan mesocycle week count: "planId:weeks,..." (avoids DB bump). */
    val planMesoWeeks: String = "",
    val tourSeen: Boolean = false,
    val dismissedTips: Set<String> = emptySet(),
    /** Tool ids pinned as shortcuts on Today, in order. Null until the user changes them (defaults apply). */
    val pinnedTools: List<String>? = null,
    /** Tool ids opened from All tools, most recent first. */
    val recentTools: List<String> = emptyList(),
    /** Reward ids already celebrated; null until rewards have been shown once on this phone. */
    val seenRewards: Set<String>? = null,
) {
    fun mesocycleWeeksFor(planId: Long): Int? = planMesoWeeks.split(',')
        .mapNotNull { entry ->
            val parts = entry.split(':')
            if (parts.size == 2 && parts[0].toLongOrNull() == planId) parts[1].toIntOrNull() else null
        }.firstOrNull()
}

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
        val stepGoal = intPreferencesKey("step_goal")
        val themeMode = stringPreferencesKey("theme_mode")
        val cycleEnabled = booleanPreferencesKey("cycle_tracking_enabled")
        val calorieCycling = booleanPreferencesKey("calorie_cycling_enabled")
        val calorieCyclingBonus = intPreferencesKey("calorie_cycling_bonus")
        val activeCreditPct = intPreferencesKey("active_calorie_credit_pct")
        val lastCheckInDay = longPreferencesKey("last_adaptive_checkin_day")
        val unitSystem = stringPreferencesKey("unit_system")
        val planMesoWeeks = stringPreferencesKey("plan_meso_weeks")
        val tourSeen = booleanPreferencesKey("app_tour_seen")
        val dismissedTips = androidx.datastore.preferences.core.stringSetPreferencesKey("dismissed_tips")
        val pinnedTools = stringPreferencesKey("pinned_tools")
        val recentTools = stringPreferencesKey("recent_tools")
        val seenRewards = androidx.datastore.preferences.core.stringSetPreferencesKey("seen_rewards")
    }

    val settings: Flow<Settings> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    private fun Preferences.toSettings() = Settings(
        onboarded = this[K.onboarded] ?: false,
        aiProvider = runCatching { AiProvider.valueOf(this[K.aiProvider] ?: if (com.fitdecoded.india.ai.AiService.hasBuiltInKey) "GEMINI" else "NONE") }.getOrDefault(AiProvider.NONE),
        cloudAiConsent = this[K.cloudConsent] ?: false,
        ollamaUrl = this[K.ollamaUrl] ?: Settings().ollamaUrl,
        ollamaModel = this[K.ollamaModel] ?: Settings().ollamaModel,
        ollamaVisionModel = this[K.ollamaVision] ?: Settings().ollamaVisionModel,
        geminiModel = this[K.geminiModel] ?: Settings().geminiModel,
        biometricLock = this[K.biometric] ?: false,
        healthConnectEnabled = this[K.health] ?: false,
        barcodeLookupConsent = this[K.barcode] ?: false,
        stepGoal = this[K.stepGoal] ?: 8000,
        themeMode = runCatching { com.fitdecoded.india.ui.theme.ThemeMode.valueOf(this[K.themeMode] ?: "SYSTEM") }.getOrDefault(com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM),
        cycleTrackingEnabled = this[K.cycleEnabled] ?: false,
        calorieCyclingEnabled = this[K.calorieCycling] ?: false,
        calorieCyclingBonusKcal = this[K.calorieCyclingBonus] ?: 250,
        activeCalorieCreditPct = this[K.activeCreditPct] ?: 0,
        lastAdaptiveCheckInDay = this[K.lastCheckInDay] ?: 0L,
        unitSystem = this[K.unitSystem] ?: "metric",
        planMesoWeeks = this[K.planMesoWeeks] ?: "",
        tourSeen = this[K.tourSeen] ?: false,
        dismissedTips = this[K.dismissedTips] ?: emptySet(),
        pinnedTools = this[K.pinnedTools]?.let { csv(it) },
        recentTools = this[K.recentTools]?.let { csv(it) }.orEmpty(),
        seenRewards = this[K.seenRewards],
    )

    private fun csv(raw: String): List<String> = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Saves the shortcut list shown on Today (ordered). */
    suspend fun setPinnedTools(ids: List<String>) = context.dataStore.edit { it[K.pinnedTools] = ids.distinct().joinToString(",") }

    /** Remembers that a tool was opened, keeping the last [keep] distinct ones. */
    suspend fun recordToolUse(id: String, keep: Int = 6) = context.dataStore.edit { prefs ->
        val now = listOf(id) + (prefs[K.recentTools]?.let { csv(it) }.orEmpty() - id)
        prefs[K.recentTools] = now.take(keep).joinToString(",")
    }

    suspend fun setTourSeen(v: Boolean) = context.dataStore.edit { it[K.tourSeen] = v }
    suspend fun dismissTip(key: String) = context.dataStore.edit { it[K.dismissedTips] = (it[K.dismissedTips] ?: emptySet()) + key }
    suspend fun markRewardsSeen(ids: Set<String>) = context.dataStore.edit { it[K.seenRewards] = (it[K.seenRewards] ?: emptySet()) + ids }
    suspend fun resetTips() = context.dataStore.edit { it.remove(K.dismissedTips) }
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
    suspend fun setStepGoal(v: Int) = context.dataStore.edit { it[K.stepGoal] = v.coerceIn(1000, 50000) }
    suspend fun setThemeMode(m: com.fitdecoded.india.ui.theme.ThemeMode) = context.dataStore.edit { it[K.themeMode] = m.name }
    suspend fun setCycleTrackingEnabled(v: Boolean) = context.dataStore.edit { it[K.cycleEnabled] = v }
    suspend fun setCalorieCycling(enabled: Boolean, bonusKcal: Int = 250) = context.dataStore.edit {
        it[K.calorieCycling] = enabled; it[K.calorieCyclingBonus] = bonusKcal.coerceIn(50, 800)
    }
    suspend fun setActiveCalorieCreditPct(pct: Int) = context.dataStore.edit { it[K.activeCreditPct] = pct.coerceIn(0, 100) }
    suspend fun setLastAdaptiveCheckInDay(day: Long) = context.dataStore.edit { it[K.lastCheckInDay] = day }
    suspend fun setUnitSystem(system: String) = context.dataStore.edit { it[K.unitSystem] = if (system == "imperial") "imperial" else "metric" }
    suspend fun setPlanMesocycleWeeks(planId: Long, weeks: Int) = context.dataStore.edit { prefs ->
        val map = (prefs[K.planMesoWeeks] ?: "").split(',').mapNotNull { entry ->
            val p = entry.split(':'); if (p.size == 2) p[0].toLongOrNull()?.let { id -> p[1].toIntOrNull()?.let { w -> id to w } } else null
        }.toMap().toMutableMap()
        map[planId] = weeks.coerceIn(1, 16)
        prefs[K.planMesoWeeks] = map.entries.joinToString(",") { "${it.key}:${it.value}" }
    }
    suspend fun clear() = context.dataStore.edit { it.clear() }
}
