package com.maxinesworld.featureprogress

import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.InventoryDao
import com.maxinesworld.coredatabase.LessonCompletionDao
import com.maxinesworld.coredatabase.ProgressEventDao
import com.maxinesworld.coredatabase.RewardLedgerDao
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.corenetwork.ApiClient
import com.maxinesworld.corenetwork.SyncApiService
import com.maxinesworld.corenetwork.SyncPullResponse
import com.maxinesworld.corenetwork.SyncPushResponse
import com.maxinesworld.corenetwork.VideoWatchLedgerDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProgressSyncRepositoryTest {

    private val progressEventDao = mockk<ProgressEventDao>(relaxed = true)
    private val videoWatchLedgerDao = mockk<VideoWatchLedgerDao>(relaxed = true)
    private val lessonCompletionDao = mockk<LessonCompletionDao>(relaxed = true)
    private val collectedBadgeDao = mockk<CollectedBadgeDao>(relaxed = true)
    private val rewardLedgerDao = mockk<RewardLedgerDao>(relaxed = true)
    private val inventoryDao = mockk<InventoryDao>(relaxed = true)
    private val apiClient = mockk<ApiClient>()
    private val syncService = mockk<SyncApiService>()

    private lateinit var repository: ProgressSyncRepository

    @Before
    fun setup() {
        coEvery { apiClient.createSyncService(any()) } returns syncService
        repository = ProgressSyncRepository(
            progressEventDao = progressEventDao,
            videoWatchLedgerDao = videoWatchLedgerDao,
            lessonCompletionDao = lessonCompletionDao,
            collectedBadgeDao = collectedBadgeDao,
            rewardLedgerDao = rewardLedgerDao,
            inventoryDao = inventoryDao,
            apiClient = apiClient
        )
    }

    private fun stubEmptyLocalState(childId: String) {
        coEvery { progressEventDao.getPendingSyncByChild(childId) } returns emptyList()
        coEvery { videoWatchLedgerDao.getAllByChild(childId) } returns emptyList()
        coEvery { lessonCompletionDao.getRecentByChild(childId, any()) } returns emptyList()
        coEvery { collectedBadgeDao.getAllByChild(childId) } returns emptyList()
        coEvery { rewardLedgerDao.getAllByChild(childId) } returns emptyList()
        coEvery { inventoryDao.getAllByChild(childId) } returns emptyList()
        coEvery { syncService.pushSync(any()) } returns SyncPushResponse(
            success = true,
            processedCount = 0,
            serverTimestamp = 1000L
        )
    }

    @Test
    fun `sync pushes local data and merges pulled remote data correctly`() = runTest {
        val childId = "child_123"
        stubEmptyLocalState(childId)
        coEvery { syncService.pushSync(any()) } returns SyncPushResponse(
            success = true,
            processedCount = 5,
            serverTimestamp = 1000L
        )

        val remoteVideoRecord = VideoWatchLedgerDto(
            id = "child_123_vid1",
            childId = childId,
            mediaId = "vid1",
            subjectId = "science",
            accreditedSeconds = 300,
            quizPassed = true,
            bestQuizScore = 0.95f,
            firstPassedAtEpochMillis = 500L,
            lastWatchedAtEpochMillis = 900L
        )

        coEvery { syncService.pullSync(childId, 0L) } returns SyncPullResponse(
            childId = childId,
            serverTimestamp = 1000L,
            videoWatchRecords = listOf(remoteVideoRecord)
        )

        val result = repository.sync(childId, 0L)

        assertTrue(result is SyncResult.Success)
        val success = result as SyncResult.Success
        assertEquals(5, success.pushedCount)
        assertEquals(1, success.pulledCount)

        coVerify(exactly = 1) {
            videoWatchLedgerDao.insertIgnoring(
                match {
                    it.id == "child_123_vid1" &&
                        it.mediaId == "vid1" &&
                        it.accreditedSeconds == 300 &&
                        it.quizPassed &&
                        it.bestQuizScore == 0.95f
                }
            )
        }
        coVerify(exactly = 1) {
            videoWatchLedgerDao.mergeRemoteValues(
                childId = childId,
                mediaId = "vid1",
                accreditedSeconds = 300,
                quizPassed = true,
                bestQuizScore = 0.95f,
                firstPassedAt = 500L,
                lastWatchedAt = 900L,
            )
        }
        coVerify(exactly = 0) { videoWatchLedgerDao.insertOrUpdate(any()) }
        coVerify(exactly = 0) { videoWatchLedgerDao.getEntry(any(), any()) }
    }

    @Test
    fun `pull sends remote values to the SQL merge instead of computing a merge in memory`() = runTest {
        val childId = "child_123"
        stubEmptyLocalState(childId)

        val remoteVideoRecord = VideoWatchLedgerDto(
            id = "child_123_vid1",
            childId = childId,
            mediaId = "vid1",
            subjectId = "science",
            accreditedSeconds = 100,
            quizPassed = true,
            bestQuizScore = 1.0f,
            firstPassedAtEpochMillis = 600L,
            lastWatchedAtEpochMillis = 800L
        )
        coEvery { syncService.pullSync(childId, 0L) } returns SyncPullResponse(
            childId = childId,
            serverTimestamp = 1000L,
            videoWatchRecords = listOf(remoteVideoRecord)
        )

        val result = repository.sync(childId, 0L)

        assertTrue(result is SyncResult.Success)
        coVerify(exactly = 1) {
            videoWatchLedgerDao.mergeRemoteValues(
                childId = childId,
                mediaId = "vid1",
                accreditedSeconds = 100,
                quizPassed = true,
                bestQuizScore = 1.0f,
                firstPassedAt = 600L,
                lastWatchedAt = 800L,
            )
        }
        // The old path read the row, merged in Kotlin, then wrote it back with REPLACE.
        coVerify(exactly = 0) { videoWatchLedgerDao.getEntry(any(), any()) }
        coVerify(exactly = 0) { videoWatchLedgerDao.insertOrUpdate(any()) }
    }

    @Test
    fun `pull rewrites a foreign server id to the canonical ledger key`() = runTest {
        val childId = "child_123"
        stubEmptyLocalState(childId)

        val remoteVideoRecord = VideoWatchLedgerDto(
            id = "server-side-uuid-9f2c",
            childId = childId,
            mediaId = "vid42",
            subjectId = "math",
            accreditedSeconds = 240,
            quizPassed = false,
            bestQuizScore = 0.4f,
            firstPassedAtEpochMillis = null,
            lastWatchedAtEpochMillis = 1200L
        )
        coEvery { syncService.pullSync(childId, 0L) } returns SyncPullResponse(
            childId = childId,
            serverTimestamp = 1000L,
            videoWatchRecords = listOf(remoteVideoRecord)
        )

        repository.sync(childId, 0L)

        coVerify(exactly = 1) {
            videoWatchLedgerDao.insertIgnoring(
                match { it.id == "${childId}_vid42" && it.mediaId == "vid42" }
            )
        }
    }
}
