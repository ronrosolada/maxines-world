package com.maxinesworld.featurelessonplayer

import com.maxinesworld.coremodel.MediaAssessment
import kotlin.random.Random

/** Stable quiz state kept independent from the quieter assessment presentation layer. */
data class MediaAssessmentQuizState(
    val mediaId: String,
    val questionIndex: Int = 0,
    val selectedOptionId: String? = null,
    val submitted: Boolean = false,
    val correctCount: Int = 0,
    val finished: Boolean = false,
    val isReplay: Boolean = false,
    val isPassed: Boolean = false,
    val rewardGranted: Boolean = false,
    val error: String? = null,
    val attemptNumber: Int = 1,
    val itemOrder: List<String> = emptyList(),
    val optionOrder: Map<String, List<String>> = emptyMap(),
    // Persisted with the quiz: a PENDING claim must resume after process death.
    val claimState: ClaimState = ClaimState.NONE,
    // Identity of this attempt; reward/evidence ids derive from it, so a retry
    // cannot post the same proof twice.
    val attemptId: String = "",
)

internal fun currentQuizItem(
    state: MediaAssessmentQuizState,
    assessment: MediaAssessment,
): com.maxinesworld.coremodel.MediaAssessmentItem? {
    val id = state.itemOrder.getOrNull(state.questionIndex)
    return if (id != null) assessment.items.firstOrNull { it.itemId == id }
    else assessment.items.getOrNull(state.questionIndex)
}

internal fun selectQuizOption(
    state: MediaAssessmentQuizState,
    optionId: String,
): MediaAssessmentQuizState {
    if (state.submitted || state.finished) return state
    return state.copy(selectedOptionId = optionId)
}

internal fun submitQuizAnswer(
    state: MediaAssessmentQuizState,
    assessment: MediaAssessment,
): MediaAssessmentQuizState {
    if (state.submitted || state.finished || state.selectedOptionId == null) return state
    val item = currentQuizItem(state, assessment) ?: return state
    val correct = state.selectedOptionId in item.correctOptionIds
    return state.copy(
        submitted = true,
        correctCount = state.correctCount + if (correct) 1 else 0,
    )
}

internal fun advanceQuiz(
    state: MediaAssessmentQuizState,
    assessment: MediaAssessment,
): MediaAssessmentQuizState {
    if (!state.submitted || state.finished) return state
    val count = state.itemOrder.size.takeIf { it > 0 } ?: assessment.items.size
    if (state.questionIndex >= count - 1) {
        return state.copy(finished = true)
    }
    return state.copy(
        questionIndex = state.questionIndex + 1,
        selectedOptionId = null,
        submitted = false,
    )
}

internal fun restartQuiz(
    state: MediaAssessmentQuizState,
    assessment: MediaAssessment,
    random: Random,
): MediaAssessmentQuizState {
    val order = buildQuizOrder(
        items = assessment.items.map { item -> item.itemId to item.options.map { it.id } },
        random = random,
    )
    return state.copy(
        questionIndex = 0,
        selectedOptionId = null,
        submitted = false,
        correctCount = 0,
        finished = false,
        isReplay = true,
        attemptNumber = state.attemptNumber + 1,
        itemOrder = order.itemOrder,
        optionOrder = order.optionOrder,
    )
}
