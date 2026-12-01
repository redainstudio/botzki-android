package com.botzki.android

import com.botzki.android.network.BotzkiClient
import com.botzki.android.state.BotzkiChatController
import com.botzki.android.storage.InMemoryStorageAdapter
import com.botzki.android.storage.SessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BotzkiChatControllerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `sendMessage streams response and persists to session`() = runBlocking {
        // 1. getBotInfo()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"name":"Apex Bot"}"""))
        // 2. streamChat()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("data: {\"delta\":\"Welcome to Apex!\"}\n\ndata: [DONE]\n")
        )

        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            apiHost = server.url("/").toString().trimEnd('/')
        )
        val storage = InMemoryStorageAdapter()
        val sessionManager = SessionManager(config, storage)
        val controller = BotzkiChatController(BotzkiClient(config), sessionManager, this)

        withTimeout(5_000) {
            controller.uiState.first { it.botInfo != null }
        }
        controller.sendMessage("Hi")

        val state = withTimeout(5_000) {
            controller.uiState.first { !it.isStreaming && it.messages.size == 2 && it.messages[1].content.isNotBlank() }
        }

        assertFalse(state.isStreaming)
        assertEquals(2, state.messages.size)
        assertEquals("Welcome to Apex!", state.messages[1].content)
        assertTrue(sessionManager.loadMessages(state.sessionId).size == 2)
        controller.dispose()
    }

    @Test
    fun `requestHumanHandoff sets requiresEmailForHandoff on EMAIL_REQUIRED`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"name":"Apex Bot"}"""))
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"code":"EMAIL_REQUIRED","message":"Email required"}""")
        )

        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            apiHost = server.url("/").toString().trimEnd('/')
        )
        val controller = BotzkiChatController(
            BotzkiClient(config),
            SessionManager(config, InMemoryStorageAdapter()),
            this
        )

        withTimeout(5_000) {
            controller.uiState.first { it.botInfo != null }
        }
        controller.requestHumanHandoff("Need human")

        val state = withTimeout(5_000) {
            controller.uiState.first { it.requiresEmailForHandoff }
        }
        assertTrue(state.requiresEmailForHandoff)
        controller.dispose()
    }
}
