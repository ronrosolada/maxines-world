package com.maxinesworld.featurelessonplayer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coremodel.QuickBitItem
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** M-MEDIA2: a Quick Bits download installs only a complete file. */
@RunWith(AndroidJUnit4::class)
class QuickBitsDownloadIntegrityTest {

    private var server: MockWebServer? = null
    private lateinit var repository: QuickBitsRepository
    private lateinit var storageDir: File

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
        val context = ApplicationProvider.getApplicationContext<Context>()
        storageDir = File(context.filesDir, "quickbits").apply { mkdirs() }
        repository = QuickBitsRepository(context)
    }

    @After
    fun tearDown() {
        server?.shutdown()
    }

    @Test
    fun completeDownloadLandsAtomically() = runBlocking {
        val body = "quick-bit-bytes"
        server!!.enqueue(MockResponse().setResponseCode(200).setBody(body))
        val item = item(id = "qb_integrity_ok", sizeBytes = body.length.toLong())

        val file = repository.downloadItem(item, trustedBaseUrls = listOf(serverUrl()))

        assertTrue(file.isFile)
        assertTrue(file.readText() == body)
        assertFalse("partial must not survive", partialFile(item).exists())
        assertTrue(repository.isDownloaded(item))
    }

    @Test
    fun truncatedBodyIsRejectedAndLeavesNothingBehind() = runBlocking {
        server!!.enqueue(MockResponse().setResponseCode(200).setBody("short"))
        val item = item(id = "qb_integrity_truncated", sizeBytes = 100)

        try {
            repository.downloadItem(item, trustedBaseUrls = listOf(serverUrl()))
            fail("a short body must not be installed")
        } catch (_: IOException) {
            // Expected.
        }

        assertFalse("target must not exist", QuickBitsStoragePolicy.videoFile(storageDir, item.id).exists())
        assertFalse("partial must be cleaned up", partialFile(item).exists())
        assertFalse(repository.isDownloaded(item))
    }

    private fun item(id: String, sizeBytes: Long) = QuickBitItem(
        id = id,
        title = "Integrity test",
        category = "fun",
        durationSeconds = 30,
        sizeBytes = sizeBytes,
        videoUrl = requireNotNull(server).url("/quickbits/integrity.mp4").toString(),
    )

    private fun serverUrl(): String = requireNotNull(server).url("/").toString()

    private fun partialFile(item: QuickBitItem) =
        QuickBitsStoragePolicy.partialFile(storageDir, item.id)
}
