package com.botzki.android

import org.junit.Assert.assertEquals
import org.junit.Test

class BotzkiConfigTest {

    @Test(expected = BotzkiConfigException::class)
    fun `throws BotzkiConfigException when botId is blank`() {
        BotzkiConfig(botId = "  ", publishableKey = "botz_pk_live_123")
    }

    @Test(expected = BotzkiConfigException::class)
    fun `throws BotzkiConfigException when publishableKey is blank`() {
        BotzkiConfig(botId = "bot-123", publishableKey = "")
    }

    @Test(expected = BotzkiSecurityException::class)
    fun `throws BotzkiSecurityException when secret key is passed`() {
        BotzkiConfig(botId = "bot-123", publishableKey = "botz_sk_live_secret")
    }

    @Test
    fun `normalizes trailing slash from apiHost`() {
        val config = BotzkiConfig(
            botId = "bot-123",
            publishableKey = "botz_pk_live_123",
            apiHost = "https://api.botzki.com///"
        )
        assertEquals("https://api.botzki.com", config.normalizedApiHost)
    }
}
