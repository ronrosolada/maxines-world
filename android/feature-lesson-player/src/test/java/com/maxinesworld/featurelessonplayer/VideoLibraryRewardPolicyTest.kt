package com.maxinesworld.featurelessonplayer

import androidx.lifecycle.SavedStateHandle
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.coremodel.MediaAsset
import com.maxinesworld.coremodel.MediaAssessment
import com.maxinesworld.coremodel.MediaAssessmentItem
import com.maxinesworld.coremodel.MediaAssessmentOption
import com.maxinesworld.coremodel.MediaCatalog
import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.CollectedBadgeEntity
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.coredatabase.VideoWatchLedgerEntity
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.featurerewards.BadgeLoader
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VideoLibraryRewardPolicyTest {

    private val testDispatcher = StandardTestDispatcher()
    private val mediaLibrary = mockk<MediaLibrary>()
    private val videoWatchLedgerDao = mockk<VideoWatchLedgerDao>(relaxed = true)
    private val rewardDao = mockk<RewardDao>(relaxed = true)
    private val collectedBadgeDao = mockk<CollectedBadgeDao>(relaxed = true)
    private val badgeLoader = mockk<BadgeLoader>()
    private val transactionRunner = object : RoomTransactionRunner(mockk<MaxinesDatabase>()) {
        override suspend fun <T> run(block: suspend () -> T): T = block()
    }

    private val testAsset = MediaAsset(
        mediaId = "test-video-1",
        title = "Test Video",
        file = "media/test.mp4",
        sha256 = "dummy",
        sizeBytes = 1000L,
        durationSeconds = 1800,
        width = 1280,
        height = 720,
        subjectId = "science",
        episodeNumber = 1,
        assessment = MediaAssessment(
            questionCount = 5,
            passingCorrectCount = 4,
            items = (1..5).map { seq ->
                MediaAssessmentItem(
                    itemId = "q$seq",
                    sequence = seq,
                    prompt = "Question $seq",
                    options = listOf(
                        MediaAssessmentOption("a", "Option A"),
                        MediaAssessmentOption("b", "Option B"),
                        MediaAssessmentOption("c", "Option C"),
                        MediaAssessmentOption("d", "Option D"),
                    ),
                    correctOptionIds = listOf("a"),
                    explanation = "Explanation",
                )
            }
        )
    )

    private val sampleBadges = listOf(
        CollectibleBadge(id = "badge_tarsier", biome = "rainforest", name = "Philippine Tarsier", title = "Tarsier", funFact = "Small primate"),
        CollectibleBadge(id = "badge_eagle", biome = "mountain", name = "Philippine Eagle", title = "Eagle", funFact = "Great bird"),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // The view model starts a catalog refresh in init: it hops to
        // Dispatchers.IO and then resumes on Main. The test scheduler cannot
        // wait for that real IO thread, so park the refresh instead of racing
        // Dispatchers.resetMain() in tearDown. A late resume on the torn-down
        // Main dispatcher is reported as an uncaught exception and fails
        // whichever test starts next (CI: UncaughtExceptionsBeforeTest).
        coEvery { mediaLibrary.refreshCatalog() } coAnswers { awaitCancellation() }
        coEvery { mediaLibrary.getCatalog() } returns MediaCatalog(catalogVersion = 1, generatedAt = "2026-08-23", media = listOf(testAsset))
        every { mediaLibrary.getCachedCatalog() } returns MediaCatalog(catalogVersion = 1, generatedAt = "2026-08-23", media = listOf(testAsset))
        coEvery { collectedBadgeDao.insert(any()) } returns 1L
        coEvery { rewardDao.insert(any()) } returns Unit
        coEvery { videoWatchLedgerDao.insertOrUpdate(any()) } returns Unit
        every { mediaLibrary.localFile(any()) } returns java.io.File("/tmp/test.mp4")
        every { videoWatchLedgerDao.observePassedMediaIds(any()) } returns flowOf(emptyList())
        coEvery { badgeLoader.loadAll() } returns sampleBadges
        coEvery { collectedBadgeDao.getAllByChild(any()) } returns emptyList()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): VideoLibraryViewModel {
        return VideoLibraryViewModel(
            savedStateHandle = SavedStateHandle(mapOf("childId" to "maxine")),
            mediaLibrary = mediaLibrary,
            videoWatchLedgerDao = videoWatchLedgerDao,
            rewardDao = rewardDao,
            collectedBadgeDao = collectedBadgeDao,
            badgeLoader = badgeLoader,
            transactionRunner = transactionRunner,
            masteryRecorder = mockk(relaxed = true),
            quizRandom = SeededQuizRandomSource(),
        )
    }

    @Test
    fun `first time video assessment pass awards exactly 1 sticker for 1800 seconds`() = runTest(testDispatcher) {
        coEvery { videoWatchLedgerDao.getEntry("maxine", "test-video-1") } returns null
        coEvery { videoWatchLedgerDao.claimFirstPassingAssessment("maxine", "test-video-1", any(), any()) } returns 1
        coEvery { videoWatchLedgerDao.getTotalAccreditedSeconds("maxine") } returnsMany listOf(0, 1800)

        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.openAssessment("test-video-1")
        // Answer all 5 questions correctly
        repeat(5) {
            vm.selectAssessmentOption("a")
            vm.checkAssessmentAnswer()
            vm.nextAssessmentQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { collectedBadgeDao.insert(match { it.badgeId == "badge_tarsier" }) }
        assertEquals(listOf("badge_tarsier"), vm.state.value.newlyAwardedBadgeIds)

        vm.onStickerRevealShown("badge_tarsier")
        assertEquals(emptyList<String>(), vm.state.value.newlyAwardedBadgeIds)
    }

    @Test
    fun `an insert ignored by a concurrent caregiver award is never reported as new`() = runTest(testDispatcher) {
        coEvery { videoWatchLedgerDao.getEntry("maxine", "test-video-1") } returns null
        coEvery { videoWatchLedgerDao.claimFirstPassingAssessment("maxine", "test-video-1", any(), any()) } returns 1
        coEvery { videoWatchLedgerDao.getTotalAccreditedSeconds("maxine") } returnsMany listOf(0, 1800)
        // Simulate the race G-A6 closes: the earned-set read saw no tarsier, but a
        // caregiver award lands first and our INSERT OR IGNORE returns -1.
        coEvery { collectedBadgeDao.insert(match { it.badgeId == "badge_tarsier" }) } returns -1L

        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.openAssessment("test-video-1")
        repeat(5) {
            vm.selectAssessmentOption("a")
            vm.checkAssessmentAnswer()
            vm.nextAssessmentQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<String>(), vm.state.value.newlyAwardedBadgeIds)
    }

    @Test
    fun `replaying same video assessment never awards extra stickers or watch time`() = runTest(testDispatcher) {
        val existingEntry = VideoWatchLedgerEntity(
            id = "maxine_test-video-1",
            childId = "maxine",
            mediaId = "test-video-1",
            subjectId = "science",
            accreditedSeconds = 1800,
            quizPassed = true,
            bestQuizScore = 1.0f,
            firstPassedAtEpochMillis = 1000L,
            lastWatchedAtEpochMillis = 1000L,
        )
        coEvery { videoWatchLedgerDao.getEntry("maxine", "test-video-1") } returns existingEntry
        coEvery { videoWatchLedgerDao.getTotalAccreditedSeconds("maxine") } returns 1800

        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.openAssessment("test-video-1")
        repeat(5) {
            vm.selectAssessmentOption("a")
            vm.checkAssessmentAnswer()
            vm.nextAssessmentQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        // Verify zero badge inserts and zero newly awarded sticker
        coVerify(exactly = 0) { collectedBadgeDao.insert(any()) }
        assertNull(vm.state.value.pendingStickerReveals.firstOrNull())
    }
}
