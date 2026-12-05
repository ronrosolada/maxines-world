package com.maxinesworld.coredatabase

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression cover for 01/F-01: a stale pull must never erase a locally claimed
 * first pass. The pull path inserts with the canonical id and reconciles with a
 * single UPDATE ... MAX/OR statement, so these tests drive the DAO exactly as
 * ProgressSyncRepository does.
 */
@RunWith(AndroidJUnit4::class)
class VideoWatchLedgerMergeTest {
    private lateinit var db: MaxinesDatabase
    private lateinit var dao: VideoWatchLedgerDao

    private val childId = "child-1"
    private val mediaId = "media-1"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.videoWatchLedgerDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun canonicalRow(
        accreditedSeconds: Int = 120,
        quizPassed: Boolean = false,
        bestQuizScore: Float = 0f,
        firstPassedAt: Long? = null,
        lastWatchedAt: Long = 1_000L,
    ) = VideoWatchLedgerEntity(
        id = canonicalVideoLedgerId(childId, mediaId),
        childId = childId,
        mediaId = mediaId,
        subjectId = "science",
        accreditedSeconds = accreditedSeconds,
        quizPassed = quizPassed,
        bestQuizScore = bestQuizScore,
        firstPassedAtEpochMillis = firstPassedAt,
        lastWatchedAtEpochMillis = lastWatchedAt,
    )

    private suspend fun applyPull(
        serverId: String,
        accreditedSeconds: Int,
        quizPassed: Boolean,
        bestQuizScore: Float,
        firstPassedAt: Long?,
        lastWatchedAt: Long,
    ) {
        val pulled = canonicalRow(
            accreditedSeconds = accreditedSeconds,
            quizPassed = quizPassed,
            bestQuizScore = bestQuizScore,
            firstPassedAt = firstPassedAt,
            lastWatchedAt = lastWatchedAt,
        ).copy(id = serverId)

        dao.insertIgnoring(pulled.copy(id = canonicalVideoLedgerId(pulled.childId, pulled.mediaId)))
        dao.mergeRemoteValues(
            childId = pulled.childId,
            mediaId = pulled.mediaId,
            accreditedSeconds = pulled.accreditedSeconds,
            quizPassed = pulled.quizPassed,
            bestQuizScore = pulled.bestQuizScore,
            firstPassedAt = pulled.firstPassedAtEpochMillis,
            lastWatchedAt = pulled.lastWatchedAtEpochMillis,
        )
    }

    @Test
    fun staleUnpassedPullAfterClaimKeepsThePass() = runBlocking {
        dao.insertOrUpdate(canonicalRow(accreditedSeconds = 120))

        val claimedAt = 5_000L
        assertEquals(1, dao.claimFirstPassingAssessment(childId, mediaId, 0.9f, claimedAt))

        // A stale server copy arrives after the claim: unpassed, no score, no timestamp.
        applyPull(
            serverId = "server-row-1",
            accreditedSeconds = 60,
            quizPassed = false,
            bestQuizScore = 0f,
            firstPassedAt = null,
            lastWatchedAt = 2_000L,
        )

        val rows = dao.getAllByChild(childId)
        assertEquals(1, rows.size)
        val row = rows.single()
        assertEquals(canonicalVideoLedgerId(childId, mediaId), row.id)
        assertTrue(row.quizPassed)
        assertEquals(0.9f, row.bestQuizScore, 0.0001f)
        assertEquals(claimedAt, row.firstPassedAtEpochMillis)
        assertEquals(120, row.accreditedSeconds) // MAX(120, 60)
        assertEquals(1, dao.getPassedMediaIds(childId).size)

        // The pass is still a single claim: replay cannot award it twice.
        assertEquals(0, dao.claimFirstPassingAssessment(childId, mediaId, 1.0f, 9_000L))
    }

    @Test
    fun claimInterleavedBetweenPullInsertAndMergeSurvives() = runBlocking {
        // Pull inserts its row first, then the child finishes the assessment,
        // then the pull's merge statement runs — the ordering that used to lose the pass.
        dao.insertIgnoring(canonicalRow(accreditedSeconds = 60, quizPassed = false))
        assertEquals(1, dao.claimFirstPassingAssessment(childId, mediaId, 0.95f, 7_000L))

        dao.mergeRemoteValues(
            childId = childId,
            mediaId = mediaId,
            accreditedSeconds = 60,
            quizPassed = false,
            bestQuizScore = 0f,
            firstPassedAt = null,
            lastWatchedAt = 1_500L,
        )

        val row = dao.getAllByChild(childId).single()
        assertTrue(row.quizPassed)
        assertEquals(0.95f, row.bestQuizScore, 0.0001f)
        assertEquals(7_000L, row.firstPassedAtEpochMillis)
        assertEquals(60, row.accreditedSeconds)
    }

    @Test
    fun foreignServerIdNeverCreatesASecondRow() = runBlocking {
        dao.insertOrUpdate(canonicalRow(accreditedSeconds = 400, quizPassed = true, bestQuizScore = 0.8f, firstPassedAt = 3_000L))

        applyPull(
            serverId = "server-row-99",
            accreditedSeconds = 400,
            quizPassed = true,
            bestQuizScore = 0.8f,
            firstPassedAt = 3_000L,
            lastWatchedAt = 4_000L,
        )

        val rows = dao.getAllByChild(childId)
        assertEquals(1, rows.size)
        assertEquals(canonicalVideoLedgerId(childId, mediaId), rows.single().id)
        assertEquals(400, dao.getTotalAccreditedSeconds(childId))
    }

    @Test
    fun mergeTakesMaxAndEarliestValues() = runBlocking {
        dao.insertOrUpdate(
            canonicalRow(
                accreditedSeconds = 100,
                quizPassed = false,
                bestQuizScore = 0.5f,
                firstPassedAt = null,
                lastWatchedAt = 700L,
            )
        )

        applyPull(
            serverId = "server-row-2",
            accreditedSeconds = 300,
            quizPassed = true,
            bestQuizScore = 1.0f,
            firstPassedAt = 600L,
            lastWatchedAt = 800L,
        )

        val row = dao.getAllByChild(childId).single()
        assertTrue(row.quizPassed)
        assertEquals(300, row.accreditedSeconds)
        assertEquals(1.0f, row.bestQuizScore, 0.0001f)
        assertEquals(600L, row.firstPassedAtEpochMillis)
        assertEquals(800L, row.lastWatchedAtEpochMillis)
    }

    @Test
    fun pullIntoEmptyLedgerStoresTheCanonicalId() = runBlocking {
        applyPull(
            serverId = "server-row-3",
            accreditedSeconds = 240,
            quizPassed = true,
            bestQuizScore = 0.7f,
            firstPassedAt = 2_500L,
            lastWatchedAt = 2_600L,
        )

        val row = dao.getAllByChild(childId).single()
        assertEquals(canonicalVideoLedgerId(childId, mediaId), row.id)
        assertTrue(row.quizPassed)
        assertEquals(240, row.accreditedSeconds)
        assertFalse(row.id == "server-row-3")
    }

    @Test
    fun raiseBestScoreNeverLowersTheRow() = runBlocking {
        dao.insertIgnoring(
            canonicalRow(quizPassed = true, bestQuizScore = 1.0f, lastWatchedAt = 5_000L)
        )

        // A weaker replay must not erase the better score or move time backwards.
        dao.raiseBestScore(childId, mediaId, 0.4f, 4_000L)
        dao.raiseBestScore(childId, mediaId, 0.4f, 6_000L)

        val row = dao.getAllByChild(childId).single()
        assertEquals(1.0f, row.bestQuizScore, 0.0001f)
        assertEquals(6_000L, row.lastWatchedAtEpochMillis)
        assertTrue(row.quizPassed)
    }
}
