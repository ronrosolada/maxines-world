package com.maxinesworld.featurelessonplayer

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.corecontent.AssessmentRepository
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RewardEntity
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.coremodel.AssessmentPack
import com.maxinesworld.coremodel.AssessmentPackMetadata
import com.maxinesworld.coremodel.AssessmentQuestionItem
import com.maxinesworld.engineassessment.QuizPassRule
import com.maxinesworld.enginemastery.MasteryRecorder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class AssessmentArenaUiState(
    val isLoading: Boolean = true,
    val selectedSubjectId: String = "mathematics",
    val selectedCurriculum: String = "ph",
    val packs: List<AssessmentPackMetadata> = emptyList(),
    val currentPack: AssessmentPack? = null,
    val activeQuiz: ActiveAssessmentQuizState? = null,
    val passedPackIds: Set<String> = emptySet(),
    val totalStarsEarned: Int = 0,
    val totalTokensEarned: Int = 0,
    val showCelebrationDialog: Boolean = false,
    val error: String? = null,
)

/** WP3: a pass is only celebrated once its reward transaction committed. */
enum class ClaimState { NONE, PENDING, COMMITTED, FAILED }

data class ActiveAssessmentQuizState(
    val packId: String,
    val language: String = "en",
    val items: List<AssessmentQuestionItem>,
    val currentIndex: Int = 0,
    val selectedOptionId: String? = null,
    val isAnswerSubmitted: Boolean = false,
    val isCorrect: Boolean = false,
    val isHintVisible: Boolean = false,
    val correctCount: Int = 0,
    val isFinished: Boolean = false,
    val isPassed: Boolean = false,
    val isPractice: Boolean = false,
    val total: Int = 0,
    val passingCorrect: Int = 0,
    val earnedStars: Int = 0,
    val earnedTokens: Int = 0,
    val attemptNumber: Int = 1,
    val itemOrder: List<String> = emptyList(),
    val optionOrder: Map<String, List<String>> = emptyMap(),
    val attemptId: String = UUID.randomUUID().toString(),
    val claimState: ClaimState = ClaimState.NONE,
)

internal fun ActiveAssessmentQuizState.currentItem(): AssessmentQuestionItem? {
    val key = itemOrder.getOrNull(currentIndex)
    return if (key != null) items.firstOrNull { it.sequence.toString() == key } else items.getOrNull(currentIndex)
}

@HiltViewModel
class AssessmentArenaViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val assessmentRepository: AssessmentRepository,
    private val rewardDao: RewardDao,
    private val transactionRunner: RoomTransactionRunner,
    private val masteryRecorder: MasteryRecorder,
    private val quizRandom: QuizRandomSource,
) : ViewModel() {

    val childId: String = savedStateHandle["childId"] ?: "default_child"
    private val initialSubject: String = savedStateHandle.get<String>("subject")?.takeIf { it.isNotBlank() }
        ?: "mathematics"

    private val _state = MutableStateFlow(
        AssessmentArenaUiState(selectedSubjectId = initialSubject)
    )
    val state: StateFlow<AssessmentArenaUiState> = _state.asStateFlow()

    init {
        loadCatalog()
        observeRewards()
        // A-3: the stored quiz wins over the route argument, so a restored quiz
        // can never be restarted at question 1 by the navigation effect.
        if (!restoreQuizIfPresent()) {
            savedStateHandle.get<String>(NAV_PACK_ID)?.takeIf { it.isNotBlank() }?.let(::startQuiz)
        }
    }

    private fun loadCatalog() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val catalog = assessmentRepository.getCatalog()
            _state.update {
                it.copy(
                    isLoading = false,
                    packs = catalog.packs,
                    selectedSubjectId = initialSubject.ifBlank { "mathematics" },
                )
            }
        }
    }

    private fun observeRewards() {
        val actualChildId = childId.ifBlank { "default_child" }
        viewModelScope.launch {
            rewardDao.observeByChild(actualChildId).collect { rewards ->
                val passed = rewards
                    .filter { it.metadata.startsWith("assessment_arena_passed:") }
                    .map { it.metadata.removePrefix("assessment_arena_passed:") }
                    .toSet()
                _state.update { it.copy(passedPackIds = passed) }
            }
        }
    }

    /**
     * T6.4: a quiz in progress must survive the process being killed. Only the
     * pack id and the progress fields are stored; the questions themselves are
     * reloaded from the catalog, so a content update cannot resurrect stale
     * items. The attempt's shuffle is stored because the default random source
     * is time-seeded and cannot be replayed.
     */
    private fun persistQuiz(quiz: ActiveAssessmentQuizState?) {
        if (quiz == null) {
            ARENA_KEYS.forEach { savedStateHandle.remove<Any>(it) }
            return
        }
        savedStateHandle[KEY_PACK] = quiz.packId
        savedStateHandle[KEY_INDEX] = quiz.currentIndex
        savedStateHandle[KEY_SELECTED] = quiz.selectedOptionId
        savedStateHandle[KEY_SUBMITTED] = quiz.isAnswerSubmitted
        savedStateHandle[KEY_CORRECT] = quiz.isCorrect
        savedStateHandle[KEY_HINT] = quiz.isHintVisible
        savedStateHandle[KEY_CORRECT_COUNT] = quiz.correctCount
        savedStateHandle[KEY_FINISHED] = quiz.isFinished
        savedStateHandle[KEY_PASSED] = quiz.isPassed
        savedStateHandle[KEY_PRACTICE] = quiz.isPractice
        savedStateHandle[KEY_ATTEMPT] = quiz.attemptNumber
        savedStateHandle[KEY_TOTAL] = quiz.total
        savedStateHandle[KEY_PASSING] = quiz.passingCorrect
        savedStateHandle[KEY_STARS] = quiz.earnedStars
        savedStateHandle[KEY_TOKENS] = quiz.earnedTokens
        savedStateHandle[KEY_ATTEMPT_ID] = quiz.attemptId
        savedStateHandle[KEY_CLAIM] = quiz.claimState.name
        savedStateHandle[KEY_ITEM_ORDER] = ArrayList(quiz.itemOrder)
        savedStateHandle[KEY_OPTION_ORDER] = HashMap(
            quiz.optionOrder.mapValues { (_, options) -> ArrayList(options) }
        )
    }

    /**
     * A-3: synchronous "is there a stored quiz" answer, so `init` can decide
     * between restoring and honouring the route's pack argument. Restore and a
     * pending claim resume in the same coroutine, in that order.
     */
    private fun restoreQuizIfPresent(): Boolean {
        val packId = savedStateHandle.get<String>(KEY_PACK) ?: return false
        viewModelScope.launch {
            val loaded = assessmentRepository.getPack(packId)
            val items = loaded?.let(::usableItems).orEmpty()
            val storedOrder = savedStateHandle.get<ArrayList<String>>(KEY_ITEM_ORDER)
            val orderSize = storedOrder?.size ?: 0
            val index = savedStateHandle.get<Int>(KEY_INDEX) ?: 0
            val orderIds = storedOrder.orEmpty().toSet()
            val packIds = items.map { it.sequence.toString() }.toSet()
            if (loaded == null || items.size < MIN_QUIZ_ITEMS || index !in 0 until orderSize ||
                orderIds != packIds
            ) {
                persistQuiz(null)
                return@launch
            }
            val pack = loaded.copy(items = items)
            val storedOptions = savedStateHandle.get<HashMap<String, ArrayList<String>>>(KEY_OPTION_ORDER)
            val restoredClaim = savedStateHandle.get<String>(KEY_CLAIM)
                ?.let { name -> runCatching { ClaimState.valueOf(name) }.getOrDefault(ClaimState.NONE) }
                ?: ClaimState.NONE
            val quiz = ActiveAssessmentQuizState(
                packId = pack.id,
                language = pack.language,
                items = pack.items,
                currentIndex = index,
                selectedOptionId = savedStateHandle.get<String>(KEY_SELECTED),
                isAnswerSubmitted = savedStateHandle.get<Boolean>(KEY_SUBMITTED) ?: false,
                isCorrect = savedStateHandle.get<Boolean>(KEY_CORRECT) ?: false,
                isHintVisible = savedStateHandle.get<Boolean>(KEY_HINT) ?: false,
                correctCount = savedStateHandle.get<Int>(KEY_CORRECT_COUNT) ?: 0,
                isFinished = savedStateHandle.get<Boolean>(KEY_FINISHED) ?: false,
                isPassed = savedStateHandle.get<Boolean>(KEY_PASSED) ?: false,
                isPractice = savedStateHandle.get<Boolean>(KEY_PRACTICE) ?: false,
                total = savedStateHandle.get<Int>(KEY_TOTAL) ?: pack.items.size,
                passingCorrect = savedStateHandle.get<Int>(KEY_PASSING) ?: 0,
                earnedStars = savedStateHandle.get<Int>(KEY_STARS) ?: 0,
                earnedTokens = savedStateHandle.get<Int>(KEY_TOKENS) ?: 0,
                attemptNumber = savedStateHandle.get<Int>(KEY_ATTEMPT) ?: 1,
                itemOrder = storedOrder.orEmpty().toList(),
                optionOrder = storedOptions?.mapValues { it.value.toList() }.orEmpty(),
                attemptId = savedStateHandle.get<String>(KEY_ATTEMPT_ID) ?: UUID.randomUUID().toString(),
                claimState = restoredClaim,
            )
            _state.update {
                it.copy(isLoading = false, currentPack = pack, activeQuiz = quiz)
            }
            // A pass that died between "finished" and "committed" resumes here.
            if (quiz.claimState == ClaimState.PENDING) {
                claim(quiz)
            }
        }
        return true
    }

    fun selectSubject(subjectId: String) {
        _state.update {
            it.copy(
                selectedSubjectId = subjectId,
                currentPack = null,
                activeQuiz = null,
                error = null,
            )
        }
    }

    fun selectCurriculum(curriculum: String) {
        _state.update { it.copy(selectedCurriculum = curriculum) }
    }

    /**
     * T6.5: a single corrupt question must not take down the whole pack. Drop
     * items with no key or a key that points at a missing option, log how many
     * were dropped, and let the caller decide whether enough remain to play.
     */
    private fun usableItems(pack: AssessmentPack): List<AssessmentQuestionItem> {
        val valid = pack.items.filter { item ->
            val optionIds = item.options.map { option -> option.id }.toSet()
            item.correctOptionIds.isNotEmpty() && item.correctOptionIds.all { it in optionIds }
        }
        val dropped = pack.items.size - valid.size
        if (dropped > 0) {
            Log.w("AssessmentArena", "Dropped $dropped malformed item(s) from pack ${pack.id}")
        }
        return valid
    }

    fun startQuiz(packId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            val loaded = assessmentRepository.getPack(packId)
            val items = loaded?.let(::usableItems).orEmpty()
            if (loaded == null || items.size < MIN_QUIZ_ITEMS) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = QUIZ_LOAD_ERROR,
                        currentPack = null,
                        activeQuiz = null,
                    )
                }
                return@launch
            }
            val pack = loaded.copy(items = items)
            val meta = _state.value.packs.firstOrNull { it.id == pack.id }
            val order = buildQuizOrder(
                items = pack.items.map { item -> item.sequence.toString() to item.options.map { it.id } },
                random = quizRandom.randomFor(1),
            )
            val quiz = ActiveAssessmentQuizState(
                packId = pack.id,
                language = pack.language,
                items = pack.items,
                currentIndex = 0,
                selectedOptionId = null,
                isAnswerSubmitted = false,
                isCorrect = false,
                correctCount = 0,
                isFinished = false,
                isPassed = false,
                total = pack.items.size,
                passingCorrect = QuizPassRule.requiredCorrect(pack.items.size, meta?.passingCount),
                attemptNumber = 1,
                itemOrder = order.itemOrder,
                optionOrder = order.optionOrder,
            )
            _state.update {
                it.copy(
                    isLoading = false,
                    currentPack = pack,
                    activeQuiz = quiz,
                    error = null,
                )
            }
            persistQuiz(quiz)
        }
    }

    fun toggleHint() {
        val quiz = _state.value.activeQuiz ?: return
        val updated = quiz.copy(isHintVisible = !quiz.isHintVisible)
        _state.update {
            it.copy(activeQuiz = updated)
        }
        persistQuiz(updated)
    }

    fun selectOption(optionId: String) {
        val quiz = _state.value.activeQuiz ?: return
        if (quiz.isAnswerSubmitted) return
        val updated = quiz.copy(selectedOptionId = optionId)
        _state.update {
            it.copy(activeQuiz = updated)
        }
        persistQuiz(updated)
    }

    fun submitAnswer() {
        val quiz = _state.value.activeQuiz ?: return
        if (quiz.selectedOptionId == null || quiz.isAnswerSubmitted) return
        val currentItem = quiz.currentItem() ?: return
        val isCorrect = quiz.selectedOptionId in currentItem.correctOptionIds
        val newCorrectCount = if (isCorrect) quiz.correctCount + 1 else quiz.correctCount

        val updated = quiz.copy(
            isAnswerSubmitted = true,
            isCorrect = isCorrect,
            correctCount = newCorrectCount,
        )
        _state.update {
            it.copy(activeQuiz = updated)
        }
        persistQuiz(updated)
    }

    fun nextQuestion() {
        val quiz = _state.value.activeQuiz ?: return
        // Finishing twice must never record two attempts or two celebrations.
        if (quiz.isFinished) return
        if (!quiz.isAnswerSubmitted) return

        val nextIndex = quiz.currentIndex + 1
        val count = quiz.itemOrder.size.takeIf { it > 0 } ?: quiz.items.size
        if (nextIndex < count) {
            val updated = quiz.copy(
                currentIndex = nextIndex,
                selectedOptionId = null,
                isAnswerSubmitted = false,
                isCorrect = false,
            )
            _state.update {
                it.copy(activeQuiz = updated)
            }
            persistQuiz(updated)
        } else {
            // Quiz finished! One pass rule for every surface (T2.2); a retake
            // after a pass is practice and grants nothing (T2.3).
            val total = quiz.total.takeIf { it > 0 } ?: quiz.items.size
            val passed = QuizPassRule.passed(quiz.correctCount, total, quiz.passingCorrect)
            val isPractice = quiz.packId in _state.value.passedPackIds
            val needsClaim = passed && !isPractice
            // WP3: commit first, celebrate after. Stars stay at zero until the
            // reward transaction reports success.
            val finishedQuiz = quiz.copy(
                isFinished = true,
                isPassed = passed,
                isPractice = isPractice,
                earnedStars = 0,
                earnedTokens = 0,
                claimState = if (needsClaim) ClaimState.PENDING else ClaimState.COMMITTED,
            )
            _state.update {
                it.copy(activeQuiz = finishedQuiz, showCelebrationDialog = false)
            }
            persistQuiz(finishedQuiz)

            if (needsClaim) {
                claim(finishedQuiz)
            } else if (!passed && !isPractice) {
                recordFailedAttempt(finishedQuiz)
            }
        }
    }

    /**
     * WP3: stars become visible only after [writeArenaPass] returns. A failed
     * write leaves the quiz on screen with a Retry instead of a false reward.
     */
    private fun claim(quiz: ActiveAssessmentQuizState) {
        val total = quiz.total.takeIf { it > 0 } ?: quiz.items.size
        val stars = when {
            !quiz.isPassed || quiz.isPractice -> 0
            QuizPassRule.perfect(quiz.correctCount, total) -> 15
            else -> 10
        }
        val tokens = if (quiz.isPassed && !quiz.isPractice) 2 else 0
        val accuracy = if (total == 0) 0.0 else quiz.correctCount.toDouble() / total.toDouble()
        viewModelScope.launch {
            val result = try {
                writeArenaPass(quiz.packId, stars, tokens, accuracy, quiz.attemptId)
                ClaimState.COMMITTED
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Log.e("AssessmentArena", "claim failed for ${quiz.packId}", error)
                ClaimState.FAILED
            }
            _state.update { current ->
                val active = current.activeQuiz
                // A stale attempt (restart/exit while the write was in flight)
                // must not overwrite the new state.
                if (active?.attemptId != quiz.attemptId) return@update current
                val done = active.copy(
                    claimState = result,
                    earnedStars = if (result == ClaimState.COMMITTED) stars else 0,
                    earnedTokens = if (result == ClaimState.COMMITTED) tokens else 0,
                )
                current.copy(
                    activeQuiz = done,
                    showCelebrationDialog = result == ClaimState.COMMITTED &&
                        done.isPassed && !done.isPractice,
                )
            }
            persistQuiz(_state.value.activeQuiz)
        }
    }

    /** Retry after a failed claim. Stars are recomputed from the same pass rule. */
    fun retryClaim() {
        val quiz = _state.value.activeQuiz ?: return
        if (quiz.claimState != ClaimState.FAILED) return
        val pending = quiz.copy(claimState = ClaimState.PENDING, earnedStars = 0, earnedTokens = 0)
        _state.update { it.copy(activeQuiz = pending, showCelebrationDialog = false) }
        persistQuiz(pending)
        claim(pending)
    }

    private fun recordFailedAttempt(quiz: ActiveAssessmentQuizState) {
        val total = quiz.total.takeIf { it > 0 } ?: quiz.items.size
        val subject = _state.value.selectedSubjectId
        val skillId = if (subject.isBlank()) quiz.packId else "$subject:${quiz.packId}"
        viewModelScope.launch {
            runCatching {
                transactionRunner.run {
                    masteryRecorder.record(
                        id = "arena:${childId.ifBlank { "default_child" }}:${quiz.packId}:${quiz.attemptId}",
                        childId = childId.ifBlank { "default_child" },
                        skillId = skillId,
                        lessonId = quiz.packId,
                        activityId = "assessment_arena",
                        eventType = "ARENA_FAILED",
                        accuracy = if (total == 0) 0.0 else quiz.correctCount.toDouble() / total.toDouble(),
                    )
                }
            }
        }
    }

    /**
     * Writes everything the pass earns in one transaction. A-11: the mastery
     * evidence id is derived from the attempt, so a retried claim cannot record
     * the same pass twice ([MasteryRecorder] inserts evidence ignoring
     * duplicates).
     */
    private suspend fun writeArenaPass(
        packId: String,
        stars: Int,
        tokens: Int,
        accuracy: Double,
        attemptId: String,
    ) {
        val actualChildId = childId.ifBlank { "default_child" }
        val subject = _state.value.selectedSubjectId
        val now = System.currentTimeMillis()
        // Deterministic ids + IGNORE make an arena pack's stars/coins a ONE-TIME
        // reward — Retake after a pass is reward-free (no replay farming), and
        // the canonical "STAR" type is what the balances actually read.
        // G-A7: both rows commit or neither does. A crash between two bare
        // inserts used to leave a star with no token.
        transactionRunner.run {
            var starRowId = -1L
            if (stars > 0) {
                starRowId = rewardDao.insertIgnoring(
                    RewardEntity(
                        id = "assessment-arena:$actualChildId:$packId:STAR",
                        childId = actualChildId,
                        type = "STAR",
                        subject = subject,
                        amount = stars,
                        earnedAt = now,
                        metadata = "assessment_arena_passed:$packId",
                    )
                )
            }
            if (tokens > 0) {
                rewardDao.insertIgnoring(
                    RewardEntity(
                        id = "assessment-arena:$actualChildId:$packId:COIN",
                        childId = actualChildId,
                        type = "COIN",
                        subject = subject,
                        amount = tokens,
                        earnedAt = now,
                        metadata = "assessment_arena_passed:$packId",
                    )
                )
            }
            // T7.3: only the attempt that actually claimed the one-time reward
            // becomes mastery evidence; a retake after a pass is practice.
            if (stars > 0 && starRowId != -1L) {
                masteryRecorder.record(
                    id = "arena:$actualChildId:$packId:$attemptId",
                    childId = actualChildId,
                    skillId = if (subject.isBlank()) packId else "$subject:$packId",
                    lessonId = packId,
                    activityId = "assessment_arena",
                    eventType = "ARENA_PASSED",
                    accuracy = accuracy,
                    timestamp = now,
                )
            }
        }
    }

    fun dismissCelebration() {
        _state.update { it.copy(showCelebrationDialog = false) }
    }

    fun exitQuiz() {
        _state.update { it.copy(activeQuiz = null, currentPack = null, showCelebrationDialog = false) }
        persistQuiz(null)
    }

    fun restartQuiz() {
        val quiz = _state.value.activeQuiz ?: return
        val pack = _state.value.currentPack ?: return
        val nextAttempt = quiz.attemptNumber + 1
        val order = buildQuizOrder(
            items = pack.items.map { item -> item.sequence.toString() to item.options.map { it.id } },
            random = quizRandom.randomFor(nextAttempt),
        )
        val restarted = quiz.copy(
            currentIndex = 0,
            selectedOptionId = null,
            isAnswerSubmitted = false,
            isCorrect = false,
            isHintVisible = false,
            correctCount = 0,
            isFinished = false,
            isPassed = false,
            isPractice = false,
            earnedStars = 0,
            earnedTokens = 0,
            attemptNumber = nextAttempt,
            itemOrder = order.itemOrder,
            optionOrder = order.optionOrder,
            attemptId = UUID.randomUUID().toString(),
            claimState = ClaimState.NONE,
        )
        _state.update {
            it.copy(
                activeQuiz = restarted,
                showCelebrationDialog = false,
            )
        }
        persistQuiz(restarted)
    }

    private companion object {
        const val NAV_PACK_ID = "packId"
        const val KEY_PACK = "arena_pack_id"
        const val KEY_INDEX = "arena_current_index"
        const val KEY_SELECTED = "arena_selected_option"
        const val KEY_SUBMITTED = "arena_answer_submitted"
        const val KEY_CORRECT = "arena_is_correct"
        const val KEY_HINT = "arena_hint_visible"
        const val KEY_CORRECT_COUNT = "arena_correct_count"
        const val KEY_FINISHED = "arena_finished"
        const val KEY_PASSED = "arena_passed"
        const val KEY_PRACTICE = "arena_practice"
        const val KEY_ATTEMPT = "arena_attempt_number"
        const val KEY_TOTAL = "arena_total"
        const val KEY_PASSING = "arena_passing_correct"
        const val KEY_STARS = "arena_earned_stars"
        const val KEY_TOKENS = "arena_earned_tokens"
        const val KEY_ATTEMPT_ID = "arena_attempt_id"
        const val KEY_CLAIM = "arena_claim_state"
        const val KEY_ITEM_ORDER = "arena_item_order"
        const val KEY_OPTION_ORDER = "arena_option_order"

        const val MIN_QUIZ_ITEMS = 5
        const val QUIZ_LOAD_ERROR = "Hindi ma-load ang pagsusulit."

        val ARENA_KEYS = listOf(
            KEY_PACK, KEY_INDEX, KEY_SELECTED, KEY_SUBMITTED, KEY_CORRECT, KEY_HINT,
            KEY_CORRECT_COUNT, KEY_FINISHED, KEY_PASSED, KEY_PRACTICE, KEY_ATTEMPT,
            KEY_TOTAL, KEY_PASSING, KEY_STARS, KEY_TOKENS, KEY_ATTEMPT_ID, KEY_CLAIM,
            KEY_ITEM_ORDER, KEY_OPTION_ORDER,
        )
    }
}