package com.botzki.android

import com.botzki.android.model.BotzkiUser

/**
 * Strategy for persisting chat sessions and message history on the Android device.
 */
enum class SessionPersistence {
    /** Persists active session ID and messages in SharedPreferences across app restarts. */
    LOCAL,
    /** Keeps session in memory only; cleared when the process exits. */
    NONE
}

/**
 * Visual theme mode for Botzki UI components.
 */
enum class BotzkiThemeMode {
    LIGHT,
    DARK,
    AUTO
}

/**
 * Decorative bottom edge shape for the chat header.
 */
enum class BotzkiHeaderVariant {
    WAVE,
    CURVE,
    SLANT,
    STRAIGHT,
    NONE
}

/**
 * Core configuration for initializing the Botzki Android SDK.
 *
 * @property botId Target bot UUID from the Botzki dashboard.
 * @property publishableKey Public client key (`botz_pk_live_...`). Never pass a `botz_sk_...` secret key.
 * @property apiHost Backend API base URL. Defaults to `https://api.botzki.com`.
 * @property timeoutMs HTTP request timeout in milliseconds. Defaults to 30,000 ms.
 * @property user Optional authenticated visitor profile.
 * @property userId Optional user identifier used to scope persisted chat storage per logged-in user.
 * @property sessionPersistence Persistence strategy (`LOCAL` or `NONE`). Defaults to `LOCAL`.
 * @property sessionTtlHours Session inactivity expiration in hours. Set `0` to disable expiration.
 * @property storageKey Optional custom SharedPreferences key prefix.
 * @property defaultSessionId Optional explicit session ID override.
 * @property visitorData Custom CRM metadata attributes sent with chats and human handoff tickets.
 * @property tags Conversation tags attached to escalated tickets.
 */
data class BotzkiConfig(
    val botId: String,
    val publishableKey: String,
    val apiHost: String = "https://api.botzki.com",
    val timeoutMs: Long = 30_000L,
    val user: BotzkiUser? = null,
    val userId: String? = null,
    val sessionPersistence: SessionPersistence = SessionPersistence.LOCAL,
    val sessionTtlHours: Int = 24,
    val storageKey: String? = null,
    val defaultSessionId: String? = null,
    val visitorData: Map<String, String> = emptyMap(),
    val tags: List<String> = emptyList(),
    val enableVoiceCall: Boolean = true
) {
    init {
        if (botId.isBlank()) {
            throw BotzkiConfigException("`botId` is required to initialize Botzki SDK.")
        }
        if (publishableKey.isBlank()) {
            throw BotzkiConfigException("`publishableKey` is required to initialize Botzki SDK.")
        }
        if (publishableKey.trim().startsWith("botz_sk_")) {
            throw BotzkiSecurityException(
                "[Botzki Security Alert]: You passed a Secret Key (`botz_sk_...`) in an Android client app. " +
                    "Secret Keys must only be used on backend servers. Use your Publishable Key (`botz_pk_...`) instead."
            )
        }
    }

    val normalizedApiHost: String
        get() = apiHost.trim().trimEnd('/')
}
