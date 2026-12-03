package com.maxinesworld.corenetwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentEndpointsTest {

    @Test
    fun `configured base url is normalised and carries no LAN address`() {
        assertEquals(ContentEndpoints.baseUrl.trimEnd('/'), ContentEndpoints.baseUrl)
        assertFalse(
            "The packaged base URL must be a DNS name, not an IP literal",
            Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}""").containsMatchIn(ContentEndpoints.baseUrl),
        )
    }

    @Test
    fun `resolve joins relative paths onto the given base`() {
        assertEquals(
            "http://content.test/quickbits/a.mp4",
            ContentEndpoints.resolve("quickbits/a.mp4", "http://content.test"),
        )
        assertEquals(
            "http://content.test/quickbits/a.mp4",
            ContentEndpoints.resolve("/quickbits/a.mp4", "http://content.test"),
        )
    }

    @Test
    fun `resolve leaves absolute urls untouched`() {
        assertEquals(
            "https://cdn.example.test/a.mp4",
            ContentEndpoints.resolve("https://cdn.example.test/a.mp4", "http://content.test"),
        )
        assertEquals(
            "http://192.0.2.10/a.mp4",
            ContentEndpoints.resolve("http://192.0.2.10/a.mp4", "http://content.test"),
        )
    }

    @Test
    fun `swap base rewrites the host and preserves the path`() {
        assertEquals(
            "http://guest.test/media/catalog.json",
            ContentEndpoints.swapBase(
                "http://content.test/media/catalog.json",
                "http://content.test",
                "http://guest.test",
            ),
        )
        assertNull(
            ContentEndpoints.swapBase("http://other.test/x", "http://content.test", "http://guest.test"),
        )
    }

    @Test
    fun `candidates keeps the primary first and shares the path`() {
        val url = "${ContentEndpoints.baseUrl}/media/catalog.json"
        val candidates = ContentEndpoints.candidates(url)

        assertEquals(url, candidates.first())
        assertTrue(candidates.all { it.endsWith("/media/catalog.json") })
    }
}
