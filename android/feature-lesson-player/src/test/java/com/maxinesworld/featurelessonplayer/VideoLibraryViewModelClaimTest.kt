package com.maxinesworld.featurelessonplayer

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import com.maxinesworld.corecontent.AssessmentRepository
import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.MasteryRecordDao
import com.maxinesworld.coredatabase.MasteryRecordEntity
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.ProgressEventDao
import com.maxinesworld.coredatabase.ProgressEventEntity
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.coremodel.MediaAssessment
import com.maxinesworld.coremodel.MediaAssessmentItem
import com.maxinesworld.coremodel.MediaAssessmentOption
import com.maxinesworld.coremodel.MediaAsset
import com.maxinesworld.coremodel.MediaCatalog
import com.maxinesworld.coremodel.MasteryState
import com.maxinesworld.enginemastery.MasteryEngine
import com.maxinesworld.enginemastery.MasteryRecorder
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.featurerewards.BadgeLoader
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * T2.4: the video quiz decides once, unlocks only after the write, and never
 * crashes when the claim fails.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoLibraryViewModelClaimTest {

    private val testDispatcher = StandardTestDispatcher()
    private val mediaLibrary = mockk<MediaLibrary>(relaxed = true)
    private val ledgerDao = mockk<VideoWatchLedgerDao>(relaxed = true)
    private val rewardDao = mockk<RewardDao>(relaxed = true)
    private val badgeDao = mockk<CollectedBadgeDao>(relaxed = true)
    private val badgeLoader = mockk<BadgeLoader>(relaxed = true)
    private val transactionRunner = FakeTransactionRunner()
    private val progressEventDao = FakeProgressEventDao()
    private val masteryRecordDao = FakeMasteryRecordDao()
    private val masteryRecorder = MasteryRecorder(progressEventDao, masteryRecordDao, MasteryEngine())

    private val assessment = MediaAssessment(
        questionCount = 2,
        passingCorrectCount = 2,
        items = listOf(
            MediaAssessmentItem(
                itemId = "m1-q01",
                sequence = 1,
                prompt = "Question 1",
                options = listOf(MediaAssessmentOption("a", "A"), MediaAssessmentOption("b", "B")),
                correctOptionIds = listOf("a"),
                explanation = "Because A.",
            ),
            MediaAssessmentItem(
                itemId = "m1-q02",
                sequence = 2,
                prompt = "Question 2",
                options = listOf(MediaAssessmentOption("a", "A"), MediaAssessmentOption("b", "B")),
                correctOptionIds = listOf("a"),
                explanation = "Because A.",
            ),
        ),
    )

    private val asset = MediaAsset(
        mediaId = "m1",
        title = "Test video",
        file = "m1.mp4",
        sha256 = "0".repeat(64),
        sizeBytes = 1024,
        durationSeconds = 300,
        width = 1280,
        height = 720,
        assessment = assessment,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coEvery { mediaLibrary.getCachedCatalog() } returns MediaCatalog(
            catalogVersion = 1,
            generatedAt = "2026-12-04T00:00:00Z",
            media = listOf(asset),
        )
        coEvery { mediaLibrary.refreshCatalog() } throws IOException("offline")
        every { ledgerDao.observePassedMediaIds("child_maxine") } returns flowOf(emptyList())
        coEvery { ledgerDao.getEntry("child_maxine", "m1") } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        handle: SavedStateHandle = SavedStateHandle(mapOf("childId" to "child_maxine")),
    ): VideoLibraryViewModel = VideoLibraryViewModel(
        savedStateHandle = handle,
        mediaLibrary = mediaLibrary,
        videoWatchLedgerDao = ledgerDao,
        rewardDao = rewardDao,
        collectedBadgeDao = badgeDao,
        badgeLoader = badgeLoader,
        transactionRunner = transactionRunner,
        masteryRecorder = masteryRecorder,
        quizRandom = SeededQuizRandomSource(),
    )

    @Test
    fun `a first pass records mastery evidence and a mastery row`() = runTest(testDispatcher) {
        coEvery { ledgerDao.claimFirstPassingAssessment(any(), any(), any(), any()) } returns 1
        coEvery { ledgerDao.getTotalAccreditedSeconds("child_maxine") } returns 0
        coEvery { badgeLoader.loadAll() } returns emptyList()
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        answerBothCorrectly(vm)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, progressEventDao.events.size)
        val event = progressEventDao.events.single()
        assertEquals("mathematics", event.skillId)
        assertEquals("video_assessment", event.activityId)
        assertEquals("ASSESSMENT_PASSED", event.eventType)
        assertEquals(1.0, event.accuracy, 0.0001)

        val record = masteryRecordDao.records.getValue("child_maxine_mathematics")
        assertEquals(MasteryState.INTRODUCED.name, record.state)
        assertEquals(1, record.totalAttempts)
    }

    private fun answerBothCorrectly(vm: VideoLibraryViewModel) {
        vm.openAssessment("m1")
        repeat(2) {
            vm.selectAssessmentOption("a")
            vm.checkAssessmentAnswer()
            vm.nextAssessmentQuestion()
        }
    }

    @Test
    fun `a failed claim shows an error and does not unlock the video`() = runTest(testDispatcher) {
        transactionRunner.failure = SQLiteException("disk is full")
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        answerBothCorrectly(vm)
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.assessmentQuiz
        assertTrue(quiz?.finished == true)
        assertTrue(quiz?.isPassed == true)
        assertNotNull("the child must see that saving failed", quiz?.error)
        assertFalse("unlocking must wait for the write", "m1" in vm.state.value.passedMediaIds)
        assertFalse(quiz?.rewardGranted == true)
    }

    @Test
    fun `a successful claim grants the reward once`() = runTest(testDispatcher) {
        coEvery { ledgerDao.claimFirstPassingAssessment(any(), any(), any(), any()) } returns 1
        coEvery { ledgerDao.getTotalAccreditedSeconds("child_maxine") } returns 0
        coEvery { badgeLoader.loadAll() } returns emptyList()
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        answerBothCorrectly(vm)
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.assessmentQuiz
        assertTrue(quiz?.isPassed == true)
        assertTrue(quiz?.rewardGranted == true)
        assertNull(quiz?.error)
        coVerify(exactly = 1) {
            rewardDao.insert(match { it.id == "video-assessment:child_maxine:m1:STAR" })
        }
    }

    @Test
    fun `quiz progress and shuffle survive process death`() = runTest(testDispatcher) {
        // Keep the background network sync suspended so the test never resumes
        // on a torn-down Main dispatcher after resetMain().
        coEvery { mediaLibrary.refreshCatalog() } coAnswers { awaitCancellation() }
        val handle = SavedStateHandle(mapOf("childId" to "child_maxine"))
        val first = createViewModel(handle)
        testDispatcher.scheduler.advanceUntilIdle()
        first.openAssessment("m1")
        first.selectAssessmentOption("a")
        first.checkAssessmentAnswer()
        first.nextAssessmentQuestion()

        val before = first.state.value.assessmentQuiz!!
        assertEquals(1, before.questionIndex)
        assertEquals(1, before.correctCount)
        assertFalse(before.submitted)

        val second = createViewModel(handle)
        testDispatcher.scheduler.advanceUntilIdle()
        val restored = second.state.value.assessmentQuiz
        assertNotNull(restored)
        assertEquals(1, restored!!.questionIndex)
        assertEquals(1, restored.correctCount)
        assertEquals(before.itemOrder, restored.itemOrder)
        assertEquals(before.optionOrder, restored.optionOrder)
        assertFalse(restored.submitted)
        assertNull(restored.selectedOptionId)
    }

    private class FakeTransactionRunner : RoomTransactionRunner(mockk<MaxinesDatabase>(relaxed = true)) {
        var failure: Throwable? = null

        override suspend fun <T> run(block: suspend () -> T): T {
            failure?.let { throw it }
            return block()
        }
    }

    private class FakeProgressEventDao : ProgressEventDao {
        val events = mutableListOf<ProgressEventEntity>()
        override fun observeByChild(childId: String): Flow<List<ProgressEventEntity>> =
            flowOf(events.filter { it.childId == childId })
        override fun observeTimestampsByChild(childId: String): Flow<List<Long>> =
            flowOf(events.filter { it.childId == childId }.map { it.timestamp })
        override suspend fun getByChildAndSkill(childId: String, skillId: String) =
            events.filter { it.childId == childId && it.skillId == skillId }
        override suspend fun getByChild(childId: String) = events.filter { it.childId == childId }
        override suspend fun insert(event: ProgressEventEntity) { events += event }
        override suspend fun insertIgnoring(event: ProgressEventEntity) { events += event }
        override suspend fun updateSyncStatus(id: String, status: String) {
            val index = events.indexOfFirst { it.id == id }
            if (index >= 0) events[index] = events[index].copy(syncStatus = status)
        }
        override suspend fun getPendingSync() = events.filter { it.syncStatus == "PENDING" }
        override suspend fun getPendingSyncByChild(childId: String) =
            events.filter { it.childId == childId && it.syncStatus == "PENDING" }
    }

    private class FakeMasteryRecordDao : MasteryRecordDao {
        val records = mutableMapOf<String, MasteryRecordEntity>()
        override fun observeByChild(childId: String): Flow<List<MasteryRecordEntity>> =
            flowOf(records.values.filter { it.childId == childId })
        override suspend fun getByChildAndSkill(childId: String, skillId: String) =
            records["${childId}_$skillId"]
        override suspend fun upsert(record: MasteryRecordEntity) { records[record.id] = record }
        override suspend fun getByChild(childId: String) = records.values.filter { it.childId == childId }
    }
}
