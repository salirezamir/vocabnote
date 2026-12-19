package com.example.data.settings

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AnkiStudyScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vocabSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "vocab_notebook_settings"
)

enum class VoicePriority(val label: String) {
    DICTIONARY_FIRST("Dictionary Audio first, then Voice TTS"),
    ALWAYS_TTS("Always Android Voice TTS")
}

enum class AiModelOption(val modelId: String, val label: String) {
    HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen (Recommended)"),
    FLASH_LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Ultra Fast)");

    companion object {
        fun fromId(id: String?): AiModelOption =
            entries.firstOrNull { it.modelId == id } ?: HYDROGEN
    }
}

@Immutable
data class AppSettings(
    val darkMode: Boolean = false,
    val offlineModeEnabled: Boolean = false,
    val useLongmanOfflineDb: Boolean = false,
    val longmanDbFileName: String = "",
    val longmanDbEntryCount: Int = 0,
    val longmanDbSizeBytes: Long = 0L,
    val longmanDbIndexed: Boolean = false,
    val useFreeDictionaryApi: Boolean = true,
    val useDatamuseApi: Boolean = true,
    val customDictionaryUrl: String = "",
    val enableAiSmartFill: Boolean = true,
    val aiModel: AiModelOption = AiModelOption.HYDROGEN,
    val customOpenAiEndpoint: String = "",
    val customOpenAiKey: String = "",
    val autoLookupOnAdd: Boolean = true,
    val voicePriority: VoicePriority = VoicePriority.DICTIONARY_FIRST,
    val ttsVoiceName: String = "",
    val ttsSpeechRate: Float = 1.0f,
    val customTtsUrl: String = "",
    val customTtsKey: String = "",
    val enableSupabaseSync: Boolean = false,
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val studySessionSize: Int = AnkiStudyScheduler.DEFAULT_SESSION_SIZE,
    val studyMasteredPercent: Int = AnkiStudyScheduler.DEFAULT_MASTERED_PERCENT
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val OFFLINE_MODE_ENABLED = booleanPreferencesKey("offline_mode_enabled")
        val USE_LONGMAN_OFFLINE_DB = booleanPreferencesKey("use_longman_offline_db")
        val LONGMAN_DB_FILE_NAME = stringPreferencesKey("longman_db_file_name")
        val LONGMAN_DB_ENTRY_COUNT = intPreferencesKey("longman_db_entry_count")
        val LONGMAN_DB_SIZE_BYTES = longPreferencesKey("longman_db_size_bytes")
        val LONGMAN_DB_INDEXED = booleanPreferencesKey("longman_db_indexed")
        val USE_FREE_DICTIONARY = booleanPreferencesKey("use_free_dictionary")
        val USE_DATAMUSE = booleanPreferencesKey("use_datamuse")
        val CUSTOM_DICT_URL = stringPreferencesKey("custom_dict_url")
        val ENABLE_AI_SMART_FILL = booleanPreferencesKey("enable_ai_smart_fill")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val CUSTOM_OPENAI_ENDPOINT = stringPreferencesKey("custom_openai_endpoint")
        val CUSTOM_OPENAI_KEY = stringPreferencesKey("custom_openai_key")
        val AUTO_LOOKUP_ON_ADD = booleanPreferencesKey("auto_lookup_on_add")
        val VOICE_PRIORITY = stringPreferencesKey("voice_priority")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val CUSTOM_TTS_URL = stringPreferencesKey("custom_tts_url")
        val CUSTOM_TTS_KEY = stringPreferencesKey("custom_tts_key")
        val ENABLE_SUPABASE_SYNC = booleanPreferencesKey("enable_supabase_sync")
        val SUPABASE_URL = stringPreferencesKey("supabase_url")
        val SUPABASE_ANON_KEY = stringPreferencesKey("supabase_anon_key")
        val STUDY_SESSION_SIZE = intPreferencesKey("study_session_size")
        val STUDY_MASTERED_PERCENT = intPreferencesKey("study_mastered_percent")
    }

    private val themeSyncPrefs by lazy {
        context.applicationContext.getSharedPreferences(THEME_SYNC_PREFS, Context.MODE_PRIVATE)
    }

    fun hasCachedDarkMode(): Boolean = themeSyncPrefs.contains(KEY_CACHED_DARK_MODE)

    fun readCachedDarkMode(defaultValue: Boolean = false): Boolean =
        themeSyncPrefs.getBoolean(KEY_CACHED_DARK_MODE, defaultValue)

    private fun writeCachedDarkMode(darkMode: Boolean) {
        if (!themeSyncPrefs.contains(KEY_CACHED_DARK_MODE) ||
            themeSyncPrefs.getBoolean(KEY_CACHED_DARK_MODE, !darkMode) != darkMode
        ) {
            themeSyncPrefs.edit().putBoolean(KEY_CACHED_DARK_MODE, darkMode).apply()
        }
    }

    fun readCachedOfflineMode(defaultValue: Boolean = false): Boolean =
        themeSyncPrefs.getBoolean(KEY_CACHED_OFFLINE_MODE, defaultValue)

    private fun writeCachedOfflineMode(offlineMode: Boolean) {
        if (!themeSyncPrefs.contains(KEY_CACHED_OFFLINE_MODE) ||
            themeSyncPrefs.getBoolean(KEY_CACHED_OFFLINE_MODE, !offlineMode) != offlineMode
        ) {
            themeSyncPrefs.edit().putBoolean(KEY_CACHED_OFFLINE_MODE, offlineMode).apply()
        }
    }

    val settingsFlow: Flow<AppSettings> = context.vocabSettingsStore.data.map { prefs ->
        val darkMode = prefs[Keys.DARK_MODE] ?: false
        val offlineMode = prefs[Keys.OFFLINE_MODE_ENABLED] ?: false
        writeCachedDarkMode(darkMode)
        writeCachedOfflineMode(offlineMode)
        AppSettings(
            darkMode = darkMode,
            offlineModeEnabled = offlineMode,
            useLongmanOfflineDb = prefs[Keys.USE_LONGMAN_OFFLINE_DB] ?: false,
            longmanDbFileName = prefs[Keys.LONGMAN_DB_FILE_NAME].orEmpty(),
            longmanDbEntryCount = prefs[Keys.LONGMAN_DB_ENTRY_COUNT] ?: 0,
            longmanDbSizeBytes = prefs[Keys.LONGMAN_DB_SIZE_BYTES] ?: 0L,
            longmanDbIndexed = prefs[Keys.LONGMAN_DB_INDEXED] ?: false,
            useFreeDictionaryApi = prefs[Keys.USE_FREE_DICTIONARY] ?: true,
            useDatamuseApi = prefs[Keys.USE_DATAMUSE] ?: true,
            customDictionaryUrl = prefs[Keys.CUSTOM_DICT_URL].orEmpty(),
            enableAiSmartFill = prefs[Keys.ENABLE_AI_SMART_FILL] ?: true,
            aiModel = AiModelOption.fromId(prefs[Keys.AI_MODEL]),
            customOpenAiEndpoint = prefs[Keys.CUSTOM_OPENAI_ENDPOINT].orEmpty(),
            customOpenAiKey = prefs[Keys.CUSTOM_OPENAI_KEY].orEmpty(),
            autoLookupOnAdd = prefs[Keys.AUTO_LOOKUP_ON_ADD] ?: true,
            voicePriority = VoicePriority.entries.firstOrNull {
                it.name == prefs[Keys.VOICE_PRIORITY]
            } ?: VoicePriority.DICTIONARY_FIRST,
            ttsVoiceName = prefs[Keys.TTS_VOICE_NAME].orEmpty(),
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.5f, 1.5f),
            customTtsUrl = prefs[Keys.CUSTOM_TTS_URL].orEmpty(),
            customTtsKey = prefs[Keys.CUSTOM_TTS_KEY].orEmpty(),
            enableSupabaseSync = prefs[Keys.ENABLE_SUPABASE_SYNC] ?: false,
            supabaseUrl = prefs[Keys.SUPABASE_URL].orEmpty(),
            supabaseAnonKey = prefs[Keys.SUPABASE_ANON_KEY].orEmpty(),
            studySessionSize = (prefs[Keys.STUDY_SESSION_SIZE] ?: AnkiStudyScheduler.DEFAULT_SESSION_SIZE)
                .coerceIn(AnkiStudyScheduler.MIN_SESSION_SIZE, AnkiStudyScheduler.MAX_SESSION_SIZE),
            studyMasteredPercent = (prefs[Keys.STUDY_MASTERED_PERCENT] ?: AnkiStudyScheduler.DEFAULT_MASTERED_PERCENT)
                .coerceIn(AnkiStudyScheduler.MIN_MASTERED_PERCENT, AnkiStudyScheduler.MAX_MASTERED_PERCENT)
        )
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.vocabSettingsStore.edit { prefs ->
            val current = AppSettings(
                darkMode = prefs[Keys.DARK_MODE] ?: false,
                offlineModeEnabled = prefs[Keys.OFFLINE_MODE_ENABLED] ?: false,
                useLongmanOfflineDb = prefs[Keys.USE_LONGMAN_OFFLINE_DB] ?: false,
                longmanDbFileName = prefs[Keys.LONGMAN_DB_FILE_NAME].orEmpty(),
                longmanDbEntryCount = prefs[Keys.LONGMAN_DB_ENTRY_COUNT] ?: 0,
                longmanDbSizeBytes = prefs[Keys.LONGMAN_DB_SIZE_BYTES] ?: 0L,
                longmanDbIndexed = prefs[Keys.LONGMAN_DB_INDEXED] ?: false,
                useFreeDictionaryApi = prefs[Keys.USE_FREE_DICTIONARY] ?: true,
                useDatamuseApi = prefs[Keys.USE_DATAMUSE] ?: true,
                customDictionaryUrl = prefs[Keys.CUSTOM_DICT_URL].orEmpty(),
                enableAiSmartFill = prefs[Keys.ENABLE_AI_SMART_FILL] ?: true,
                aiModel = AiModelOption.fromId(prefs[Keys.AI_MODEL]),
                customOpenAiEndpoint = prefs[Keys.CUSTOM_OPENAI_ENDPOINT].orEmpty(),
                customOpenAiKey = prefs[Keys.CUSTOM_OPENAI_KEY].orEmpty(),
                autoLookupOnAdd = prefs[Keys.AUTO_LOOKUP_ON_ADD] ?: true,
                voicePriority = VoicePriority.entries.firstOrNull {
                    it.name == prefs[Keys.VOICE_PRIORITY]
                } ?: VoicePriority.DICTIONARY_FIRST,
                ttsVoiceName = prefs[Keys.TTS_VOICE_NAME].orEmpty(),
                ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.5f, 1.5f),
                customTtsUrl = prefs[Keys.CUSTOM_TTS_URL].orEmpty(),
                customTtsKey = prefs[Keys.CUSTOM_TTS_KEY].orEmpty(),
                enableSupabaseSync = prefs[Keys.ENABLE_SUPABASE_SYNC] ?: false,
                supabaseUrl = prefs[Keys.SUPABASE_URL].orEmpty(),
                supabaseAnonKey = prefs[Keys.SUPABASE_ANON_KEY].orEmpty(),
                studySessionSize = (prefs[Keys.STUDY_SESSION_SIZE] ?: AnkiStudyScheduler.DEFAULT_SESSION_SIZE)
                    .coerceIn(AnkiStudyScheduler.MIN_SESSION_SIZE, AnkiStudyScheduler.MAX_SESSION_SIZE),
                studyMasteredPercent = (prefs[Keys.STUDY_MASTERED_PERCENT] ?: AnkiStudyScheduler.DEFAULT_MASTERED_PERCENT)
                    .coerceIn(AnkiStudyScheduler.MIN_MASTERED_PERCENT, AnkiStudyScheduler.MAX_MASTERED_PERCENT)
            )
            val updated = transform(current)
            writeCachedDarkMode(updated.darkMode)
            writeCachedOfflineMode(updated.offlineModeEnabled)
            prefs[Keys.DARK_MODE] = updated.darkMode
            prefs[Keys.OFFLINE_MODE_ENABLED] = updated.offlineModeEnabled
            prefs[Keys.USE_LONGMAN_OFFLINE_DB] = updated.useLongmanOfflineDb
            prefs[Keys.LONGMAN_DB_FILE_NAME] = updated.longmanDbFileName.trim()
            prefs[Keys.LONGMAN_DB_ENTRY_COUNT] = updated.longmanDbEntryCount.coerceAtLeast(0)
            prefs[Keys.LONGMAN_DB_SIZE_BYTES] = updated.longmanDbSizeBytes.coerceAtLeast(0L)
            prefs[Keys.LONGMAN_DB_INDEXED] = updated.longmanDbIndexed
            prefs[Keys.USE_FREE_DICTIONARY] = updated.useFreeDictionaryApi
            prefs[Keys.USE_DATAMUSE] = updated.useDatamuseApi
            prefs[Keys.CUSTOM_DICT_URL] = updated.customDictionaryUrl.trim()
            prefs[Keys.ENABLE_AI_SMART_FILL] = updated.enableAiSmartFill
            prefs[Keys.AI_MODEL] = updated.aiModel.modelId
            prefs[Keys.CUSTOM_OPENAI_ENDPOINT] = updated.customOpenAiEndpoint.trim()
            prefs[Keys.CUSTOM_OPENAI_KEY] = updated.customOpenAiKey.trim()
            prefs[Keys.AUTO_LOOKUP_ON_ADD] = updated.autoLookupOnAdd
            prefs[Keys.VOICE_PRIORITY] = updated.voicePriority.name
            prefs[Keys.TTS_VOICE_NAME] = updated.ttsVoiceName
            prefs[Keys.TTS_SPEECH_RATE] = updated.ttsSpeechRate.coerceIn(0.5f, 1.5f)
            prefs[Keys.CUSTOM_TTS_URL] = updated.customTtsUrl.trim()
            prefs[Keys.CUSTOM_TTS_KEY] = updated.customTtsKey.trim()
            prefs[Keys.ENABLE_SUPABASE_SYNC] = updated.enableSupabaseSync
            prefs[Keys.SUPABASE_URL] = updated.supabaseUrl.trim()
            prefs[Keys.SUPABASE_ANON_KEY] = updated.supabaseAnonKey.trim()
            prefs[Keys.STUDY_SESSION_SIZE] = updated.studySessionSize
                .coerceIn(AnkiStudyScheduler.MIN_SESSION_SIZE, AnkiStudyScheduler.MAX_SESSION_SIZE)
            prefs[Keys.STUDY_MASTERED_PERCENT] = updated.studyMasteredPercent
                .coerceIn(AnkiStudyScheduler.MIN_MASTERED_PERCENT, AnkiStudyScheduler.MAX_MASTERED_PERCENT)
        }
    }

    suspend fun clearAllKeys() {
        context.vocabSettingsStore.edit { prefs ->
            prefs[Keys.CUSTOM_OPENAI_KEY] = ""
            prefs[Keys.CUSTOM_TTS_KEY] = ""
            prefs[Keys.SUPABASE_ANON_KEY] = ""
        }
    }

    companion object {
        private const val THEME_SYNC_PREFS = "vocab_theme_sync"
        private const val KEY_CACHED_DARK_MODE = "dark_mode"
        private const val KEY_CACHED_OFFLINE_MODE = "offline_mode_enabled"
    }
}
