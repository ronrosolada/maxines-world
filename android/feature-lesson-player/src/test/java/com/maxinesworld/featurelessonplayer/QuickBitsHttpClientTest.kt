package com.maxinesworld.featurelessonplayer

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickBitsHttpClientTest {

    @Test
    fun `a redirect is returned to the caller instead of being followed`() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", "https://evil.example/payload.mp4"),
            )

            quickBitsHttpClient().newCall(
                Request.Builder().url(server.url("/quickbits/a.mp4")).build(),
            ).execute().use { response ->
                assertEquals(302, response.code)
            }
            assertEquals(1, server.requestCount)
        }
    }
}
