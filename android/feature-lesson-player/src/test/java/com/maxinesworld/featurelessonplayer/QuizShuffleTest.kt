package com.maxinesworld.featurelessonplayer

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** T2.1: an attempt gets a fresh item and option order; scoring stays id-based. */
class QuizShuffleTest {

    private val authored = (1..10).map { "q$it" to listOf("a", "b", "c", "d") }

    @Test
    fun `item and option order are permutations of the authored content`() {
        val order = buildQuizOrder(authored, Random(42))

        assertEquals(authored.map { it.first }.toSet(), order.itemOrder.toSet())
        assertEquals(10, order.itemOrder.size)
        order.itemOrder.forEach { itemId ->
            val authoredIds = authored.first { it.first == itemId }.second
            assertEquals(authoredIds.toSet(), order.optionOrder.getValue(itemId).toSet())
            assertEquals(4, order.optionOrder.getValue(itemId).size)
        }
    }

    @Test
    fun `the first attempt is not the authored order`() {
        val order = buildQuizOrder(authored, Random(42))
        assertNotEquals(authored.map { it.first }, order.itemOrder)
    }

    @Test
    fun `a retake gets a different order`() {
        val first = buildQuizOrder(authored, Random(1))
        val second = buildQuizOrder(authored, Random(2))

        assertNotEquals(first.itemOrder, second.itemOrder)
    }

    @Test
    fun `rendering follows the stored option order and falls back when absent`() {
        val options = listOf("a", "b", "c", "d")
        val ordered = orderedOptions(options, listOf("c", "a", "d", "b"), id = { it })
        assertEquals(listOf("c", "a", "d", "b"), ordered)

        val fallback = orderedOptions(options, emptyList(), id = { it })
        assertEquals(options, fallback)
    }

    @Test
    fun `labels follow position, not the option id`() {
        assertEquals("A", optionLabel(0))
        assertEquals("D", optionLabel(3))
        assertFalse(optionLabel(0) == "c")
        assertEquals("Z", optionLabel(25))
    }
}
