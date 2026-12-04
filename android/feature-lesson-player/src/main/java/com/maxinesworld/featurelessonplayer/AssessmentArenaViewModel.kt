package com.maxinesworld.featurelessonplayer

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
import dagger.hilt.android.lifecycle.HiltViewModel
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
)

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
)

internal fun ActiveAssessmentQuizState.currentItem(): AssessmentQuestionItem? {
    val key = itemOrder.getOrNull(currentIndex)
    return if (key != null) items.firstOrNull { it.sequence.toString() == key } else items.getOrNull(currentIndex)
}

@HiltViewModel
class AssessmentArenaViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val assessmentRepository: AssessmentRepository,
    private val rewardDao: RewardDao,
    private val transactionRunner: RoomTransactionRunner,
    private val quizRandom: QuizRandomSource,
) : ViewModel() {

    val childId: String = savedStateHandle["childId"] ?: "default_child"
    private val initialSubject: String = savedStateHandle.get<String>("subject")?.takeIf { it.isNotBlank() } ?: "mathematics"

    private val _state = MutableStateFlow(
        AssessmentArenaUiState(selectedSubjectId = initialSubject)
    )
    val state: StateFlow<AssessmentArenaUiState> = _state.asStateFlow()

    init {
        loadCatalog()
        observeRewards()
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

    fun selectSubject(subjectId: String) {
        _state.update { it.copy(selectedSubjectId = subjectId, currentPack = null, activeQuiz = null) }
    }

    fun selectCurriculum(curriculum: String) {
        _state.update { it.copy(selectedCurriculum = curriculum) }
    }

    fun startQuiz(packId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val pack = assessmentRepository.getPack(packId)
            if (pack != null && pack.items.isNotEmpty()) {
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
                    )
                }
            } else {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    
    fun toggleHint() {
        val quiz = _state.value.activeQuiz ?: return
        _state.update {
            it.copy(activeQuiz = quiz.copy(isHintVisible = !quiz.isHintVisible))
        }
    }

    fun selectOption(optionId: String) {
        val quiz = _state.value.activeQuiz ?: return
        if (quiz.isAnswerSubmitted) return
        _state.update {
            it.copy(activeQuiz = quiz.copy(selectedOptionId = optionId))
        }
    }

    fun submitAnswer() {
        val quiz = _state.value.activeQuiz ?: return
        if (quiz.selectedOptionId == null || quiz.isAnswerSubmitted) return
        val currentItem = quiz.currentItem() ?: return
        val isCorrect = quiz.selectedOptionId in currentItem.correctOptionIds
        val newCorrectCount = if (isCorrect) quiz.correctCount + 1 else quiz.correctCount

        _state.update {
            it.copy(
                activeQuiz = quiz.copy(
                    isAnswerSubmitted = true,
                    isCorrect = isCorrect,
                    correctCount = newCorrectCount,
                )
            )
        }
    }

    fun nextQuestion() {
        val quiz = _state.value.activeQuiz ?: return
        if (!quiz.isAnswerSubmitted) return

        val nextIndex = quiz.currentIndex + 1
        val count = quiz.itemOrder.size.takeIf { it > 0 } ?: quiz.items.size
        if (nextIndex < count) {
            _state.update {
                it.copy(
                    activeQuiz = quiz.copy(
                        currentIndex = nextIndex,
                        selectedOptionId = null,
                        isAnswerSubmitted = false,
                        isCorrect = false,
                    )
                )
            }
        } else {
            // Quiz finished! One pass rule for every surface (T2.2); a retake
            // after a pass is practice and grants nothing (T2.3).
            val total = quiz.total.takeIf { it > 0 } ?: quiz.items.size
            val passed = QuizPassRule.passed(quiz.correctCount, total, quiz.passingCorrect)
            val isPractice = quiz.packId in _state.value.passedPackIds
            val starsAwarded = when {
                !passed || isPractice -> 0
                QuizPassRule.perfect(quiz.correctCount, total) -> 15
                else -> 10
            }
            val tokensAwarded = if (passed && !isPractice) 2 else 0

            if (passed && !isPractice) {
                awardRewards(quiz.packId, starsAwarded, tokensAwarded)
            }

            _state.update {
                it.copy(
                    activeQuiz = quiz.copy(
                        isFinished = true,
                        isPassed = passed,
                        isPractice = isPractice,
                        earnedStars = starsAwarded,
                        earnedTokens = tokensAwarded,
                    ),
                    showCelebrationDialog = passed && !isPractice,
                )
            }
        }
    }

    private fun awardRewards(packId: String, stars: Int, tokens: Int) {
        val actualChildId = childId.ifBlank { "default_child" }
        val subject = _state.value.selectedSubjectId
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            // Deterministic ids + IGNORE make an arena pack's stars/coins a ONE-TIME
            // reward — Retake after a pass is reward-free (no replay farming), and
            // the canonical "STAR" type is what the balances actually read.
            // G-A7: both rows commit or neither does. A crash between two bare
            // inserts used to leave a star with no token.
            transactionRunner.run {
                if (stars > 0) {
                    rewardDao.insertIgnoring(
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
            }
        }
    }

    fun dismissCelebration() {
        _state.update { it.copy(showCelebrationDialog = false) }
    }

    fun exitQuiz() {
        _state.update { it.copy(activeQuiz = null, currentPack = null, showCelebrationDialog = false) }
    }

    fun restartQuiz() {
        val quiz = _state.value.activeQuiz ?: return
        val pack = _state.value.currentPack ?: return
        val nextAttempt = quiz.attemptNumber + 1
        val order = buildQuizOrder(
            items = pack.items.map { item -> item.sequence.toString() to item.options.map { it.id } },
            random = quizRandom.randomFor(nextAttempt),
        )
        _state.update {
            it.copy(
                activeQuiz = quiz.copy(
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
                ),
                showCelebrationDialog = false,
            )
        }
    }
}
