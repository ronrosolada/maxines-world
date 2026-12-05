package com.maxinesworld.featureparent

import com.maxinesworld.corecontent.ModuleCatalog
import com.maxinesworld.coredatabase.*
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.coremodel.LocalDateChangeSource
import com.maxinesworld.corenetwork.AppUpdateManager
import com.maxinesworld.corenetwork.AppUpdateResult
import java.io.File
import com.maxinesworld.corenetwork.VideoPrefetchManager
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featureauth.ParentSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ParentDashboardViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val childProfileDao = mockk<ChildProfileDao>(relaxed = true)
    private val rewardDao = mockk<RewardDao>(relaxed = true)
    private val lessonCompletionDao = mockk<LessonCompletionDao>(relaxed = true)
    private val moduleCatalog = mockk<ModuleCatalog>(relaxed = true)
    private val godModeManager = mockk<GodModeManager>(relaxed = true)
    private val badgeLoader = mockk<BadgeLoader>(relaxed = true)
    private val collectedBadgeDao = mockk<CollectedBadgeDao>(relaxed = true)
    private val videoWatchLedgerDao = mockk<VideoWatchLedgerDao>(relaxed = true)
    private val videoPrefetchManager = mockk<VideoPrefetchManager>(relaxed = true)
    private val appUpdateManager = mockk<AppUpdateManager>(relaxed = true)
    private lateinit var parentSession: ParentSession

    /** Hot flows standing in for Room's reactive streams. */
    private val childFlow = MutableStateFlow<ChildProfileEntity?>(null)
    private val rewardsFlow = MutableStateFlow<List<RewardEntity>>(emptyList())
    private val completionsFlow = MutableStateFlow<List<LessonCompletionEntity>>(emptyList())
    private val accreditedSecondsFlow = MutableStateFlow(0)
    private val ledgerFlow = MutableStateFlow<List<VideoWatchLedgerEntity>>(emptyList())
    private val todayFlow = MutableStateFlow(LocalDate.of(2026, 12, 4))
    private val badgeIdsFlow = MutableStateFlow<List<String>>(emptyList())
    private val localDateChangeSource = mockk<LocalDateChangeSource>()

    private lateinit var viewModel: ParentDashboardViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        every { childProfileDao.observeById(any()) } returns childFlow
        every { rewardDao.observeByChild(any()) } returns rewardsFlow
        every { lessonCompletionDao.observeByChild(any()) } returns completionsFlow
        every { videoWatchLedgerDao.observeTotalAccreditedSeconds(any()) } returns accreditedSecondsFlow
        every { videoWatchLedgerDao.observeLedger(any()) } returns ledgerFlow
        every { localDateChangeSource.observe(any()) } returns todayFlow
        every { collectedBadgeDao.observeBadgeIdsByChild(any()) } returns badgeIdsFlow
        coEvery { godModeManager.isEnabledNow(any()) } returns false

        // Caregiver actions require a live session; start one for the duration of each test.
        parentSession = ParentSession().apply { begin() }

        viewModel = ParentDashboardViewModel(
            childProfileDao = childProfileDao,
            rewardDao = rewardDao,
            lessonCompletionDao = lessonCompletionDao,
            moduleCatalog = moduleCatalog,
            godModeManager = godModeManager,
            badgeLoader = badgeLoader,
            collectedBadgeDao = collectedBadgeDao,
            videoWatchLedgerDao = videoWatchLedgerDao,
            videoPrefetchManager = videoPrefetchManager,
            appUpdateManager = appUpdateManager,
            parentSession = parentSession,
            wallClockGuard = mockk<WallClockGuard>().also {
                every { it.rollbackDetected() } returns kotlinx.coroutines.flow.flowOf(false)
            },
            localDateChangeSource = localDateChangeSource,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun loadAndWait(childId: String) {
        viewModel.load(childId)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun `load observes child data, available badges and earned badges reactively`() = runTest {
        val childId = "child_maxine"
        val badges = listOf(
            CollectibleBadge("badge_mammal_tarsier", "forest", "Tarsier", "Moon Eyed", "Fun fact"),
            CollectibleBadge("badge_bird_eagle", "sky", "Eagle", "Sky King", "Fun fact")
        )
        coEvery { badgeLoader.loadAll() } returns badges
        childFlow.value = ChildProfileEntity(
            id = childId,
            parentId = "parent",
            name = "Maxine",
            avatarId = "cat_orange_default",
            grade = 3,
            curriculum = "ph-matatag",
        )
        badgeIdsFlow.value = listOf("badge_mammal_tarsier")

        loadAndWait(childId)

        assertEquals("Maxine", viewModel.state.value.childName)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(2, viewModel.availableBadges.value.size)
        assertTrue(viewModel.earnedBadgeIds.value.contains("badge_mammal_tarsier"))
    }

    @Test
    fun `awardSticker inserts into collectedBadgeDao`() = runTest {
        val childId = "child_maxine"
        val badgeToAward = CollectibleBadge("badge_bird_eagle", "sky", "Eagle", "Sky King", "Fun fact")

        loadAndWait(childId)
        viewModel.awardSticker(childId, badgeToAward)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify {
            collectedBadgeDao.insert(match {
                it.childId == childId && it.badgeId == "badge_bird_eagle" && it.earnedDate == "parent_awarded"
            })
        }
    }

    @Test
    fun `revokeSticker deletes the badge row from collectedBadgeDao`() = runTest {
        val childId = "child_maxine"

        loadAndWait(childId)
        viewModel.revokeSticker(childId, "badge_mammal_tarsier")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) {
            collectedBadgeDao.deleteByChildAndBadgeId(childId, "badge_mammal_tarsier")
        }
    }

    @Test
    fun `revokeSticker removes the badge from earnedBadgeIds when the dao emits post-delete state`() = runTest {
        val childId = "child_maxine"
        badgeIdsFlow.value = listOf("badge_mammal_tarsier", "badge_bird_eagle")

        loadAndWait(childId)
        assertTrue(viewModel.earnedBadgeIds.value.contains("badge_mammal_tarsier"))

        viewModel.revokeSticker(childId, "badge_mammal_tarsier")
        testDispatcher.scheduler.advanceUntilIdle()

        // Simulate Room invalidating the observed query after the DELETE lands.
        badgeIdsFlow.value = listOf("badge_bird_eagle")
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.earnedBadgeIds.value.contains("badge_mammal_tarsier"))
        assertEquals(setOf("badge_bird_eagle"), viewModel.earnedBadgeIds.value)
    }

    @Test
    fun `dashboard state updates in real time without calling load again`() = runTest {
        val childId = "child_maxine"
        childFlow.value = ChildProfileEntity(
            id = childId,
            parentId = "parent",
            name = "Maxine",
            avatarId = "cat_orange_default",
            grade = 3,
            curriculum = "ph-matatag",
        )

        loadAndWait(childId)
        assertEquals(0, viewModel.state.value.totalStars)
        assertEquals(0, viewModel.state.value.accreditedWatchSeconds)

        // A new star is awarded elsewhere in the app while the dashboard stays open.
        rewardsFlow.value = listOf(
            RewardEntity(id = "r1", childId = childId, type = "STAR", subject = "mathematics", amount = 5),
            RewardEntity(id = "r2", childId = childId, type = "COIN", subject = "mathematics", amount = 10),
        )
        accreditedSecondsFlow.value = 600
        ledgerFlow.value = listOf(
            VideoWatchLedgerEntity(
                id = "${childId}_video-1", childId = childId, mediaId = "video-1",
                subjectId = "mathematics", quizPassed = true,
            ),
            VideoWatchLedgerEntity(
                id = "${childId}_video-2", childId = childId, mediaId = "video-2",
                subjectId = "mathematics", quizPassed = true,
            ),
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(5, viewModel.state.value.totalStars)
        assertEquals(10, viewModel.state.value.totalCoins)
        assertEquals(600, viewModel.state.value.accreditedWatchSeconds)
        assertEquals(2, viewModel.state.value.passedVideoCount)
    }

    @Test
    fun `load exposes Filipino proficiency and foundations progress reactively`() = runTest {
        val childId = "child_maxine"
        childFlow.value = ChildProfileEntity(
            id = childId, parentId = "parent", name = "Maxine",
            filipinoProficiency = "INTERMEDIATE",
        )
        completionsFlow.value = listOf(
            LessonCompletionEntity("c1", childId, "filipino-foundations-01", "a1", 1.0),
            LessonCompletionEntity("c2", childId, "filipino-foundations-05", "a2", 1.0),
            LessonCompletionEntity("c3", childId, "filipino-foundations-12", "a3", 1.0),
        )

        loadAndWait(childId)

        assertEquals("INTERMEDIATE", viewModel.state.value.filipinoProficiency)
        assertEquals(24, viewModel.state.value.foundationsProgress.sumOf { it.total })
        assertEquals(3, viewModel.state.value.foundationsProgress.sumOf { it.completed })

        childFlow.value = childFlow.value!!.copy(filipinoProficiency = "ADVANCED")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("ADVANCED", viewModel.state.value.filipinoProficiency)
    }

    @Test
    fun `onUpdateProficiency upserts copied child profile`() = runTest {
        val childId = "child_maxine"
        val child = ChildProfileEntity(id = childId, parentId = "parent", name = "Maxine")
        childFlow.value = child
        coEvery { childProfileDao.getById(childId) } returns child
        loadAndWait(childId)

        viewModel.onUpdateProficiency("INTERMEDIATE")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) {
            childProfileDao.upsert(match { it.id == childId && it.filipinoProficiency == "INTERMEDIATE" })
        }
    }

    @Test
    fun `onUpdateProficiency ignores unsupported values`() = runTest {
        loadAndWait("child_maxine")
        viewModel.onUpdateProficiency("FLUENT")
        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(exactly = 0) { childProfileDao.upsert(any()) }
    }

    @Test
    fun `prefetchMedia calls videoPrefetchManager and updates state message`() = runTest {
        coEvery { videoPrefetchManager.prefetchNextVideos(3) } returns 2
        every { videoPrefetchManager.getStorageUsedBytes() } returns 10485760L // 10 MB

        loadAndWait("child_maxine")
        viewModel.prefetchMedia(3)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { videoPrefetchManager.prefetchNextVideos(3) }
        assertEquals("Downloaded 2 lesson(s) for offline use", viewModel.state.value.prefetchStatusMessage)
        assertEquals(10f, viewModel.state.value.storageUsedMb, 0.01f)
    }

    @Test
    fun `clearMediaCache delegates to videoPrefetchManager`() = runTest {
        every { videoPrefetchManager.clearStorage() } returns 3
        every { videoPrefetchManager.getStorageUsedBytes() } returns 0L

        loadAndWait("child_maxine")
        viewModel.clearMediaCache()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { videoPrefetchManager.clearStorage() }
        assertEquals(0f, viewModel.state.value.storageUsedMb, 0.01f)
        assertEquals("Storage cleared", viewModel.state.value.prefetchStatusMessage)
    }

    @Test
    fun `expired session rejects every caregiver action`() = runTest {
        loadAndWait("child_maxine")
        parentSession.revoke()

        viewModel.revokeSticker("child_maxine", "badge_mammal_tarsier")
        viewModel.awardSticker("child_maxine", CollectibleBadge("badge_bird_eagle", "sky", "Eagle", "Sky King", "Fun fact"))
        viewModel.setGodModeEnabled("child_maxine", true)
        viewModel.clearMediaCache()
        viewModel.prefetchMedia(3)
        viewModel.downloadAndInstallUpdate()
        viewModel.onUpdateProficiency("INTERMEDIATE")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { collectedBadgeDao.deleteByChildAndBadgeId(any(), any()) }
        coVerify(exactly = 0) { collectedBadgeDao.insert(any()) }
        coVerify(exactly = 0) { godModeManager.setEnabled(any(), any()) }
        coVerify(exactly = 0) { videoPrefetchManager.clearStorage() }
        coVerify(exactly = 0) { videoPrefetchManager.prefetchNextVideos(any()) }
        coVerify(exactly = 0) { appUpdateManager.downloadVerifiedApk(any(), any(), any()) }
        coVerify(exactly = 0) { childProfileDao.upsert(any()) }
        assertTrue(
            "No update may start without a live session",
            viewModel.state.value.updateStatusMessage?.contains("Unlock") == true
        )
    }

    // WP5: the download can outlive the session; the installer must not.
    @Test
    fun `a download that finishes after revoke does not open the package installer`() = runTest {
        loadAndWait("child_maxine")
        val apk = File.createTempFile("update", ".apk").apply { writeText("apk") }
        coEvery {
            appUpdateManager.downloadVerifiedApk(any(), isNull(), any(), any())
        } coAnswers {
            parentSession.revoke()
            AppUpdateResult.ReadyToInstall(apk)
        }

        viewModel.downloadAndInstallUpdate()
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 0) { appUpdateManager.install(any(), any()) }
        assertFalse(viewModel.state.value.isUpdatingApp)
        assertEquals("Unlock again to install.", viewModel.state.value.updateStatusMessage)
        apk.delete()
    }

    // M-AUTH2: a privileged action re-checks the session at the moment it runs.

    @Test
    fun `awardSticker refuses to write after the session expired`() = runTest {
        parentSession.revoke()
        val badge = CollectibleBadge("badge_mammal_tarsier", "forest", "Tarsier", "Moon Eyed", "Fun fact")

        val awarded = viewModel.awardSticker("child_maxine", badge)
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse("expired session must not report success", awarded)
        coVerify(exactly = 0) { collectedBadgeDao.insert(any()) }
    }

    @Test
    fun `awardSticker writes while the session is live`() = runTest {
        val badge = CollectibleBadge("badge_mammal_tarsier", "forest", "Tarsier", "Moon Eyed", "Fun fact")

        val awarded = viewModel.awardSticker("child_maxine", badge)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(awarded)
        coVerify(exactly = 1) { collectedBadgeDao.insert(any()) }
    }

    @Test
    fun `dashboard reads subject progress and streak from the written learning tables`() = runTest {
        val childId = "child_maxine"
        childFlow.value = ChildProfileEntity(id = childId, parentId = "parent", name = "Maxine")
        val today = LocalDate.of(2026, 12, 4)
        val todayNoon = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val yesterday = today.minusDays(1)
        val yesterdayNoon = yesterday.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        // Two attempts at the same lesson: the failed first attempt must not survive as a
        // second "lesson completed", and must not drag accuracy below the latest result.
        completionsFlow.value = listOf(
            LessonCompletionEntity(
                "c0", childId, "math-g3-fractions-1", "a0", 0.4,
                passedOnFirstAttempt = false, completedAtEpochMillis = todayNoon - 60_000,
            ),
            LessonCompletionEntity(
                "c1", childId, "math-g3-fractions-1", "a1", 1.0,
                passedOnFirstAttempt = true, completedAtEpochMillis = todayNoon,
            ),
            LessonCompletionEntity(
                "c2", childId, "math-g3-shapes", "a2", 0.5,
                passedOnFirstAttempt = false, completedAtEpochMillis = todayNoon,
            ),
            LessonCompletionEntity(
                "c3", childId, "english-g3-nouns", "a3", 0.75,
                passedOnFirstAttempt = true, completedAtEpochMillis = todayNoon,
            ),
        )
        ledgerFlow.value = listOf(
            VideoWatchLedgerEntity(
                id = "${childId}_video-1", childId = childId, mediaId = "video-1",
                subjectId = "mathematics", accreditedSeconds = 300, quizPassed = true,
                firstPassedAtEpochMillis = yesterdayNoon,
            ),
            VideoWatchLedgerEntity(
                id = "${childId}_video-2", childId = childId, mediaId = "video-2",
                subjectId = "mathematics", accreditedSeconds = 120, quizPassed = false,
            ),
        )
        rewardsFlow.value = listOf(
            RewardEntity(
                id = "r_arena", childId = childId, type = "STAR", subject = "mathematics",
                amount = 1, earnedAt = todayNoon, metadata = "assessment_arena_passed:math-pack",
            ),
        )

        accreditedSecondsFlow.value = 420
        loadAndWait(childId)

        val math = viewModel.state.value.subjectProgress.first { it.subject == "mathematics" }
        assertEquals("one row per lesson, retries replaced", 2, math.lessonsCompleted)
        assertEquals(0.5f, math.accuracy, 0.001f)
        val english = viewModel.state.value.subjectProgress.first { it.subject == "english" }
        assertEquals(1, english.lessonsCompleted)
        assertEquals(1f, english.accuracy, 0.001f)
        assertEquals("only quiz-passed rows count", 1, viewModel.state.value.passedVideoCount)
        assertEquals("both latest attempts passed first try", 2, viewModel.state.value.masterySummary.mastered)
        assertEquals("one lesson still needs a retry", 1, viewModel.state.value.masterySummary.needsReview)
        assertEquals(420, viewModel.state.value.accreditedWatchSeconds)
        assertEquals("yesterday's video + today's lesson", 2, viewModel.state.value.streakDays)

        // The screen stays open past midnight; the streak window must follow the calendar.
        todayFlow.value = today.plusDays(2)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, viewModel.state.value.streakDays)
    }

    @Test
    fun `switching child cancels the previous child's collectors`() = runTest {
        val childA = MutableStateFlow<ChildProfileEntity?>(
            ChildProfileEntity(id = "child_a", parentId = "parent", name = "Ana"),
        )
        val childB = MutableStateFlow<ChildProfileEntity?>(
            ChildProfileEntity(id = "child_b", parentId = "parent", name = "Bea"),
        )
        every { childProfileDao.observeById("child_a") } returns childA
        every { childProfileDao.observeById("child_b") } returns childB

        loadAndWait("child_a")
        assertEquals("Ana", viewModel.state.value.childName)
        loadAndWait("child_b")
        assertEquals("Bea", viewModel.state.value.childName)

        // A late emission from the first child must not overwrite the second child's dashboard.
        childA.value = childA.value!!.copy(name = "Ana Updated")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("Bea", viewModel.state.value.childName)
    }

    @Test
    fun `a failing progress read shows an error and Retry rebuilds the pipeline`() = runTest {
        every { lessonCompletionDao.observeByChild(any()) } returns kotlinx.coroutines.flow.flow {
            throw IllegalStateException("database unavailable")
        }

        loadAndWait("child_maxine")

        assertEquals("Couldn't load progress", viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)

        // Retry must re-subscribe rather than leave the failed pipeline pinned.
        every { lessonCompletionDao.observeByChild(any()) } returns completionsFlow
        viewModel.retry()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(null, viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
    }
}
