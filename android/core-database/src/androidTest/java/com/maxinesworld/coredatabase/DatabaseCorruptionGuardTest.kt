package com.maxinesworld.coredatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DatabaseCorruptionGuardTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbFile: File get() = context.getDatabasePath(DatabaseCorruptionGuard.DB_NAME)

    @Before
    fun setUp() {
        runBlocking {
            context.deleteDatabase(DatabaseCorruptionGuard.DB_NAME)
            DatabaseCorruptionGuard.clearQuarantineFlag(context)
            quarantinedFiles().forEach { it.delete() }
            dbFile.parentFile?.mkdirs()
        }
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DatabaseCorruptionGuard.DB_NAME)
        quarantinedFiles().forEach { it.delete() }
    }

    @Test
    fun healthyDatabaseIsLeftAlone() {
        runBlocking {
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { it.execSQL("CREATE TABLE t (id INTEGER)") }
            assertEquals(DatabaseCorruptionGuard.Outcome.HEALTHY, DatabaseCorruptionGuard.checkAndQuarantine(context))
            assertTrue(dbFile.exists())
        }
    }

    @Test
    fun corruptDatabaseIsRenamedAndFlagged() = runBlocking {
        dbFile.writeBytes(ByteArray(4096) { 0x7F })
        assertEquals(
            DatabaseCorruptionGuard.Outcome.CORRUPT_QUARANTINED,
            DatabaseCorruptionGuard.checkAndQuarantine(context),
        )

        assertFalse(dbFile.exists())
        assertNotNull(DatabaseCorruptionGuard.quarantinedAt(context))
        assertTrue(quarantinedFiles().any { it.lastModified() >= 0 && it.name.contains(".corrupt-") })
    }

    @Test
    fun unreadableDatabaseIsUnknownAndNeverRenamed() {
        runBlocking {
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { it.execSQL("CREATE TABLE t (id INTEGER)") }
            assertTrue(dbFile.setReadable(false, false))
            assertEquals(DatabaseCorruptionGuard.Outcome.UNKNOWN_ERROR, DatabaseCorruptionGuard.checkAndQuarantine(context))
            assertTrue(dbFile.exists())
            assertEquals(null, DatabaseCorruptionGuard.quarantinedAt(context))
            dbFile.setReadable(true, true)
        }
    }

    private fun quarantinedFiles(): List<File> =
        dbFile.parentFile?.listFiles { f -> f.name.contains(".corrupt-") }?.toList().orEmpty()
}
