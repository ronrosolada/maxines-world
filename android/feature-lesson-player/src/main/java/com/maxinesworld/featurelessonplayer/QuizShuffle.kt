package com.maxinesworld.featurelessonplayer

import javax.inject.Inject
import kotlin.random.Random

/**
 * T2.1: a quiz attempt must not replay the same items in the same order right
 * after showing the answers. Both the video quiz and the Arena shuffle once per
 * attempt, using a seed that is not fixed, and render the labels from the
 * position so the option ids stay stable for scoring.
 */
open class QuizRandomSource @Inject constructor() {
    open fun randomFor(attemptNumber: Int): Random =
        Random(System.nanoTime() xor attemptNumber.toLong())
}

data class QuizOrder(
    val itemOrder: List<String>,
    val optionOrder: Map<String, List<String>>,
)

fun buildQuizOrder(
    items: List<Pair<String, List<String>>>,
    random: Random,
): QuizOrder {
    val itemOrder = items.map { it.first }.shuffled(random)
    val optionOrder = itemOrder.associateWith { itemId ->
        items.first { it.first == itemId }.second.shuffled(random)
    }
    return QuizOrder(itemOrder, optionOrder)
}

/**
 * Returns the options in the attempt's order. Falls back to the authored order
 * for state created before T2.1 or in tests that do not build an order.
 */
fun <T> orderedOptions(
    options: List<T>,
    order: List<String>?,
    id: (T) -> String,
): List<T> {
    if (order.isNullOrEmpty()) return options
    val byId = options.associateBy(id)
    val ordered = order.mapNotNull { byId[it] }
    return if (ordered.size == options.size) ordered else options
}

fun optionLabel(index: Int): String = ('A' + index).toString()
