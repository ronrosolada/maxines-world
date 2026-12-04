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
    fun `resolve keeps absolute urls on a trusted host`() {
        assertEquals(
            "https://content.test/a.mp4",
            ContentEndpoints.resolve("https://content.test/a.mp4", "http://content.test"),
        )
    }

    @Test
    fun `resolve refuses absolute urls on any other host`() {
        assertNull(ContentEndpoints.resolve("https://cdn.example.test/a.mp4", "http://content.test"))
        assertNull(ContentEndpoints.resolve("http://192.0.2.10/a.mp4", "http://content.test"))
        assertNull(ContentEndpoints.resolve("file:///sdcard/a.mp4", "http://content.test"))
    }

    @Test
    fun `trusted urls must parse and match the configured host`() {
        val host = ContentEndpoints.baseUrl.substringAfter("://").substringBefore("/")
        assertTrue(ContentEndpoints.isTrustedUrl("https://$host/quickbits/a.mp4"))
        assertFalse(ContentEndpoints.isTrustedUrl("https://cdn.example.test/a.mp4"))
        assertFalse(ContentEndpoints.isTrustedUrl("not a url"))
        assertFalse(ContentEndpoints.isTrustedUrl("http://$host.evil.test/a.mp4"))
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
