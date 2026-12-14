package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.telemetry.ResourceBudgetRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocketlm_prefs")

enum class InferenceBackendOption(val label: String) {
    CPU("CPU (Low-RAM Safe)"),
    GPU("GPU (OpenCL)")
}

enum class IntelligenceMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    DEEP_THINK_LOCAL(
        label = "Deep Think (Offline)",
        shortLabel = "Deep Think",
        description = "Slower 2-pass offline reasoning grounded by the Knowledge Vault & offline math solver."
    ),
    FAST_LOCAL(
        label = "Fast (Offline)",
        shortLabel = "Fast",
        description = "Single-pass offline response for quick replies."
    )
}

enum class SamplerProfile(
    val label: String,
    val description: String,
    val topK: Int,
    val topP: Double,
    val temperature: Double
) {
    DEEP_PRECISION(
        label = "Deep Precision",
        description = "Low-hallucination reasoning & factual accuracy (recommended for offline Deep Think)",
        topK = 16,
        topP = 0.92,
        temperature = 0.40
    ),
    ECO_4GB(
        label = "Eco 4GB",
        description = "Focused, fast responses tuned for 4 GB RAM devices",
        topK = 10,
        topP = 0.90,
        temperature = 0.6
    ),
    BALANCED(
        label = "Balanced",
        description = "Everyday clarity with moderate variety",
        topK = 24,
        topP = 0.95,
        temperature = 0.8
    ),
    CREATIVE(
        label = "Creative",
        description = "Broader vocabulary for brainstorming",
        topK = 40,
        topP = 0.95,
        temperature = 1.0
    )
}

data class AppPreferences(
    val storageBudgetMb: Int = ResourceBudgetRules.DEFAULT_BUDGET_MB,
    val activeModelPath: String? = null,
    val preferredBackend: InferenceBackendOption = InferenceBackendOption.CPU,
    val ramSafetyGuardEnabled: Boolean = true,
    val samplerProfile: SamplerProfile = SamplerProfile.DEEP_PRECISION,
    val intelligenceMode: IntelligenceMode = IntelligenceMode.DEEP_THINK_LOCAL,
    val offlineKnowledgeGrounding: Boolean = true,
    val autoLearnAndDownloadInterests: Boolean = true,
    val autoDownloadWifiOnly: Boolean = true,
    val coPilotOrbSizeDp: Float = DEFAULT_ORB_SIZE_DP,
    val coPilotOrbAlpha: Float = DEFAULT_ORB_ALPHA,
    val coPilotFloatOverApps: Boolean = true,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT
) {
    companion object {
        const val MIN_ORB_SIZE_DP = 36f
        const val MAX_ORB_SIZE_DP = 96f
        const val DEFAULT_ORB_SIZE_DP = 58f
        const val MIN_ORB_ALPHA = 0.20f
        const val MAX_ORB_ALPHA = 1.0f
        const val DEFAULT_ORB_ALPHA = 0.85f

        const val DEFAULT_SYSTEM_PROMPT =
            "You are GemAI, The Game AI — an intelligent offline game expert and Q&A assistant. Excel at answering questions about video games, board games, chess, rules, strategies, builds, puzzles, math, and general topics clearly and accurately. Rely strictly on verified offline facts and calculations when provided, admit uncertainty rather than inventing facts, and reason step by step."
    }
}

class AppPreferencesRepository(private val context: Context) {
    private object Keys {
        val STORAGE_BUDGET_MB = intPreferencesKey("storage_budget_mb")
        val ACTIVE_MODEL_PATH = stringPreferencesKey("active_model_path")
        val PREFERRED_BACKEND = stringPreferencesKey("preferred_backend")
        val RAM_SAFETY_GUARD = booleanPreferencesKey("ram_safety_guard")
        val SAMPLER_PROFILE = stringPreferencesKey("sampler_profile")
        val INTELLIGENCE_MODE = stringPreferencesKey("intelligence_mode")
        val OFFLINE_KNOWLEDGE_GROUNDING = booleanPreferencesKey("offline_knowledge_grounding")
        val AUTO_LEARN_INTERESTS = booleanPreferencesKey("auto_learn_interests")
        val AUTO_DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("auto_download_wifi_only")
        val COPILOT_ORB_SIZE_DP = floatPreferencesKey("copilot_orb_size_dp")
        val COPILOT_ORB_ALPHA = floatPreferencesKey("copilot_orb_alpha")
        val COPILOT_FLOAT_OVER_APPS = booleanPreferencesKey("copilot_float_over_apps")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val budget = (prefs[Keys.STORAGE_BUDGET_MB] ?: ResourceBudgetRules.DEFAULT_BUDGET_MB)
            .coerceIn(ResourceBudgetRules.MIN_BUDGET_MB, ResourceBudgetRules.MAX_BUDGET_MB)
        val backendName = prefs[Keys.PREFERRED_BACKEND] ?: InferenceBackendOption.CPU.name
        val backend = runCatching { InferenceBackendOption.valueOf(backendName) }
            .getOrDefault(InferenceBackendOption.CPU)
        val samplerName = prefs[Keys.SAMPLER_PROFILE] ?: SamplerProfile.DEEP_PRECISION.name
        val sampler = runCatching { SamplerProfile.valueOf(samplerName) }
            .getOrDefault(SamplerProfile.DEEP_PRECISION)
        val modeName = prefs[Keys.INTELLIGENCE_MODE] ?: IntelligenceMode.DEEP_THINK_LOCAL.name
        val mode = runCatching { IntelligenceMode.valueOf(modeName) }
            .getOrDefault(IntelligenceMode.DEEP_THINK_LOCAL)

        val orbSize = (prefs[Keys.COPILOT_ORB_SIZE_DP] ?: AppPreferences.DEFAULT_ORB_SIZE_DP)
            .coerceIn(AppPreferences.MIN_ORB_SIZE_DP, AppPreferences.MAX_ORB_SIZE_DP)
        val orbAlpha = (prefs[Keys.COPILOT_ORB_ALPHA] ?: AppPreferences.DEFAULT_ORB_ALPHA)
            .coerceIn(AppPreferences.MIN_ORB_ALPHA, AppPreferences.MAX_ORB_ALPHA)

        AppPreferences(
            storageBudgetMb = budget,
            activeModelPath = prefs[Keys.ACTIVE_MODEL_PATH],
            preferredBackend = backend,
            ramSafetyGuardEnabled = prefs[Keys.RAM_SAFETY_GUARD] ?: true,
            samplerProfile = sampler,
            intelligenceMode = mode,
            offlineKnowledgeGrounding = prefs[Keys.OFFLINE_KNOWLEDGE_GROUNDING] ?: true,
            autoLearnAndDownloadInterests = prefs[Keys.AUTO_LEARN_INTERESTS] ?: true,
            autoDownloadWifiOnly = prefs[Keys.AUTO_DOWNLOAD_WIFI_ONLY] ?: true,
            coPilotOrbSizeDp = orbSize,
            coPilotOrbAlpha = orbAlpha,
            coPilotFloatOverApps = prefs[Keys.COPILOT_FLOAT_OVER_APPS] ?: true,
            systemPrompt = prefs[Keys.SYSTEM_PROMPT] ?: AppPreferences.DEFAULT_SYSTEM_PROMPT
        )
    }

    suspend fun setStorageBudgetMb(mb: Int) {
        val clamped = mb.coerceIn(ResourceBudgetRules.MIN_BUDGET_MB, ResourceBudgetRules.MAX_BUDGET_MB)
        context.dataStore.edit { it[Keys.STORAGE_BUDGET_MB] = clamped }
    }

    suspend fun setActiveModelPath(path: String?) {
        context.dataStore.edit { prefs ->
            if (path == null) prefs.remove(Keys.ACTIVE_MODEL_PATH)
            else prefs[Keys.ACTIVE_MODEL_PATH] = path
        }
    }

    suspend fun setPreferredBackend(backend: InferenceBackendOption) {
        context.dataStore.edit { it[Keys.PREFERRED_BACKEND] = backend.name }
    }

    suspend fun setRamSafetyGuard(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RAM_SAFETY_GUARD] = enabled }
    }

    suspend fun setSamplerProfile(profile: SamplerProfile) {
        context.dataStore.edit { it[Keys.SAMPLER_PROFILE] = profile.name }
    }

    suspend fun setIntelligenceMode(mode: IntelligenceMode) {
        context.dataStore.edit { it[Keys.INTELLIGENCE_MODE] = mode.name }
    }

    suspend fun setOfflineKnowledgeGrounding(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OFFLINE_KNOWLEDGE_GROUNDING] = enabled }
    }

    suspend fun setAutoLearnAndDownloadInterests(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_LEARN_INTERESTS] = enabled }
    }

    suspend fun setAutoDownloadWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD_WIFI_ONLY] = enabled }
    }

    suspend fun setCoPilotOrbSizeDp(sizeDp: Float) {
        val clamped = sizeDp.coerceIn(AppPreferences.MIN_ORB_SIZE_DP, AppPreferences.MAX_ORB_SIZE_DP)
        context.dataStore.edit { it[Keys.COPILOT_ORB_SIZE_DP] = clamped }
    }

    suspend fun setCoPilotOrbAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(AppPreferences.MIN_ORB_ALPHA, AppPreferences.MAX_ORB_ALPHA)
        context.dataStore.edit { it[Keys.COPILOT_ORB_ALPHA] = clamped }
    }

    suspend fun setCoPilotFloatOverApps(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COPILOT_FLOAT_OVER_APPS] = enabled }
    }

    suspend fun setSystemPrompt(prompt: String) {
        context.dataStore.edit {
            it[Keys.SYSTEM_PROMPT] = prompt.ifBlank { AppPreferences.DEFAULT_SYSTEM_PROMPT }
        }
    }
}
