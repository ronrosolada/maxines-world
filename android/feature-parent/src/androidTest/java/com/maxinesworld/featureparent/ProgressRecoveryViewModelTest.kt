package com.maxinesworld.featureparent

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.snapshot.ProgressSnapshotStore
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressRecoveryViewModelTest {

    private lateinit var context: Context
    private lateinit var database: MaxinesDatabase
    private lateinit var viewModel: ProgressRecoveryViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = ProgressRecoveryViewModel(ProgressSnapshotStore(database, context), context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun seed() {
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO reward_ledger (id, childId, amount, sourceKey, occurredAtEpochMillis) " +
                "VALUES ('r1', 'child-1', 5, 'lesson-first:child-1:l1', 1000)"
        )
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO reward_ledger (id, childId, amount, sourceKey, occurredAtEpochMillis) " +
                "VALUES ('r2', 'child-1', -2, 'purchase:child-1:hat', 2000)"
        )
    }

    private fun ledgerCount(): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM reward_ledger").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    /** Waits for the next message; the previous action's message may still be on screen. */
    private suspend fun awaitMessage(previous: String? = null): ProgressRecoveryViewModel.UiState =
        withTimeout(10_000) {
            viewModel.state.first { !it.busy && it.message != null && it.message != previous }
        }

    @Test
    fun exportWritesAReadableSnapshotFile() = runBlocking {
        seed()
        val file = File(context.cacheDir, "snapshot-export-${System.nanoTime()}.json")

        val before = viewModel.state.value.message
        viewModel.exportTo(Uri.fromFile(file))
        val state = awaitMessage(before)

        assertFalse(state.message.orEmpty(), state.isError)
        assertTrue("file must exist", file.exists())
        val text = file.readText()
        assertTrue(text.contains("\"format\":\"maxines-world-progress\""))
        assertTrue(text.contains("\"reward_ledger\""))
        assertTrue(state.message.orEmpty().contains("Saved 2 rows"))
    }

    @Test
    fun importRestoresRowsFromAChosenFile() = runBlocking {
        seed()
        val file = File(context.cacheDir, "snapshot-import-${System.nanoTime()}.json")
        val beforeExport = viewModel.state.value.message
        viewModel.exportTo(Uri.fromFile(file))
        val exportState = awaitMessage(beforeExport)
        assertFalse(exportState.isError)

        database.openHelper.writableDatabase.execSQL("DELETE FROM reward_ledger")
        assertTrue(ledgerCount() == 0)

        viewModel.importFrom(Uri.fromFile(file))
        val state = awaitMessage(exportState.message)

        assertFalse(state.message.orEmpty(), state.isError)
        assertTrue(ledgerCount() == 2)
        assertTrue(state.message.orEmpty().contains("Restored 2 rows"))
    }

    @Test
    fun aTamperedFileReportsAnErrorAndKeepsRows() = runBlocking {
        seed()
        val file = File(context.cacheDir, "snapshot-tampered-${System.nanoTime()}.json")
        val beforeExport = viewModel.state.value.message
        viewModel.exportTo(Uri.fromFile(file))
        val exportState = awaitMessage(beforeExport)
        assertFalse(exportState.isError)

        file.writeText(file.readText().replace("\"amount\":5", "\"amount\":50"))
        viewModel.importFrom(Uri.fromFile(file))
        val state = awaitMessage(exportState.message)

        assertTrue("expected an error state", state.isError)
        assertTrue(ledgerCount() == 2)
    }
}