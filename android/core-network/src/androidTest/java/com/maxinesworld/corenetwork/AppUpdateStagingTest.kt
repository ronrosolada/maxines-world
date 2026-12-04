package com.maxinesworld.corenetwork

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** T4.10: unique staging files and an absolute download-size ceiling. */
@RunWith(AndroidJUnit4::class)
class AppUpdateStagingTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var server: MockWebServer
    private lateinit var manager: AppUpdateManager

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        manager = AppUpdateManager(context)
        updateFiles().forEach { it.delete() }
    }

    @After
    fun tearDown() {
        if (::server.isInitialized) server.shutdown()
        updateFiles().forEach { it.delete() }
    }

    @Test
    fun concurrentDownloadsUseDistinctStagingFiles() = runBlocking {
        server.enqueue(MockResponse().setBody("first-apk"))
        server.enqueue(MockResponse().setBody("second-apk"))

        val first = async { manager.stageDownload(server.url("/first.apk").toString()) {} }
        val second = async { manager.stageDownload(server.url("/second.apk").toString()) {} }
        val firstFile = first.await()
        val secondFile = second.await()

        assertNotEquals(firstFile.absolutePath, secondFile.absolutePath)
        assertTrue(firstFile.exists())
        assertTrue(secondFile.exists())
    }

    @Test
    fun oversizedContentLengthAbortsBeforeWriting() {
        server.enqueue(
            MockResponse()
                .setBody("x")
                .setHeader("Content-Length", (AppUpdateManager.MAX_APK_BYTES + 1).toString())
        )

        assertThrows(IOException::class.java) {
            runBlocking {
                manager.stageDownload(server.url("/huge.apk").toString()) {}
            }
        }
        assertTrue(updateFiles().isEmpty())
    }

    private fun updateFiles(): List<File> =
        File(context.cacheDir, "updates").listFiles()?.toList().orEmpty()
}
