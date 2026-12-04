package com.maxinesworld.coredatabase.snapshot

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredatabase.MaxinesDatabase
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressSnapshotStoreTest {

    private lateinit var database: MaxinesDatabase
    private lateinit var store: ProgressSnapshotStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = ProgressSnapshotStore(database, context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun seed() {
        val write = database.openHelper.writableDatabase
        write.execSQL(
            "INSERT INTO reward_ledger (id, childId, amount, sourceKey, occurredAtEpochMillis) " +
                "VALUES ('r1', 'child-1', 5, 'lesson-first:child-1:l1', 1000)"
        )
        write.execSQL(
            "INSERT INTO reward_ledger (id, childId, amount, sourceKey, occurredAtEpochMillis) " +
                "VALUES ('r2', 'child-1', -2, 'purchase:child-1:hat', 2000)"
        )
        write.execSQL(
            "INSERT INTO collected_badges (id, childId, badgeId, biome, earnedDate, earnedAtEpochMillis) " +
                "VALUES ('child-1_brave', 'child-1', 'brave', 'meadow', '2026-12-01', 3000)"
        )
    }

    private fun count(table: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM \"$table\"").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun amounts(): List<Pair<String, Int>> {
        val rows = mutableListOf<Pair<String, Int>>()
        database.openHelper.readableDatabase
            .query("SELECT id, amount FROM reward_ledger ORDER BY id")
            .use { cursor ->
                while (cursor.moveToNext()) rows += cursor.getString(0) to cursor.getInt(1)
            }
        return rows
    }

    @Test
    fun exportThenRestoreBringsEveryRowBack() = runTest {
        seed()
        val exported = ByteArrayOutputStream()

        val exportReceipt = store.export(exported)

        assertEquals(3, exportReceipt.rowCount)
        assertTrue(exportReceipt.tableCount >= 20)
        assertEquals(14, exportReceipt.dbVersion)

        // Change the live data so a successful restore is visible.
        database.openHelper.writableDatabase.execSQL("UPDATE reward_ledger SET amount = 99 WHERE id = 'r1'")
        database.openHelper.writableDatabase.execSQL("DELETE FROM collected_badges")
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO reward_ledger (id, childId, amount, sourceKey, occurredAtEpochMillis) " +
                "VALUES ('r3', 'child-1', 7, 'quest:child-1:daily', 4000)"
        )

        val importReceipt = store.importFrom(ByteArrayInputStream(exported.toByteArray()))

        assertEquals(exportReceipt.rowCount, importReceipt.rowCount)
        assertEquals(exportReceipt.sha256, importReceipt.sha256)
        assertEquals(listOf("r1" to 5, "r2" to -2), amounts())
        assertEquals(1, count("collected_badges"))
        assertTrue(importReceipt.preRestoreCopy.exists())
    }

    @Test
    fun tamperedSnapshotLeavesTheDatabaseUntouched() = runTest {
        seed()
        val exported = ByteArrayOutputStream()
        store.export(exported)
        val before = amounts() to count("collected_badges")

        val original = exported.toByteArray().toString(Charsets.UTF_8)
        val tampered = original.replace("\"amount\":5", "\"amount\":50")
        assertTrue("tamper must change the file", tampered != original)

        val error = runCatching {
            store.importFrom(ByteArrayInputStream(tampered.toByteArray()))
        }.exceptionOrNull()

        assertTrue("expected SnapshotValidationException, got $error", error is SnapshotValidationException)
        assertEquals(before.first, amounts())
        assertEquals(before.second, count("collected_badges"))
    }

    @Test
    fun exportIsReadableJsonWithFormatAndHash() = runTest {
        seed()
        val exported = ByteArrayOutputStream()
        store.export(exported)
        val text = exported.toByteArray().toString(Charsets.UTF_8)

        assertTrue(text.contains("\"format\":\"maxines-world-progress\""))
        assertTrue(text.contains("\"schemaVersion\":1"))
        assertTrue(text.contains("\"sha256\":\""))
        assertTrue(text.contains("\"tables\""))
    }
}