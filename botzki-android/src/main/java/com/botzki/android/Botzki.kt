package com.botzki.android

import android.content.Context
import com.botzki.android.network.BotzkiClient
import com.botzki.android.state.BotzkiChatController
import com.botzki.android.storage.BotzkiStorageAdapter
import com.botzki.android.storage.InMemoryStorageAdapter
import com.botzki.android.storage.SessionManager
import com.botzki.android.storage.SharedPreferencesStorageAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Main entry point for the Botzki Android SDK.
 *
 * Initialize once in your `Application.onCreate()` or main `Activity`:
 * ```kotlin
 * Botzki.initialize(
 *     context = applicationContext,
 *     config = BotzkiConfig(
 *         botId = "YOUR_BOT_ID",
 *         publishableKey = "botz_pk_live_..."
 *     )
 * )
 * ```
 */
object Botzki {
    @Volatile
    private var _config: BotzkiConfig? = null

    @Volatile
    private var _client: BotzkiClient? = null

    @Volatile
    private var _storage: BotzkiStorageAdapter? = null

    val isInitialized: Boolean
        get() = _config != null && _client != null

    val config: BotzkiConfig
        get() = _config ?: throw BotzkiConfigException(
            "Botzki SDK is not initialized. Call Botzki.initialize(context, config) first."
        )

    val client: BotzkiClient
        get() = _client ?: throw BotzkiConfigException(
            "Botzki SDK is not initialized. Call Botzki.initialize(context, config) first."
        )

    val storage: BotzkiStorageAdapter
        get() = _storage ?: InMemoryStorageAdapter()

    /**
     * Initializes the global Botzki SDK singleton. Safe to call multiple times to update configuration.
     */
    @Synchronized
    fun initialize(
        context: Context,
        config: BotzkiConfig,
        customStorage: BotzkiStorageAdapter? = null
    ) {
        _config = config
        _client = BotzkiClient(config)
        _storage = customStorage ?: when (config.sessionPersistence) {
            SessionPersistence.LOCAL -> SharedPreferencesStorageAdapter(context.applicationContext)
            SessionPersistence.NONE -> InMemoryStorageAdapter()
        }
    }

    /**
     * Creates a stateful [BotzkiChatController] backed by the initialized SDK configuration.
     */
    fun createChatController(
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        defaultMessage: String? = null
    ): BotzkiChatController {
        val cfg = config
        val sessionManager = SessionManager(cfg, storage)
        return BotzkiChatController(
            client = client,
            sessionManager = sessionManager,
            scope = scope,
            defaultMessage = defaultMessage
        )
    }
}
