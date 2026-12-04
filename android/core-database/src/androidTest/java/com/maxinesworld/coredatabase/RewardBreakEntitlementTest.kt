package com.maxinesworld.coredatabase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RewardBreakEntitlementTest {
    private lateinit var db: MaxinesDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            MaxinesDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun dailyEntitlementInsertIsFirstWriteWins() = runBlocking {
        val dao = db.rewardBreakDao()
        val key = RewardBreakPolicy.dailyQuestCompletionId("child-1", "2026-08-04")
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-1", "child-1", key, 100L))
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-2", "child-1", key, 200L))

        val saved = dao.getByQuestCompletion(key)
        assertNotNull(saved)
        assertEquals("break-1", saved!!.id)
        assertEquals(100L, saved.createdAtEpochMillis)
    }

    @Test
    fun entitlementCanStartOnceAndConsumeOnce() = runBlocking {
        val dao = db.rewardBreakDao()
        val key = RewardBreakPolicy.dailyQuestCompletionId("child-1", "2026-08-04")
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-1", "child-1", key, 100L))

        assertEquals(1, dao.startIfCreated("break-1", "child-1", 1_000L))
        assertEquals(0, dao.startIfCreated("break-1", "child-1", 2_000L))
        val active = dao.getById("break-1")
        assertEquals(RewardBreakPolicy.ACTIVE, active!!.state)
        assertEquals(1_000L, active.startedAtEpochMillis)

        assertEquals(1, dao.consumeIfUnconsumed("break-1", "child-1", 3_000L))
        assertEquals(0, dao.consumeIfUnconsumed("break-1", "child-1", 4_000L))
        val consumed = dao.getById("break-1")
        assertEquals(RewardBreakPolicy.CONSUMED, consumed!!.state)
        assertEquals(3_000L, consumed.consumedAtEpochMillis)
        assertEquals(0L, consumed.remainingMillis)
    }

    @Test
    fun wrongChildCannotStartOrConsumeAnEntitlement() = runBlocking {
        val dao = db.rewardBreakDao()
        val key = RewardBreakPolicy.dailyQuestCompletionId("child-1", "2026-08-04")
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-1", "child-1", key, 100L))

        assertEquals(0, dao.startIfCreated("break-1", "child-2", 1_000L))
        assertEquals(0, dao.consumeIfUnconsumed("break-1", "child-2", 2_000L))
        assertEquals(RewardBreakPolicy.CREATED, dao.getById("break-1")!!.state)
    }

    @Test
    fun miniGameResultInsertIsFirstWriteWins() = runBlocking {
        val dao = db.miniGameResultDao()
        val first = MiniGameResultEntity(
            sessionId = "session-1",
            idempotencyKey = "break-1:cat-cafe-dash",
            rewardBreakId = "break-1",
            childId = "child-1",
            gameId = "cat-cafe-dash",
            startedAtEpochMillis = 1_000L,
            endedAtEpochMillis = 2_000L,
            roundsCompleted = 1,
            successfulActions = 2,
            pawTokensEarned = 3,
        )
        val retry = first.copy(
            sessionId = "session-2",
            endedAtEpochMillis = 9_000L,
            successfulActions = 99,
        )

        dao.insert(first)
        dao.insert(retry)

        val saved = dao.getByIdempotencyKey(first.idempotencyKey)
        assertNotNull(saved)
        assertEquals("session-1", saved!!.sessionId)
        assertEquals(2, saved.successfulActions)
    }

    @Test
    fun pausingFreezesRemainingAndResumingReanchorsOnce() = runBlocking {
        val dao = db.rewardBreakDao()
        val key = RewardBreakPolicy.dailyQuestCompletionId("child-1", "2026-08-04")
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-1", "child-1", key, 1_000L))
        assertEquals(1, dao.startIfCreated("break-1", "child-1", 1_000L))

        // Nine minutes later the host pauses with five minutes still unspent.
        assertEquals(1, dao.pauseActive("break-1", "child-1", 300_000L))
        val paused = dao.getById("break-1")!!
        assertNull(paused.startedAtEpochMillis)
        assertEquals(300_000L, paused.remainingMillis)
        assertEquals(300_000L, RewardBreakPolicy.remainingAt(paused, 900_000L))

        // Only the owning child can resume, and only once.
        assertEquals(0, dao.resumePaused("break-1", "child-2", 950_000L))
        assertEquals(1, dao.resumePaused("break-1", "child-1", 950_000L))
        assertEquals(0, dao.resumePaused("break-1", "child-1", 960_000L))

        val resumed = dao.getById("break-1")!!
        assertEquals(950_000L, resumed.startedAtEpochMillis)
        assertEquals(300_000L, RewardBreakPolicy.remainingAt(resumed, 950_000L))
        assertEquals(290_000L, RewardBreakPolicy.remainingAt(resumed, 960_000L))
    }

    @Test
    fun dayPassAllowsThreeSessionsThenRefusesTheFourthAtomically() = runBlocking {
        val dao = db.rewardBreakDao()
        val key = RewardBreakPolicy.dailyQuestCompletionId("child-1", "2026-12-04")
        dao.insertIgnoring(RewardBreakPolicy.newEntitlement("break-1", "child-1", key, 1_000L))

        repeat(RewardBreakPolicy.MAX_DAY_PASS_SESSIONS) { index ->
            assertEquals(
                1,
                dao.claimDayPassSession(
                    id = "break-1",
                    childId = "child-1",
                    startedAtEpochMillis = 1_000L + index,
                    remaining = RewardBreakPolicy.DEFAULT_DURATION_MILLIS,
                    maxSessions = RewardBreakPolicy.MAX_DAY_PASS_SESSIONS,
                ),
            )
        }

        assertEquals(
            0,
            dao.claimDayPassSession(
                id = "break-1",
                childId = "child-1",
                startedAtEpochMillis = 2_000L,
                remaining = RewardBreakPolicy.DEFAULT_DURATION_MILLIS,
                maxSessions = RewardBreakPolicy.MAX_DAY_PASS_SESSIONS,
            ),
        )
        assertEquals(3, dao.getById("break-1")!!.dayPassSessions)
    }
}
