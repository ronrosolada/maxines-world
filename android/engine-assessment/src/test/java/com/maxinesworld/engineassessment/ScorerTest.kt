package com.maxinesworld.engineassessment

import com.maxinesworld.engineactivity.ActivityResult
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ScorerTest {

    private lateinit var scorer: Scorer

    @Before
    fun setup() {
        scorer = Scorer()
    }

    @Test
    fun `empty results returns zero accuracy`() {
        assertEquals(0.0, scorer.computeAccuracy(emptyList()), 0.001)
    }

    @Test
    fun `all correct returns 1 point 0`() {
        val results = listOf(
            ActivityResult("a1", true, 1, 0, 100),
            ActivityResult("a2", true, 1, 0, 200)
        )
        assertEquals(1.0, scorer.computeAccuracy(results), 0.001)
    }

    @Test
    fun `half correct returns 0 point 5`() {
        val results = listOf(
            ActivityResult("a1", true, 1, 0, 100),
            ActivityResult("a2", false, 2, 1, 300)
        )
        assertEquals(0.5, scorer.computeAccuracy(results), 0.001)
    }

    @Test
    fun `pass threshold respected`() {
        val results = listOf(
            ActivityResult("a1", true, 1, 0, 100),
            ActivityResult("a2", true, 1, 0, 200),
            ActivityResult("a3", true, 1, 0, 300),
            ActivityResult("a4", true, 1, 0, 400),
            ActivityResult("a5", false, 1, 0, 500) // 4/5 = 0.8
        )
        assertTrue(scorer.hasPassed(results, 0.8))
        assertFalse(scorer.hasPassed(results, 0.85))
    }

    @Test
    fun `correct on a later attempt earns no credit`() {
        val results = listOf(
            ActivityResult("a1", true, 1, 0, 100),
            ActivityResult("a2", true, 2, 1, 900)
        )
        assertEquals(0.5, scorer.computeAccuracy(results), 0.001)
    }

    @Test
    fun `retried items stay in the denominator`() {
        val results = listOf(
            ActivityResult("a1", true, 2, 0, 100),
            ActivityResult("a2", true, 3, 1, 200),
            ActivityResult("a3", false, 1, 0, 300)
        )
        assertEquals(0.0, scorer.computeAccuracy(results), 0.001)
    }

    @Test
    fun `retry cannot rescue a failing score`() {
        // Three first-try mistakes and two retried successes: no item is
        // first-try correct, so the score is 0/5 regardless of the retries.
        val results = listOf(
            ActivityResult("a1", false, 1, 0, 100),
            ActivityResult("a2", false, 1, 0, 200),
            ActivityResult("a3", false, 1, 0, 300),
            ActivityResult("a4", true, 2, 0, 400),
            ActivityResult("a5", true, 2, 0, 500)
        )
        assertEquals(0.0, scorer.computeAccuracy(results), 0.001)
        assertFalse(scorer.hasPassed(results, 0.6))
    }
}
