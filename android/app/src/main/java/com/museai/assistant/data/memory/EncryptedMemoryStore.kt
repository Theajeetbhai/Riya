package com.museai.assistant.data.memory

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.museai.assistant.data.model.ChatMessage
import com.museai.assistant.data.model.MuseSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Hardware-backed encrypted local store for settings, user preferences, and conversation history.
 * Uses Android Keystore MasterKey (AES256-GCM) via EncryptedSharedPreferences.
 */
class EncryptedMemoryStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        // Fallback strictly for environments without Keystore support (e.g. broken emulator images)
        context.getSharedPreferences(FILE_NAME_FALLBACK, Context.MODE_PRIVATE)
    }

    fun loadSettings(): MuseSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return MuseSettings()
        val settings = runCatching { json.decodeFromString<MuseSettings>(raw) }
            .getOrDefault(MuseSettings())
        // Purana local default saved ho to live backend par le jao (upgrade correction)
        return if (settings.backendUrl.trimEnd('/') == OLD_LOCAL_BACKEND_URL) {
            settings.copy(backendUrl = MuseSettings().backendUrl)
        } else {
            settings
        }
    }

    fun saveSettings(settings: MuseSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }

    fun loadHistory(): List<ChatMessage> {
        val settings = loadSettings()
        if (!settings.memoryEnabled) return emptyList()
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ChatMessage>>(raw) }
            .getOrDefault(emptyList())
    }

    fun saveHistory(messages: List<ChatMessage>) {
        if (!loadSettings().memoryEnabled) return
        val trimmed = messages.takeLast(MAX_STORED_MESSAGES)
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(trimmed)).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun getOrCreateSessionId(): String {
        val existing = prefs.getString(KEY_SESSION_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "muse_${System.currentTimeMillis()}"
        prefs.edit().putString(KEY_SESSION_ID, created).apply()
        return created
    }

    fun resetSessionId(): String {
        val created = "muse_${System.currentTimeMillis()}"
        prefs.edit().putString(KEY_SESSION_ID, created).apply()
        return created
    }

    companion object {
        private const val FILE_NAME = "muse_encrypted_memory"
        private const val FILE_NAME_FALLBACK = "muse_memory_local"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_SESSION_ID = "session_id"
        private const val MAX_STORED_MESSAGES = 80
        private const val OLD_LOCAL_BACKEND_URL = "http://127.0.0.1:8787"
    }
}
