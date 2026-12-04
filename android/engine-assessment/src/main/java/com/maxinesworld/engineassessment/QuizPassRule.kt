package com.maxinesworld.engineassessment

import kotlin.math.ceil

/**
 * The single pass rule for every quiz surface (T2.2).
 *
 * A quiz is passed when the child answers at least 80% of the items correctly,
 * or the authored passing count if that is stricter. The rule lives here so the
 * video quiz, the Assessment Arena and both screens cannot drift apart again.
 */
object QuizPassRule {

    const val PASS_SHARE = 0.80

    fun requiredCorrect(total: Int, authoredPassing: Int?): Int {
        if (total <= 0) return 0
        val eightyPercent = ceil(PASS_SHARE * total).toInt()
        return maxOf(authoredPassing ?: 0, eightyPercent)
    }

    fun passed(correct: Int, total: Int, authoredPassing: Int?): Boolean {
        if (total <= 0) return false
        return correct >= requiredCorrect(total, authoredPassing)
    }

    fun perfect(correct: Int, total: Int): Boolean = total > 0 && correct == total
}
