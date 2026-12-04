package com.maxinesworld.corenetwork

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class MediaCatalogClientSignatureTest {

    private lateinit var server: MockWebServer

    private val catalog =
        """{"catalogVersion":1,"generatedAt":"2026-12-04T00:00:00Z","media":[]}"""
    private val signature =
        "mq7Mrx/Vzi8i9ThHuonJi0vx1+iHih6ifSf/EUjeciJQmph8unjGNWROVCRl056RR0p0q+74kmrSWiUWmEAECw=="

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun acceptsCatalogWithValidDetachedSignature() = runTest {
        server.enqueue(MockResponse().setBody(catalog))
        server.enqueue(MockResponse().setBody(signature))

        val parsed = MediaCatalogClient(OkHttpClient()).fetch(server.url("/media/catalog.json").toString())

        assertEquals(1, parsed.catalogVersion)
        assertEquals("/media/catalog.json", server.takeRequest().path)
        assertEquals("/media/catalog.json.sig", server.takeRequest().path)
    }

    @Test
    fun rejectsCatalogWithoutSignature() {
        server.enqueue(MockResponse().setBody(catalog))
        server.enqueue(MockResponse().setResponseCode(404))

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                MediaCatalogClient(OkHttpClient()).fetch(server.url("/media/catalog.json").toString())
            }
        }
    }

    @Test
    fun rejectsCatalogWithWrongSignature() {
        server.enqueue(MockResponse().setBody(catalog))
        server.enqueue(MockResponse().setBody(signature.replace('m', 'n')))

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking {
                MediaCatalogClient(OkHttpClient()).fetch(server.url("/media/catalog.json").toString())
            }
        }
    }
}
