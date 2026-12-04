package com.maxinesworld.enginemastery

import com.maxinesworld.coremodel.MasteryState
import com.maxinesworld.coremodel.ProgressEvent
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class MasteryEngineTest {

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }

    private lateinit var engine: MasteryEngine

    @Before
    fun setup() {
        engine = MasteryEngine()
    }

    @Test
    fun `no events returns NOT_STARTED`() {
        assertEquals(MasteryState.NOT_STARTED, engine.computeMastery(emptyList()))
    }

    @Test
    fun `single low attempt returns INTRODUCED`() {
        val events = listOf(createEvent(accuracy = 0.5))
        assertEquals(MasteryState.INTRODUCED, engine.computeMastery(events))
    }

    @Test
    fun `2-4 good attempts returns PRACTICING`() {
        val events = (1..3).map { createEvent(accuracy = 0.85) }
        assertEquals(MasteryState.PRACTICING, engine.computeMastery(events))
    }

    @Test
    fun `10 perfect attempts returns MASTERED`() {
        // Engine audit requirements: ≥2 distinct activity types AND ≥2 calendar days
        val events = (1..10).map { i ->
            createEvent(
                accuracy = 1.0,
                activityId = if (i % 2 == 0) "lesson_quiz_a" else "lesson_quiz_b",
                timestamp = DAY_MS * (i / 3 + 1), // spans several days
            )
        }
        assertEquals(MasteryState.MASTERED, engine.computeMastery(events))
    }

    @Test
    fun `5-9 good attempts returns PROFICIENT`() {
        val events = (1..7).map { createEvent(accuracy = 0.85) }
        assertEquals(MasteryState.PROFICIENT, engine.computeMastery(events))
    }

    @Test
    fun `poor accuracy with many attempts returns NEEDS_REVIEW`() {
        val events = (1..10).map { createEvent(accuracy = 0.3) }
        assertEquals(MasteryState.NEEDS_REVIEW, engine.computeMastery(events))
    }

    @Test
    fun `two attempts on the same Manila calendar day are not delayed review`() {
        val manila = ZoneId.of("Asia/Manila")
        fun at(hour: Int, minute: Int) = java.time.ZonedDateTime
            .of(2026, 12, 4, hour, minute, 0, 0, manila)
            .toInstant().toEpochMilli()

        val events = (1..10).map { i ->
            createEvent(
                accuracy = 1.0,
                activityId = if (i % 2 == 0) "video_assessment" else "assessment_arena",
                timestamp = at(if (i % 2 == 0) 7 else 8, 30),
            )
        }

        // Same local day => distinctDays == 1 => cannot be MASTERED even though
        // lifetime accuracy, activity variety and attempt count all qualify.
        assertEquals(MasteryState.PROFICIENT, engine.computeMastery(events, manila))
    }

    @Test
    fun `recent failures outweigh a healthy lifetime average`() {
        val events = (1..5).map { createEvent(accuracy = 1.0, timestamp = 1_000L + it) } +
            (1..5).map { createEvent(accuracy = 0.4, timestamp = 2_000L + it) }

        // Lifetime 0.7, last five 0.0 of 5 correct => NEEDS_REVIEW.
        assertEquals(MasteryState.NEEDS_REVIEW, engine.computeMastery(events))
    }

    @Test
    fun `next review days are correct per state`() {
        assertEquals(0, engine.nextReviewDays(MasteryState.NOT_STARTED))
        assertEquals(1, engine.nextReviewDays(MasteryState.INTRODUCED))
        assertEquals(3, engine.nextReviewDays(MasteryState.PRACTICING))
        assertEquals(7, engine.nextReviewDays(MasteryState.PROFICIENT))
        assertEquals(30, engine.nextReviewDays(MasteryState.MASTERED))
        assertEquals(1, engine.nextReviewDays(MasteryState.NEEDS_REVIEW))
    }

    private fun createEvent(accuracy: Double, activityId: String = "test_activity", timestamp: Long = System.currentTimeMillis()) = ProgressEvent(
        id = "ev_${System.nanoTime()}",
        childId = "test_child",
        skillId = "test_skill",
        lessonId = "test_lesson",
        activityId = activityId,
        eventType = "answer",
        accuracy = accuracy,
        timestamp = timestamp,
    )
}
