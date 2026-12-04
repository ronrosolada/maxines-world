package com.maxinesworld.app

import android.content.Context
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** T4.7: FileProvider shares staged OTA packages only. */
@RunWith(AndroidJUnit4::class)
class FileProviderPathsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val authority = "${context.packageName}.fileprovider"

    @Test
    fun cacheUpdatesDirectoryIsShared() {
        val updates = File(context.cacheDir, "updates").apply { mkdirs() }
        val apk = File(updates, "update-under-test.apk").apply { writeText("apk") }
        try {
            assertNotNull(FileProvider.getUriForFile(context, authority, apk))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun privateFilesDirectoryIsNotShared() {
        val secret = File(context.filesDir, "not-shared.txt").apply { writeText("private") }
        try {
            assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(context, authority, secret)
            }
        } finally {
            secret.delete()
        }
    }

    @Test
    fun genericCacheEntryOutsideUpdatesIsNotShared() {
        val cached = File(context.cacheDir, "speech-cache.bin").apply { writeText("cache") }
        try {
            assertThrows(IllegalArgumentException::class.java) {
                FileProvider.getUriForFile(context, authority, cached)
            }
        } finally {
            cached.delete()
        }
    }
}
