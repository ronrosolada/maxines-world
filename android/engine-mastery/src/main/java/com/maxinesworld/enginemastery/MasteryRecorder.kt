package com.maxinesworld.enginemastery

import com.maxinesworld.coredatabase.MasteryRecordDao
import com.maxinesworld.coredatabase.MasteryRecordEntity
import com.maxinesworld.coredatabase.ProgressEventDao
import com.maxinesworld.coredatabase.ProgressEventEntity
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * T7.3: the single writer for mastery evidence.
 *
 * Learning surfaces call this inside the transaction that already records their
 * reward, so an event and the thing it describes commit or roll back together.
 * The skill's mastery row is recomputed from every event for that skill instead
 * of being incremented, which keeps retries and replays from inflating a level.
 */
@Singleton
class MasteryRecorder @Inject constructor(
    private val progressEventDao: ProgressEventDao,
    private val masteryRecordDao: MasteryRecordDao,
    private val masteryEngine: MasteryEngine,
) {

    suspend fun record(
        childId: String,
        skillId: String,
        lessonId: String,
        activityId: String,
        eventType: String,
        accuracy: Double,
        attempts: Int = 1,
        hintsUsed: Int = 0,
        responseTimeMs: Long = 0,
        timestamp: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        // Callers that retry a claim pass their attempt id so the insert is idempotent.
        id: String = UUID.randomUUID().toString(),
    ) {
        if (childId.isBlank() || skillId.isBlank()) return

        val event = ProgressEventEntity(
            id = id,
            childId = childId,
            skillId = skillId,
            lessonId = lessonId,
            activityId = activityId,
            eventType = eventType,
            accuracy = accuracy.coerceIn(0.0, 1.0),
            attempts = attempts,
            hintsUsed = hintsUsed,
            responseTimeMs = responseTimeMs,
            timestamp = timestamp,
        )
        progressEventDao.insertIgnoring(event)

        val events = progressEventDao.getByChildAndSkill(childId, skillId)
            .map { it.toModel() }
            .sortedBy { it.timestamp }
        val state = masteryEngine.computeMastery(events, zone)
        val lifetimeAccuracy = if (events.isEmpty()) 0.0 else events.map { it.accuracy }.average()

        masteryRecordDao.upsert(
            MasteryRecordEntity(
                id = "${childId}_$skillId",
                childId = childId,
                skillId = skillId,
                state = state.name,
                accuracy = lifetimeAccuracy,
                totalAttempts = events.size,
                lastActivityAt = timestamp,
                nextReviewAt = timestamp + masteryEngine.nextReviewDays(state) * DAY_MILLIS,
            )
        )
    }

    private fun ProgressEventEntity.toModel() = com.maxinesworld.coremodel.ProgressEvent(
        id = id,
        childId = childId,
        skillId = skillId,
        lessonId = lessonId,
        activityId = activityId,
        eventType = eventType,
        accuracy = accuracy,
        attempts = attempts,
        hintsUsed = hintsUsed,
        responseTimeMs = responseTimeMs,
        timestamp = timestamp,
        syncStatus = syncStatus,
    )

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}
