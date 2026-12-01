package com.botzki.android

import com.botzki.android.network.BotzkiClient
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BotzkiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: BotzkiClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val config = BotzkiConfig(
            botId = "bot-test-1",
            publishableKey = "botz_pk_live_test",
            apiHost = server.url("/").toString().trimEnd('/')
        )
        client = BotzkiClient(config)
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `streamChat parses SSE deltas and citations`() = runTest {
        val sseBody = """
            data: {"delta":"Hello "}
            
            data: {"delta":"world!","citations":[{"documentName":"Guide.pdf"}]}
            
            data: [DONE]
        """.trimIndent()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody)
        )

        val deltas = mutableListOf<String>()
        val result = client.streamChat(
            message = "Hi",
            sessionId = "sess_1"
        ) { delta ->
            deltas.add(delta)
        }

        val recorded = server.takeRequest()
        assertEquals("Bearer botz_pk_live_test", recorded.getHeader("Authorization"))
        assertEquals("/api/v1/public/chat/bot-test-1/stream", recorded.path)
        assertEquals("Hello world!", result.resolvedText)
        assertEquals(listOf("Hello ", "world!"), deltas)
        assertEquals(1, result.citations.size)
        assertEquals("Guide.pdf", result.citations.first().displayTitle)
    }

    @Test(expected = BotzkiEmailRequiredException::class)
    fun `requestHandoff throws BotzkiEmailRequiredException on EMAIL_REQUIRED`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"code":"EMAIL_REQUIRED","message":"Email is required."}""")
        )

        client.requestHandoff(sessionId = "sess_1", reason = "Help")
    }

    @Test(expected = BotzkiVisitorBlockedException::class)
    fun `chat throws BotzkiVisitorBlockedException on 403`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error":"VISITOR_BLOCKED","message":"Blocked"}""")
        )

        client.chat(message = "Hi", sessionId = "sess_1")
    }

    @Test
    fun `getHandoffStatus returns operator and messages`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"status":"OperatorActive","ticketId":"tkt_1","assignedOperator":{"id":"op_1","name":"Alex"},"messages":[{"id":"m1","senderType":"operator","senderName":"Alex","content":"How can I help?"}]}""")
        )

        val status = client.getHandoffStatus("sess_1")
        assertEquals("OperatorActive", status.status)
        assertEquals("Alex", status.assignedOperator?.name)
        assertTrue(status.messages.isNotEmpty())
    }
}
