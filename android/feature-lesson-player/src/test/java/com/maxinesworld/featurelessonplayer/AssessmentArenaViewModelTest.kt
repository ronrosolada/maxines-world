package com.maxinesworld.featurelessonplayer

import androidx.lifecycle.SavedStateHandle
import com.maxinesworld.corecontent.AssessmentRepository
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RewardEntity
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.enginemastery.MasteryRecorder
import com.maxinesworld.coremodel.AssessmentCatalog
import com.maxinesworld.coremodel.AssessmentPack
import com.maxinesworld.coremodel.AssessmentPackMetadata
import com.maxinesworld.coremodel.AssessmentQuestionItem
import com.maxinesworld.coremodel.AssessmentQuestionOption
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssessmentArenaViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val assessmentRepository = mockk<AssessmentRepository>()
    private val rewardDao = mockk<RewardDao>(relaxed = true)
    private val masteryRecorder = mockk<MasteryRecorder>(relaxed = true)

    private val sampleItems = (1..10).map { seq ->
        AssessmentQuestionItem(
            sequence = seq,
            prompt = "Question $seq",
            options = listOf(
                AssessmentQuestionOption("a", "Option A"),
                AssessmentQuestionOption("b", "Option B"),
                AssessmentQuestionOption("c", "Option C"),
                AssessmentQuestionOption("d", "Option D"),
            ),
            correctOptionIds = listOf("a"),
            explanation = "Explanation $seq",
            hint = "Hint $seq",
        )
    }

    private val samplePack = AssessmentPack(
        id = "math-g3-ph",
        subjectId = "mathematics",
        curriculum = "ph",
        curriculumName = "Philippine DepEd",
        flagEmoji = "🇵🇭",
        language = "fil",
        title = "Grade 3 Math: PH",
        description = "Test Description",
        badgeKey = "badge_math_ph",
        items = sampleItems,
    )

    private val sampleMetadata = AssessmentPackMetadata(
        id = "math-g3-ph",
        subjectId = "mathematics",
        curriculum = "ph",
        curriculumName = "Philippine DepEd",
        flagEmoji = "🇵🇭",
        language = "fil",
        title = "Grade 3 Math: PH",
        description = "Test Description",
        badgeKey = "badge_math_ph",
        questionCount = 10,
        passingCount = 8,
        file = "assessment-packs/math-g3-ph.json",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coEvery { assessmentRepository.getCatalog() } returns AssessmentCatalog(
            schemaVersion = 1,
            packs = listOf(sampleMetadata),
        )
        coEvery { assessmentRepository.getPack("math-g3-ph") } returns samplePack
        every { rewardDao.observeByChild("child_maxine") } returns flowOf(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private var transactionDepth = 0
    private var insertsSeenInTransaction = 0

    private val transactionRunner = object : com.maxinesworld.coredatabase.RoomTransactionRunner(mockk<com.maxinesworld.coredatabase.MaxinesDatabase>()) {
        override suspend fun <T> run(block: suspend () -> T): T {
            transactionDepth++
            try {
                return block()
            } finally {
                transactionDepth--
            }
        }
    }

    private fun createViewModel(
        childId: String = "child_maxine",
        subject: String = "mathematics",
        handle: SavedStateHandle = SavedStateHandle(mapOf("childId" to childId, "subject" to subject)),
        runner: RoomTransactionRunner = transactionRunner,
    ): AssessmentArenaViewModel {
        return AssessmentArenaViewModel(
            savedStateHandle = handle,
            assessmentRepository = assessmentRepository,
            rewardDao = rewardDao,
            transactionRunner = runner,
            masteryRecorder = masteryRecorder,
            quizRandom = SeededQuizRandomSource(),
        )
    }

    @Test
    fun `loadCatalog sets packs and initial subject correctly`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.state.value.isLoading)
        assertEquals(1, vm.state.value.packs.size)
        assertEquals("mathematics", vm.state.value.selectedSubjectId)
    }

    @Test
    fun `startQuiz initializes active quiz state`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertNotNull(quiz)
        assertEquals("math-g3-ph", quiz?.packId)
        assertEquals("fil", quiz?.language)
        assertEquals(10, quiz?.items?.size)
        assertEquals(0, quiz?.currentIndex)
        assertFalse(quiz?.isAnswerSubmitted == true)
    }

    @Test
    fun `toggleHint changes hint visibility`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.state.value.activeQuiz?.isHintVisible == true)
        vm.toggleHint()
        assertTrue(vm.state.value.activeQuiz?.isHintVisible == true)
    }

    @Test
    fun `selectOption and submitAnswer updates score and feedback`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        vm.selectOption("a")
        assertEquals("a", vm.state.value.activeQuiz?.selectedOptionId)

        vm.submitAnswer()
        val quiz = vm.state.value.activeQuiz
        assertTrue(quiz?.isAnswerSubmitted == true)
        assertTrue(quiz?.isCorrect == true)
        assertEquals(1, quiz?.correctCount)
    }

    @Test
    fun `complete quiz with 10 correct awards 15 stars and 2 tokens once`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        for (i in 0 until 10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertTrue(quiz?.isFinished == true)
        assertTrue(quiz?.isPassed == true)
        assertEquals(10, quiz?.correctCount)
        assertEquals(15, quiz?.earnedStars)
        assertEquals(2, quiz?.earnedTokens)
        assertTrue(vm.state.value.showCelebrationDialog)

        coVerify {
            rewardDao.insertIgnoring(match {
                it.childId == "child_maxine" && it.type == "STAR" && it.amount == 15
            })
            rewardDao.insertIgnoring(match {
                it.childId == "child_maxine" && it.type == "COIN" && it.amount == 2
            })
        }
    }

    @Test
    fun `arena stars and tokens are written inside one transaction`() = runTest(testDispatcher) {
        coEvery { rewardDao.insertIgnoring(any()) } answers {
            if (transactionDepth > 0) insertsSeenInTransaction++
            1L
        }
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        for (i in 0 until 10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, insertsSeenInTransaction)
        assertEquals(0, transactionDepth)
    }

    @Test
    fun `five item pack passes at four using the authored passing count`() = runTest(testDispatcher) {
        val fiveItems = sampleItems.take(5)
        coEvery { assessmentRepository.getCatalog() } returns AssessmentCatalog(
            schemaVersion = 1,
            packs = listOf(sampleMetadata.copy(questionCount = 5, passingCount = 4)),
        )
        coEvery { assessmentRepository.getPack("math-g3-ph") } returns samplePack.copy(items = fiveItems)
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        repeat(4) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        vm.selectOption("b")
        vm.submitAnswer()
        vm.nextQuestion()
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertTrue(quiz?.isFinished == true)
        assertEquals(5, quiz?.total)
        assertEquals(4, quiz?.passingCorrect)
        assertTrue(quiz?.isPassed == true)
        assertEquals(10, quiz?.earnedStars)
    }

    @Test
    fun `nine of twelve with no authored threshold does not pass`() = runTest(testDispatcher) {
        val twelve = (1..12).map { sampleItems.first().copy(sequence = it) }
        coEvery { assessmentRepository.getCatalog() } returns AssessmentCatalog(
            schemaVersion = 1,
            packs = listOf(sampleMetadata.copy(questionCount = 12, passingCount = 8)),
        )
        coEvery { assessmentRepository.getPack("math-g3-ph") } returns samplePack.copy(items = twelve)
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        repeat(9) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        repeat(3) {
            vm.selectOption("b")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertTrue(quiz?.isFinished == true)
        assertEquals(12, quiz?.total)
        assertEquals(10, quiz?.passingCorrect)
        assertFalse(quiz?.isPassed == true)
        assertEquals(0, quiz?.earnedStars)
    }

    @Test
    fun `a second pass after an earned pass is practice and grants nothing`() = runTest(testDispatcher) {
        every { rewardDao.observeByChild("child_maxine") } returns flowOf(
            listOf(
                RewardEntity(
                    id = "assessment-arena:child_maxine:math-g3-ph:STAR",
                    childId = "child_maxine",
                    type = "STAR",
                    subject = "mathematics",
                    amount = 15,
                    earnedAt = 0L,
                    metadata = "assessment_arena_passed:math-g3-ph",
                )
            )
        )
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        repeat(10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertTrue(quiz?.isPassed == true)
        assertTrue(quiz?.isPractice == true)
        assertEquals(0, quiz?.earnedStars)
        assertEquals(0, quiz?.earnedTokens)
        assertFalse(vm.state.value.showCelebrationDialog)
        coVerify(exactly = 0) { rewardDao.insertIgnoring(any()) }
    }

    @Test
    fun `a retake reshuffles items and options but scores by id`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        val first = vm.state.value.activeQuiz!!
        assertNotEquals(first.items.map { it.sequence.toString() }, first.itemOrder)
        assertEquals(1, first.attemptNumber)

        repeat(10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        vm.restartQuiz()
        val retake = vm.state.value.activeQuiz!!
        assertEquals(2, retake.attemptNumber)
        assertNotEquals(first.itemOrder, retake.itemOrder)
        assertEquals(first.items.map { it.sequence.toString() }.toSet(), retake.itemOrder.toSet())
        assertEquals(0, retake.correctCount)

        // Scoring still compares option ids, so the authored key still wins.
        vm.selectOption("a")
        vm.submitAnswer()
        assertTrue(vm.state.value.activeQuiz?.isCorrect == true)
    }

    @Test
    fun `quiz progress and shuffle survive process death`() = runTest {
        val handle = SavedStateHandle(mapOf("childId" to "child_maxine", "subject" to "mathematics"))
        val first = createViewModel(handle = handle)
        testDispatcher.scheduler.advanceUntilIdle()
        first.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        first.selectOption("a")
        first.toggleHint()
        first.submitAnswer()
        testDispatcher.scheduler.advanceUntilIdle()
        first.nextQuestion()
        testDispatcher.scheduler.advanceUntilIdle()

        val before = first.state.value.activeQuiz!!
        assertEquals(1, before.currentIndex)
        assertEquals(1, before.correctCount)
        assertTrue(before.isHintVisible)

        // Simulate the process being killed and the Activity being recreated
        // with the same SavedStateHandle.
        val second = createViewModel(handle = handle)
        testDispatcher.scheduler.advanceUntilIdle()
        val restored = second.state.value.activeQuiz
        assertNotNull(restored)
        assertEquals("math-g3-ph", second.state.value.currentPack?.id)
        assertEquals(1, restored!!.currentIndex)
        assertEquals(1, restored.correctCount)
        assertEquals(before.itemOrder, restored.itemOrder)
        assertEquals(before.optionOrder, restored.optionOrder)
        assertTrue(restored.isHintVisible)
        assertFalse(restored.isAnswerSubmitted)
        assertEquals(null, restored.selectedOptionId)
    }

    @Test
    fun `missing pack shows a friendly error instead of an empty arena`() = runTest(testDispatcher) {
        coEvery { assessmentRepository.getPack(any()) } returns null
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Hindi ma-load ang pagsusulit.", vm.state.value.error)
        assertNull(vm.state.value.activeQuiz)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `one malformed question is dropped and the quiz still loads`() = runTest(testDispatcher) {
        val corrupt = sampleItems.first().copy(correctOptionIds = listOf("missing-option"))
        coEvery { assessmentRepository.getPack("math-g3-ph") } returns
            samplePack.copy(items = listOf(corrupt) + sampleItems.drop(1))
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz
        assertNotNull(quiz)
        assertNull(vm.state.value.error)
        assertEquals(9, quiz!!.total)
        assertEquals(9, quiz.items.size)
        assertEquals(9, quiz.itemOrder.size)
        assertFalse(quiz.itemOrder.contains("1"))
    }

    @Test
    fun `pack with fewer than five usable questions shows the error`() = runTest(testDispatcher) {
        val corrupt = sampleItems.map { it.copy(correctOptionIds = listOf("missing-option")) }
        coEvery { assessmentRepository.getPack("math-g3-ph") } returns
            samplePack.copy(items = corrupt.take(6) + sampleItems.drop(6))
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Hindi ma-load ang pagsusulit.", vm.state.value.error)
        assertNull(vm.state.value.activeQuiz)
    }

    @Test
    fun `stars and celebration wait for the claim transaction to commit`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val blocked = object : RoomTransactionRunner(mockk<com.maxinesworld.coredatabase.MaxinesDatabase>()) {
            override suspend fun <T> run(block: suspend () -> T): T {
                gate.await()
                return block()
            }
        }
        val vm = createViewModel(runner = blocked)
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        for (i in 0 until 10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        var quiz = vm.state.value.activeQuiz!!
        assertTrue(quiz.isFinished)
        assertTrue(quiz.isPassed)
        assertEquals(ClaimState.PENDING, quiz.claimState)
        assertEquals(0, quiz.earnedStars)
        assertFalse(vm.state.value.showCelebrationDialog)

        gate.complete(Unit)
        testDispatcher.scheduler.advanceUntilIdle()

        quiz = vm.state.value.activeQuiz!!
        assertEquals(ClaimState.COMMITTED, quiz.claimState)
        assertEquals(15, quiz.earnedStars)
        assertTrue(vm.state.value.showCelebrationDialog)
    }

    @Test
    fun `a failed claim shows no stars and can be retried`() = runTest(testDispatcher) {
        coEvery { rewardDao.insertIgnoring(any()) } throws IllegalStateException("disk full")
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        for (i in 0 until 10) {
            vm.selectOption("a")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        testDispatcher.scheduler.advanceUntilIdle()

        var quiz = vm.state.value.activeQuiz!!
        assertEquals(ClaimState.FAILED, quiz.claimState)
        assertEquals(0, quiz.earnedStars)
        assertFalse(vm.state.value.showCelebrationDialog)

        coEvery { rewardDao.insertIgnoring(any()) } returns 1L
        vm.retryClaim()
        testDispatcher.scheduler.advanceUntilIdle()

        quiz = vm.state.value.activeQuiz!!
        assertEquals(ClaimState.COMMITTED, quiz.claimState)
        assertEquals(15, quiz.earnedStars)
        assertEquals(2, quiz.earnedTokens)
        assertTrue(vm.state.value.showCelebrationDialog)
    }

    @Test
    fun `finishing twice records one failed attempt and one pass`() = runTest(testDispatcher) {
        val vm = createViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        vm.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()

        for (i in 0 until 10) {
            vm.selectOption("b")
            vm.submitAnswer()
            vm.nextQuestion()
        }
        vm.nextQuestion()
        testDispatcher.scheduler.advanceUntilIdle()

        val quiz = vm.state.value.activeQuiz!!
        assertTrue(quiz.isFinished)
        assertFalse(quiz.isPassed)
        assertEquals(ClaimState.COMMITTED, quiz.claimState)
        coVerify(exactly = 1) {
            masteryRecorder.record(
                childId = any(),
                skillId = any(),
                lessonId = any(),
                activityId = "assessment_arena",
                eventType = "ARENA_FAILED",
                accuracy = any(),
                attempts = any(),
                hintsUsed = any(),
                responseTimeMs = any(),
                timestamp = any(),
                zone = any(),
                id = any(),
            )
        }
        coVerify(exactly = 0) { rewardDao.insertIgnoring(any()) }
    }

    @Test
    fun `a stored quiz beats the route argument on process death`() = runTest(testDispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "childId" to "child_maxine",
                "subject" to "mathematics",
                "packId" to "math-g3-ph",
            )
        )
        val first = createViewModel(handle = handle)
        testDispatcher.scheduler.advanceUntilIdle()
        first.startQuiz("math-g3-ph")
        testDispatcher.scheduler.advanceUntilIdle()
        first.selectOption("a")
        first.submitAnswer()
        first.nextQuestion()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, first.state.value.activeQuiz!!.currentIndex)

        // A notification tap re-enters the route with packId; restore must win
        // and continue at question 2 instead of restarting the quiz.
        val second = createViewModel(handle = handle)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, second.state.value.activeQuiz!!.currentIndex)
        assertEquals(1, second.state.value.activeQuiz!!.correctCount)
    }
}
