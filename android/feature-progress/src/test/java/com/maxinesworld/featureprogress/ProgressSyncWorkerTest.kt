package com.maxinesworld.featureprogress

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProgressSyncWorkerTest {

    private val context = mockk<Context>(relaxed = true)
    private val params = mockk<WorkerParameters>(relaxed = true)
    private val repository = mockk<ProgressSyncRepository>(relaxed = true)

    @Before
    fun setUp() {
        SyncPolicy.syncEnabled = false
    }

    @After
    fun tearDown() {
        SyncPolicy.syncEnabled = false
    }

    @Test
    fun `queued work is inert while sync is disabled`() = runTest {
        val worker = ProgressSyncWorker(context, params, repository)

        val result = worker.doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        coVerify(exactly = 0) { repository.sync(any(), any()) }
    }

    @Test
    fun `scheduling is a no-op while sync is disabled`() {
        assertNull(ProgressSyncWorker.periodicRequestOrNull("maxine"))
    }

    @Test
    fun `enabled sync builds a tagged request carrying the child id`() {
        SyncPolicy.syncEnabled = true

        val request = ProgressSyncWorker.periodicRequestOrNull("maxine")

        assertNotNull(request)
        assertTrue(request!!.tags.contains(ProgressSyncWorker.TAG_PERIODIC))
        assertEquals(
            "maxine",
            request.workSpec.input.getString(ProgressSyncWorker.KEY_CHILD_ID)
        )
    }

    @Test
    fun `legacy work is cancelled by exact name for every stored child`() {
        val workManager = mockk<WorkManager>(relaxed = true)

        ProgressSyncWorker.cancelLegacySyncWork(listOf("maxine", "guest-child"), workManager)

        verify(exactly = 1) { workManager.cancelUniqueWork("maxines_progress_periodic_sync:maxine") }
        verify(exactly = 1) { workManager.cancelUniqueWork("maxines_progress_periodic_sync:guest-child") }
    }
}
