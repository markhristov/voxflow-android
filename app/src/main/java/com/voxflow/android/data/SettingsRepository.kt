package com.voxflow.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxflow.android.domain.DictationLanguage
import com.voxflow.android.domain.LlmBackendPreference
import com.voxflow.android.domain.RefinementMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voxFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "voxflow_settings")

data class UserSettings(
    val activeAsrModelId: String = "sherpa-parakeet-tdt-v3-int8",
    val activeLanguage: DictationLanguage = DictationLanguage.ENGLISH,
    val activeLlmModelId: String = "qwen3-1.7b-litertlm",
    val importedLlmPath: String? = null,
    val refinementMode: RefinementMode = RefinementMode.CLEAN,
    val llmBackend: LlmBackendPreference = LlmBackendPreference.GPU,
    val autoRefineOnStop: Boolean = true,
    val showLatencyHud: Boolean = true,
    val customGlossary: List<String> = DEFAULT_GLOSSARY
) {
    companion object {
        val DEFAULT_GLOSSARY = listOf(
            "Kotlin",
            "Jetpack Compose",
            "LiteRT-LM",
            "Moonshine",
            "FastAPI",
            "PyTorch",
            "Snapdragon"
        )
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_ASR_MODEL = stringPreferencesKey("active_asr_model")
        val ACTIVE_LANGUAGE = stringPreferencesKey("active_language")
        val ACTIVE_LLM_MODEL = stringPreferencesKey("active_llm_model")
        val IMPORTED_LLM_PATH = stringPreferencesKey("imported_llm_path")
        val REFINEMENT_MODE = stringPreferencesKey("refinement_mode")
        val LLM_BACKEND = stringPreferencesKey("llm_backend")
        val AUTO_REFINE = booleanPreferencesKey("auto_refine")
        val SHOW_LATENCY_HUD = booleanPreferencesKey("show_latency_hud")
        val GLOSSARY = stringSetPreferencesKey("custom_glossary")
    }

    val settingsFlow: Flow<UserSettings> = context.voxFlowDataStore.data.map { prefs ->
        val mode = prefs[Keys.REFINEMENT_MODE]
            ?.let { runCatching { RefinementMode.valueOf(it) }.getOrNull() }
            ?: RefinementMode.CLEAN
        val backend = prefs[Keys.LLM_BACKEND]
            ?.let { runCatching { LlmBackendPreference.valueOf(it) }.getOrNull() }
            ?: LlmBackendPreference.GPU
        val glossary = prefs[Keys.GLOSSARY]?.toList()?.sorted()
            ?: UserSettings.DEFAULT_GLOSSARY

        val language = prefs[Keys.ACTIVE_LANGUAGE]
            ?.let { runCatching { DictationLanguage.valueOf(it) }.getOrNull() }
            ?: DictationLanguage.ENGLISH

        UserSettings(
            activeAsrModelId = prefs[Keys.ACTIVE_ASR_MODEL] ?: "sherpa-parakeet-tdt-v3-int8",
            activeLanguage = language,
            activeLlmModelId = prefs[Keys.ACTIVE_LLM_MODEL] ?: "qwen3-1.7b-litertlm",
            importedLlmPath = prefs[Keys.IMPORTED_LLM_PATH],
            refinementMode = mode,
            llmBackend = backend,
            autoRefineOnStop = prefs[Keys.AUTO_REFINE] ?: true,
            showLatencyHud = prefs[Keys.SHOW_LATENCY_HUD] ?: true,
            customGlossary = glossary
        )
    }

    suspend fun setActiveAsrModel(id: String) {
        context.voxFlowDataStore.edit { it[Keys.ACTIVE_ASR_MODEL] = id }
    }

    suspend fun setActiveLanguage(language: DictationLanguage, asrModelId: String) {
        context.voxFlowDataStore.edit {
            it[Keys.ACTIVE_LANGUAGE] = language.name
            it[Keys.ACTIVE_ASR_MODEL] = asrModelId
        }
    }

    suspend fun setActiveLlmModel(id: String) {
        context.voxFlowDataStore.edit {
            it[Keys.ACTIVE_LLM_MODEL] = id
            it.remove(Keys.IMPORTED_LLM_PATH)
        }
    }

    suspend fun setImportedLlmPath(path: String) {
        context.voxFlowDataStore.edit {
            it[Keys.ACTIVE_LLM_MODEL] = "imported-local"
            it[Keys.IMPORTED_LLM_PATH] = path
        }
    }

    suspend fun setRefinementMode(mode: RefinementMode) {
        context.voxFlowDataStore.edit { it[Keys.REFINEMENT_MODE] = mode.name }
    }

    suspend fun setLlmBackend(backend: LlmBackendPreference) {
        context.voxFlowDataStore.edit { it[Keys.LLM_BACKEND] = backend.name }
    }

    suspend fun setAutoRefineOnStop(enabled: Boolean) {
        context.voxFlowDataStore.edit { it[Keys.AUTO_REFINE] = enabled }
    }

    suspend fun setShowLatencyHud(show: Boolean) {
        context.voxFlowDataStore.edit { it[Keys.SHOW_LATENCY_HUD] = show }
    }

    suspend fun setGlossary(terms: List<String>) {
        context.voxFlowDataStore.edit {
            it[Keys.GLOSSARY] = terms.map { t -> t.trim() }.filter { t -> t.isNotEmpty() }.toSet()
        }
    }
}
