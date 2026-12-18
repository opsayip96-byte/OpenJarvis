package com.openjarvis.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiClientTest {
    private val client = AiClient("https://example.invalid/v1", "test-model", "never-print-this-key")

    @Test fun providerErrorsAreActionableAndNeverEchoResponseData() {
        val statuses = listOf(401, 403, 404, 408, 429, 500, 503, 504, 418)
        statuses.forEach { code ->
            val message = client.safeProviderError(code)
            assertTrue(message.contains("HTTP $code"))
            assertFalse(message.contains("never-print-this-key"))
        }
        assertTrue(client.safeProviderError(429).contains("will not switch models automatically"))
        assertTrue(client.safeProviderError(401).contains("credentials"))
    }
}
