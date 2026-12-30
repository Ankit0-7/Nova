package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.novaPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "nova_settings")

enum class ThemeMode(val label: String) {
    DARK("Cosmic Dark"),
    LIGHT("Celestial Light"),
    SYSTEM("System Default"),
}

enum class LanguageMode(val label: String, val badge: String) {
    AUTO("Auto (En / Hi / Hinglish)", "Auto"),
    ENGLISH("English", "EN"),
    HINGLISH("Hinglish", "HI-EN"),
    HINDI("हिन्दी (Hindi)", "हिन्दी"),
}

enum class NovaPersonality(val label: String, val description: String) {
    FRIENDLY("Friendly & Natural", "Warm, supportive, and easygoing"),
    WITTY("Funny & Witty", "Smart answers with playful humor"),
    STUDY("Study Coach", "Step-by-step explanations for exams"),
    CODING("Coding Mentor", "Clean code, debugging, and architecture"),
    CONCISE("Sharp & Concise", "Quick, straight-to-the-point replies"),
}

enum class VoiceLocaleOption(val label: String, val bcp47Tag: String) {
    AUTO("Auto-detect", ""),
    EN_IN("English (India)", "en-IN"),
    EN_US("English (US)", "en-US"),
    HI_IN("हिन्दी (India)", "hi-IN"),
}

data class NovaSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val personality: NovaPersonality = NovaPersonality.FRIENDLY,
    val autoSpeak: Boolean = false,
    val speechRate: Float = 1.0f,
    val voiceLocale: VoiceLocaleOption = VoiceLocaleOption.AUTO,
    val memoryEnabled: Boolean = true,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val PERSONALITY = stringPreferencesKey("personality")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val VOICE_LOCALE = stringPreferencesKey("voice_locale")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
    }

    val settingsFlow: Flow<NovaSettings> = context.novaPrefsStore.data
        .catch { e ->
            if (e is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw e
            }
        }
        .map { prefs ->
            NovaSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DARK,
                languageMode = prefs[Keys.LANGUAGE_MODE]?.let { runCatching { LanguageMode.valueOf(it) }.getOrNull() }
                    ?: LanguageMode.AUTO,
                personality = prefs[Keys.PERSONALITY]?.let { runCatching { NovaPersonality.valueOf(it) }.getOrNull() }
                    ?: NovaPersonality.FRIENDLY,
                autoSpeak = prefs[Keys.AUTO_SPEAK] ?: false,
                speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.8f),
                voiceLocale = prefs[Keys.VOICE_LOCALE]?.let { runCatching { VoiceLocaleOption.valueOf(it) }.getOrNull() }
                    ?: VoiceLocaleOption.AUTO,
                memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.novaPrefsStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.novaPrefsStore.edit { it[Keys.LANGUAGE_MODE] = mode.name }
    }

    suspend fun setPersonality(personality: NovaPersonality) {
        context.novaPrefsStore.edit { it[Keys.PERSONALITY] = personality.name }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.novaPrefsStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.novaPrefsStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun setVoiceLocale(locale: VoiceLocaleOption) {
        context.novaPrefsStore.edit { it[Keys.VOICE_LOCALE] = locale.name }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.novaPrefsStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun resetAll() {
        context.novaPrefsStore.edit { it.clear() }
    }
}
