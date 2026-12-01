package com.botzki.android.storage

import android.content.Context
import android.content.SharedPreferences
import com.botzki.android.BotzkiConfig
import com.botzki.android.SessionPersistence
import com.botzki.android.model.BotzkiMessage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Pluggable key-value storage interface for persisting session IDs and chat messages.
 */
interface BotzkiStorageAdapter {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/**
 * Thread-safe in-memory storage used when [SessionPersistence.NONE] is configured or in unit tests.
 */
class InMemoryStorageAdapter : BotzkiStorageAdapter {
    private val map = ConcurrentHashMap<String, String>()

    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) {
        map[key] = value
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}

/**
 * Android [SharedPreferences]-backed storage adapter for persisting conversations across app restarts.
 */
class SharedPreferencesStorageAdapter(
    context: Context,
    prefsName: String = "botzki_android_sdk_prefs"
) : BotzkiStorageAdapter {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/**
 * Manages scoped session IDs, TTL expiration, and message history persistence.
 */
class SessionManager(
    private val config: BotzkiConfig,
    private val storage: BotzkiStorageAdapter,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val prefix: String = buildString {
        val custom = config.storageKey?.trim()
        if (!custom.isNullOrEmpty()) {
            append(custom)
        } else {
            append("botzki_${config.botId}")
            val uid = config.userId ?: config.user?.userId
            if (!uid.isNullOrBlank()) {
                append("_${uid.trim()}")
            }
        }
    }

    private val sessionKey = "${prefix}_active_session_id"
    private val lastActiveKey = "${prefix}_last_active_at"

    fun getOrCreateSessionId(): String {
        val explicit = config.defaultSessionId?.trim()
        if (!explicit.isNullOrEmpty()) {
            return explicit
        }

        if (config.sessionPersistence == SessionPersistence.NONE) {
            return generateSessionId()
        }

        val existing = storage.getString(sessionKey)
        val lastActive = storage.getString(lastActiveKey)?.toLongOrNull() ?: 0L
        val ttlMs = config.sessionTtlHours.toLong() * 3_600_000L

        if (!existing.isNullOrBlank()) {
            if (ttlMs > 0 && lastActive > 0 && (clock() - lastActive) > ttlMs) {
                // Expired: rotate to a fresh session
                return startNewSession()
            }
            touchSession()
            return existing
        }

        val created = generateSessionId()
        storage.putString(sessionKey, created)
        touchSession()
        return created
    }

    fun startNewSession(): String {
        val nextId = generateSessionId()
        if (config.sessionPersistence == SessionPersistence.LOCAL) {
            storage.putString(sessionKey, nextId)
            touchSession()
        }
        return nextId
    }

    fun touchSession() {
        if (config.sessionPersistence == SessionPersistence.LOCAL) {
            storage.putString(lastActiveKey, clock().toString())
        }
    }

    fun loadMessages(sessionId: String): List<BotzkiMessage> {
        if (config.sessionPersistence == SessionPersistence.NONE) return emptyList()
        val raw = storage.getString("${prefix}_messages_$sessionId") ?: return emptyList()
        return try {
            json.decodeFromString<List<BotzkiMessage>>(raw).map { it.copy(isStreaming = false) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMessages(sessionId: String, messages: List<BotzkiMessage>) {
        if (config.sessionPersistence == SessionPersistence.NONE) return
        try {
            // Avoid persisting huge inline base64 blobs repeatedly if unnecessary, keep bounded history
            val bounded = messages.takeLast(100)
            storage.putString("${prefix}_messages_$sessionId", json.encodeToString(bounded))
            touchSession()
        } catch (_: Exception) {
            // Ignore serialization/storage quota errors gracefully
        }
    }

    fun clearMessages(sessionId: String) {
        storage.remove("${prefix}_messages_$sessionId")
    }

    companion object {
        fun generateSessionId(): String = "sess_${UUID.randomUUID()}"
    }
}
