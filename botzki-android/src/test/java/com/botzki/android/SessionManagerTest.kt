package com.botzki.android

import com.botzki.android.model.BotzkiMessage
import com.botzki.android.model.MessageRole
import com.botzki.android.storage.InMemoryStorageAdapter
import com.botzki.android.storage.SessionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionManagerTest {

    @Test
    fun `scopes storage prefix by botId and userId`() {
        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            userId = "user-99"
        )
        val manager = SessionManager(config, InMemoryStorageAdapter())
        assertEquals("botzki_bot-1_user-99", manager.prefix)
    }

    @Test
    fun `persists and restores messages in LOCAL mode and resets streaming flag`() {
        val storage = InMemoryStorageAdapter()
        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            sessionPersistence = SessionPersistence.LOCAL
        )
        val manager = SessionManager(config, storage)
        val sid = manager.getOrCreateSessionId()

        manager.saveMessages(
            sid,
            listOf(
                BotzkiMessage(id = "1", role = MessageRole.USER, content = "Hi"),
                BotzkiMessage(id = "2", role = MessageRole.ASSISTANT, content = "Hello!", isStreaming = true)
            )
        )

        val restored = manager.loadMessages(sid)
        assertEquals(2, restored.size)
        assertEquals(false, restored[1].isStreaming)
    }

    @Test
    fun `rotates session when TTL expires`() {
        val storage = InMemoryStorageAdapter()
        var now = 1_000_000L
        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            sessionTtlHours = 1
        )
        val manager = SessionManager(config, storage, clock = { now })
        val first = manager.getOrCreateSessionId()

        // Advance clock by 2 hours
        now += 2 * 3_600_000L
        val second = manager.getOrCreateSessionId()
        assertNotEquals(first, second)
    }

    @Test
    fun `does not persist messages in NONE mode`() {
        val storage = InMemoryStorageAdapter()
        val config = BotzkiConfig(
            botId = "bot-1",
            publishableKey = "botz_pk_live_1",
            sessionPersistence = SessionPersistence.NONE
        )
        val manager = SessionManager(config, storage)
        val sid = manager.getOrCreateSessionId()
        manager.saveMessages(sid, listOf(BotzkiMessage(role = MessageRole.USER, content = "Test")))
        assertTrue(manager.loadMessages(sid).isEmpty())
    }
}
