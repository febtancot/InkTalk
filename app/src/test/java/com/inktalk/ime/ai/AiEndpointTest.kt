package com.inktalk.ime.ai

import org.junit.Assert.*
import org.junit.Test

class AiEndpointTest {
    @Test fun buildsCustomProviderPathWithoutLosingPrefix() {
        assertEquals("https://example.invalid/v1/chat/completions", AiEndpoint.completionsUrl("https://example.invalid/v1/").toString())
    }

    @Test fun rejectsInvalidConfigurationWithoutAnyNetworkRequest() {
        listOf("api.example.invalid/v1", "ftp://example.invalid/v1", "https://example.invalid/?key=secret", "https://user:pass@example.invalid").forEach {
            assertTrue(runCatching { AiEndpoint.completionsUrl(it) }.exceptionOrNull() is IllegalArgumentException)
        }
    }
}
