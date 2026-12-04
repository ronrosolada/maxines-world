package com.maxinesworld.engineassessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizPassRuleTest {

    @Test
    fun `five item quiz with authored four needs four`() {
        assertEquals(4, QuizPassRule.requiredCorrect(5, 4))
        assertTrue(QuizPassRule.passed(4, 5, 4))
        assertFalse(QuizPassRule.passed(3, 5, 4))
    }

    @Test
    fun `ten item quiz needs eight`() {
        assertEquals(8, QuizPassRule.requiredCorrect(10, 8))
        assertTrue(QuizPassRule.passed(8, 10, 8))
        assertFalse(QuizPassRule.passed(7, 10, 8))
    }

    @Test
    fun `twelve items with no authored passing count needs ten`() {
        assertEquals(10, QuizPassRule.requiredCorrect(12, null))
        assertTrue(QuizPassRule.passed(10, 12, null))
        assertFalse(QuizPassRule.passed(9, 12, null))
    }

    @Test
    fun `authored passing count stricter than eighty percent wins`() {
        assertEquals(9, QuizPassRule.requiredCorrect(10, 9))
    }

    @Test
    fun `empty quiz never passes`() {
        assertFalse(QuizPassRule.passed(0, 0, null))
        assertFalse(QuizPassRule.perfect(0, 0))
    }

    @Test
    fun `perfect requires every item`() {
        assertTrue(QuizPassRule.perfect(10, 10))
        assertFalse(QuizPassRule.perfect(9, 10))
    }
}
