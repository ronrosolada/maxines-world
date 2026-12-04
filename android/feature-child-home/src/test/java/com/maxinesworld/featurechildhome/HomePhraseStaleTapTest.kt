package com.maxinesworld.featurechildhome

import com.maxinesworld.corecontent.AssessmentRepository
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.DailyQuestCompletionDao
import com.maxinesworld.coredatabase.DailyQuestSetDao
import com.maxinesworld.coredatabase.DailyQuestSetEntity
import com.maxinesworld.coredatabase.MasteryRecordDao
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.featureparent.CaregiverPhraseRepository
import com.maxinesworld.featurerewards.DailyQuestRewardWriter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3.3: tapping a home-phrase card that is no longer part of today's
 * assignment used to hit `require(questId in assigned)` and crash the app.
 */
class HomePhraseStaleTapTest {

    private val childId = "child-1"
    private val dayKey = "2026-12-04"

    private fun manager(setDao: DailyQuestSetDao): Pair<DailyQuestManager, Pair<DailyQuestCompletionDao, RewardDao>> {
        val completionDao = mockk<DailyQuestCompletionDao>(relaxed = true)
        val rewardDao = mockk<RewardDao>(relaxed = true)
        val manager = DailyQuestManager(
            mediaLibrary = mockk<MediaLibrary>(relaxed = true),
            assessmentRepository = mockk<AssessmentRepository>(relaxed = true),
            dailyQuestSetDao = setDao,
            dailyQuestCompletionDao = completionDao,
            masteryRecordDao = mockk<MasteryRecordDao>(relaxed = true),
            rewardDao = rewardDao,
            dailyQuestRewardWriter = mockk<DailyQuestRewardWriter>(relaxed = true),
            caregiverPhraseRepository = mockk<CaregiverPhraseRepository>(relaxed = true),
            childProfileDao = mockk<ChildProfileDao>(relaxed = true),
            videoWatchLedgerDao = mockk(relaxed = true),
        )
        return manager to (completionDao to rewardDao)
    }

    @Test
    fun `an unassigned home phrase is refused without writing anything`() = runTest {
        val setDao = mockk<DailyQuestSetDao>(relaxed = true)
        coEvery { setDao.getByChildAndDay(childId, dayKey) } returns DailyQuestSetEntity(
            id = "${childId}_$dayKey",
            childId = childId,
            dayKey = dayKey,
            assignedQuestIds = """["home-phrase:routine-thank-you"]""",
        )
        val (manager, daos) = manager(setDao)
        val (completionDao, rewardDao) = daos

        val accepted = manager.markHomePhrasePracticed(childId, dayKey, "home-phrase:greeting-good-morning")

        assertFalse(accepted)
        coVerify(exactly = 0) { completionDao.insertIgnoring(any()) }
        coVerify(exactly = 0) { rewardDao.insertIgnoring(any()) }
    }

    @Test
    fun `an id without the home phrase prefix is refused`() = runTest {
        val setDao = mockk<DailyQuestSetDao>(relaxed = true)
        coEvery { setDao.getByChildAndDay(childId, dayKey) } returns DailyQuestSetEntity(
            id = "${childId}_$dayKey",
            childId = childId,
            dayKey = dayKey,
            assignedQuestIds = """["home-phrase:routine-thank-you"]""",
        )
        val (manager, _) = manager(setDao)

        assertFalse(manager.markHomePhrasePracticed(childId, dayKey, "science-video-01"))
    }

    @Test
    fun `an assigned home phrase still completes`() = runTest {
        val setDao = mockk<DailyQuestSetDao>(relaxed = true)
        coEvery { setDao.getByChildAndDay(childId, dayKey) } returns DailyQuestSetEntity(
            id = "${childId}_$dayKey",
            childId = childId,
            dayKey = dayKey,
            assignedQuestIds = """["home-phrase:routine-thank-you"]""",
        )
        val (manager, daos) = manager(setDao)
        val (completionDao, _) = daos

        assertTrue(manager.markHomePhrasePracticed(childId, dayKey, "home-phrase:routine-thank-you"))
        coVerify(exactly = 1) { completionDao.insertIgnoring(any()) }
    }
}
