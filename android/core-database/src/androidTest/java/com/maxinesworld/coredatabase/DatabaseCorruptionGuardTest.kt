package com.maxinesworld.coredatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * WP2: no code path may delete, rename, or recreate the database. A corrupt
 * file is kept byte-for-byte and the app asks for a grown-up instead.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseCorruptionGuardTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbFile: File get() = context.getDatabasePath(DatabaseCorruptionGuard.DB_NAME)

    @Before
    fun setUp() {
        runBlocking {
            context.deleteDatabase(DatabaseCorruptionGuard.DB_NAME)
            DatabaseCorruptionGuard.clearRecoveryFlag(context)
            dbFile.parentFile?.mkdirs()
        }
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DatabaseCorruptionGuard.DB_NAME)
        context.deleteDatabase(ROOM_TEST_DB)
    }

    @Test
    fun healthyDatabaseIsLeftAlone() {
        runBlocking {
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { it.execSQL("CREATE TABLE t (id INTEGER)") }
            assertEquals(DatabaseCorruptionGuard.Outcome.HEALTHY, DatabaseCorruptionGuard.checkAndQuarantine(context))
            assertTrue(dbFile.exists())
            assertFalse(DatabaseCorruptionGuard.isRecoveryRequired(context))
        }
    }

    @Test
    fun corruptDbIsNeverMovedOrDeleted() = runBlocking {
        dbFile.writeBytes(ByteArray(8192) { 0x5A }) // garbage header = corrupt
        val wal = File(dbFile.path + "-wal").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val before = dbFile.readBytes().contentHashCode() to wal.readBytes().contentHashCode()

        val outcome = DatabaseCorruptionGuard.checkAndQuarantine(context)

        assertEquals(DatabaseCorruptionGuard.Outcome.RECOVERY_REQUIRED, outcome)
        assertTrue(dbFile.exists() && wal.exists())
        assertEquals(before, dbFile.readBytes().contentHashCode() to wal.readBytes().contentHashCode())
        assertTrue(dbFile.parentFile!!.listFiles()!!.none { it.name.contains(".corrupt-") })
        assertTrue(DatabaseCorruptionGuard.isRecoveryRequired(context))
    }

    @Test
    fun roomOpenOnCorruptFileDoesNotDeleteIt() {
        val file = context.getDatabasePath(ROOM_TEST_DB)
            .apply { parentFile!!.mkdirs(); writeBytes(ByteArray(8192) { 0x5A }) }
        val room = Room.databaseBuilder(context, MaxinesDatabase::class.java, ROOM_TEST_DB)
            .addMigrations(*MaxinesMigrations.ALL_MIGRATIONS)
            .openHelperFactory(NonDeletingOpenHelperFactory())
            .build()

        runCatching { room.openHelper.writableDatabase } // expected to throw
        room.close()

        assertTrue("Room must not delete a corrupt DB", file.exists() && file.length() == 8192L)
        assertEquals(file.path, CorruptionSignal.corruptPath)
    }

    @Test
    fun unreadableDatabaseIsUnknownAndNeverTouched() {
        runBlocking {
            SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { it.execSQL("CREATE TABLE t (id INTEGER)") }
            assertTrue(dbFile.setReadable(false, false))
            assertEquals(DatabaseCorruptionGuard.Outcome.UNKNOWN_ERROR, DatabaseCorruptionGuard.checkAndQuarantine(context))
            assertTrue(dbFile.exists())
            assertFalse(DatabaseCorruptionGuard.isRecoveryRequired(context))
            dbFile.setReadable(true, true)
        }
    }

    private companion object {
        const val ROOM_TEST_DB = "corrupt-room-test.db"
    }
}