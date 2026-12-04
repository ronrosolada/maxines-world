package com.maxinesworld.featurerewards

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredatabase.DailyQuestCompletionEntity
import com.maxinesworld.coredatabase.DailyQuestSetEntity
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.RewardBreakPolicy
import com.maxinesworld.coredatabase.RewardEntity
import com.maxinesworld.coredatabase.VideoWatchLedgerEntity
import com.maxinesworld.coredatabase.WallClockGuard
import com.maxinesworld.coredatabase.WallClockTrust
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyQuestRewardWriterTest {
    private lateinit var database: MaxinesDatabase
    private lateinit var writer: DailyQuestRewardWriter

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        writer = DailyQuestRewardWriter(
            database = database,
            dailyQuestSetDao = database.dailyQuestSetDao(),
            dailyQuestCompletionDao = database.dailyQuestCompletionDao(),
            rewardDao = database.rewardDao(),
            rewardBreakDao = database.rewardBreakDao(),
            playgroundUnlockReceiptDao = database.playgroundUnlockReceiptDao(),
            videoWatchLedgerDao = database.videoWatchLedgerDao(),
            wallClockGuard = WallClockGuard(context),
        )
        runBlocking {
            database.dailyQuestSetDao().insertIgnoring(
                DailyQuestSetEntity(
                    id = "child-1:2026-08-09",
                    childId = "child-1",
                    dayKey = "2026-08-09",
                    assignedQuestIds = "[\"video-1\",\"video-2\",\"video-3\"]",
                )
            )
            listOf("video-1", "video-2", "video-3").forEach { mediaId ->
                database.videoWatchLedgerDao().insertOrUpdate(
                    VideoWatchLedgerEntity(
                        id = "child-1:$mediaId",
                        childId = "child-1",
                        mediaId = mediaId,
                        subjectId = "mathematics",
                        accreditedSeconds = 900,
                        quizPassed = true,
                    ),
                )
            }
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun rewardBreakAndSanctuaryPieceAppearOnlyAtThreeOfThree() = runBlocking {
        val first = writer.reconcile("child-1", "2026-08-09", "video-1")
        val second = writer.reconcile("child-1", "2026-08-09", "video-2")

        assertTrue(!first.questComplete)
        assertTrue(!second.questComplete)
        assertNull(database.rewardBreakDao().getByQuestCompletion("child-1:2026-08-09"))
        assertEquals(0, database.rewardDao().getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE) ?: 0)

        val third = writer.reconcile("child-1", "2026-08-09", "video-3")

        assertTrue(third.questComplete)
        assertTrue(third.newlyAwarded)
        assertNotNull(third.sanctuaryPieceId)
        assertNotNull(third.rewardBreakId)
        assertEquals(1, database.rewardDao().getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE))
        val entitlement = database.rewardBreakDao().getByQuestCompletion("child-1:2026-08-09")
        assertNotNull(entitlement)
        assertEquals(RewardBreakPolicy.CREATED, entitlement?.state)
    }

    @Test
    fun completingTheThirdTargetAgainIsIdempotent() = runBlocking {
        writer.reconcile("child-1", "2026-08-09", "video-1")
        writer.reconcile("child-1", "2026-08-09", "video-2")
        val first = writer.reconcile("child-1", "2026-08-09", "video-3")
        val retry = writer.reconcile("child-1", "2026-08-09", "video-3")

        assertTrue(first.newlyAwarded)
        assertTrue(!retry.newlyAwarded)
        assertEquals(first.sanctuaryPieceId, retry.sanctuaryPieceId)
        assertEquals(1, database.rewardDao().getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE))
        assertEquals(first.rewardBreakId, retry.rewardBreakId)
    }

    @Test
    fun completedSanctuaryDoesNotMintDuplicatePiece() = runBlocking {
        SanctuaryCatalog.pieces.forEachIndexed { index, piece ->
            database.rewardDao().insert(
                RewardEntity(
                    id = "existing-piece-$index",
                    childId = "child-1",
                    type = DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE,
                    amount = 1,
                    metadata = piece.id,
                )
            )
        }

        writer.reconcile("child-1", "2026-08-09", "video-1")
        writer.reconcile("child-1", "2026-08-09", "video-2")
        val result = writer.reconcile("child-1", "2026-08-09", "video-3")

        assertTrue(result.questComplete)
        assertTrue(!result.newlyAwarded)
        assertNull(result.sanctuaryPieceId)
        assertEquals(SanctuaryCatalog.pieces.size, database.rewardDao()
            .getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE))
        assertNotNull(result.rewardBreakId)
    }

    @Test
    fun aBeginnerHomePhrasePlusOnePassedVideoCompletesTheQuest() = runBlocking {
        // C3 as a child would hit it: BEGINNER assignments prepend a home-phrase mission.
        database.dailyQuestSetDao().insertIgnoring(
            DailyQuestSetEntity(
                id = "beginner-1:2026-12-03",
                childId = "beginner-1",
                dayKey = "2026-12-03",
                assignedQuestIds = "[\"home-phrase:matatag-card-1\",\"video-9\"]",
            )
        )
        database.videoWatchLedgerDao().insertOrUpdate(
            VideoWatchLedgerEntity(
                id = "beginner-1:video-9",
                childId = "beginner-1",
                mediaId = "video-9",
                subjectId = "filipino",
                accreditedSeconds = 600,
                quizPassed = true,
            )
        )
        database.dailyQuestCompletionDao().insertIgnoring(
            DailyQuestCompletionEntity(
                id = "beginner-1:2026-12-03:home-phrase:matatag-card-1",
                childId = "beginner-1",
                dayKey = "2026-12-03",
                questId = "home-phrase:matatag-card-1",
                completionEventId = "home-phrase-practice:beginner-1:2026-12-03:matatag-card-1",
            )
        )

        val result = writer.reconcile("beginner-1", "2026-12-03", "video-9")

        assertTrue("the home-phrase mission must count", result.questComplete)
        assertTrue(result.newlyAwarded)
        assertEquals(
            1,
            database.rewardDao().getTotalByType("beginner-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE),
        )
        assertNotNull(database.rewardBreakDao().getByQuestCompletion("beginner-1:2026-12-03"))
        assertTrue(database.playgroundUnlockReceiptDao().existsByChildAndDay("beginner-1", "2026-12-03"))
    }

    @Test
    fun aHomePhraseRowWithoutAPassedVideoStillBlocksCompletion() = runBlocking {
        database.dailyQuestSetDao().insertIgnoring(
            DailyQuestSetEntity(
                id = "beginner-2:2026-12-03",
                childId = "beginner-2",
                dayKey = "2026-12-03",
                assignedQuestIds = "[\"home-phrase:matatag-card-1\",\"video-9\"]",
            )
        )
        database.dailyQuestCompletionDao().insertIgnoring(
            DailyQuestCompletionEntity(
                id = "beginner-2:2026-12-03:home-phrase:matatag-card-1",
                childId = "beginner-2",
                dayKey = "2026-12-03",
                questId = "home-phrase:matatag-card-1",
                completionEventId = "home-phrase-practice:beginner-2:2026-12-03:matatag-card-1",
            )
        )

        val result = writer.reconcile("beginner-2", "2026-12-03")

        assertTrue("a home-phrase row alone is not the whole quest", !result.questComplete)
        assertEquals(
            0,
            database.rewardDao().getTotalByType("beginner-2", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE) ?: 0,
        )
    }

    @Test
    fun lessonCompletionRowsCannotCompleteVideoMission() = runBlocking {
        database.dailyQuestCompletionDao().insertIgnoring(
            DailyQuestCompletionEntity(
                id = "child-1:2026-08-09:english-g3-m01-d01",
                childId = "child-1",
                dayKey = "2026-08-09",
                questId = "english-g3-m01-d01",
                completionEventId = "lesson-completion:child-1:english-g3-m01-d01",
            ),
        )

        val result = writer.reconcile("child-1", "2026-08-09", "english-g3-m01-d01")

        assertTrue(!result.questComplete)
        assertEquals(0, database.rewardDao().getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE) ?: 0)
    }

    @Test
    fun aBackwardsClockKeepsThePieceButMintsNoDayPass() = runBlocking {
        val untrustedWriter = DailyQuestRewardWriter(
            database = database,
            dailyQuestSetDao = database.dailyQuestSetDao(),
            dailyQuestCompletionDao = database.dailyQuestCompletionDao(),
            rewardDao = database.rewardDao(),
            rewardBreakDao = database.rewardBreakDao(),
            playgroundUnlockReceiptDao = database.playgroundUnlockReceiptDao(),
            videoWatchLedgerDao = database.videoWatchLedgerDao(),
            wallClockGuard = object : WallClockTrust {
                override suspend fun isTrustedNow(nowEpochMillis: Long) = false
            },
        )

        untrustedWriter.reconcile("child-1", "2026-08-09", "video-1")
        untrustedWriter.reconcile("child-1", "2026-08-09", "video-2")
        val result = untrustedWriter.reconcile("child-1", "2026-08-09", "video-3")

        assertTrue(result.questComplete)
        assertNull("no new reward break while the clock is untrusted", result.rewardBreakId)
        assertNull(database.rewardBreakDao().getByQuestCompletion("child-1:2026-08-09"))
        assertTrue(
            "no day-pass receipt while the clock is untrusted",
            !database.playgroundUnlockReceiptDao().existsByChildAndDay("child-1", "2026-08-09"),
        )
        assertEquals(
            "the already-earned sanctuary piece is kept",
            1,
            database.rewardDao().getTotalByType("child-1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE),
        )
    }
}
