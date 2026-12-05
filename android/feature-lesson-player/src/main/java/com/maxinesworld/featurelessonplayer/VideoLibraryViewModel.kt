package com.maxinesworld.featurelessonplayer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.coremodel.MediaAsset
import com.maxinesworld.engineassessment.QuizPassRule
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.CollectedBadgeEntity
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.RoomTransactionRunner
import com.maxinesworld.coredatabase.RewardEntity
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.coredatabase.VideoWatchLedgerEntity
import com.maxinesworld.enginemastery.MasteryRecorder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.featurerewards.VideoWatchRewardPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Cancellation is teardown, not a recoverable failure. Swallowing it inside a
 * suspend lambda leaves the coroutine machinery with a cancelled continuation
 * it still tries to resume — which is a fatal coroutine error, not a UI error.
 */
private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }

data class VideoLibraryItemUi(
    val asset: MediaAsset,
    val isDownloading: Boolean = false,
    val localPath: String? = null,
    val isPassed: Boolean = false,
    val isLocked: Boolean = false,
    val error: String? = null,
)

data class VideoLibraryUiState(
    val isLoading: Boolean = true,
    val upcomingItems: List<VideoLibraryItemUi> = emptyList(),
    val completedItems: List<VideoLibraryItemUi> = emptyList(),
    val error: String? = null,
    val playingMediaId: String? = null,
    val assessmentQuiz: MediaAssessmentQuizState? = null,
    val watchedMediaIds: Set<String> = emptySet(),
    val passedMediaIds: Set<String> = emptySet(),
    val filterSubjectId: String? = null,
    val isDownloadingAll: Boolean = false,
    val downloadAllProgress: Float = 0f,
    val downloadAllCompletedCount: Int = 0,
    val downloadAllTotalCount: Int = 0,
    /**
     * G-A1/G-A6: stickers actually inserted by the last claim, in award order.
     * The reveal screen shows the first one and [onStickerRevealShown] removes
     * it, so a pass that crosses several thresholds reveals each in turn.
     */
    val pendingStickerReveals: List<CollectibleBadge> = emptyList(),
) {
    val allItems: List<VideoLibraryItemUi>
        get() = upcomingItems + completedItems

    val newlyAwardedBadgeIds: List<String>
        get() = pendingStickerReveals.map { it.id }
}

@HiltViewModel
class VideoLibraryViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val mediaLibrary: MediaLibrary,
    private val videoWatchLedgerDao: VideoWatchLedgerDao,
    private val rewardDao: RewardDao,
    private val collectedBadgeDao: CollectedBadgeDao,
    private val badgeLoader: BadgeLoader,
    private val transactionRunner: RoomTransactionRunner,
    private val masteryRecorder: MasteryRecorder,
    private val quizRandom: QuizRandomSource,
) : ViewModel() {

    val childId: String = savedStateHandle["childId"] ?: "default_child"
    val initialSubject: String? = savedStateHandle.get<String>("subject")?.takeIf { it.isNotBlank() }

    private val _state = MutableStateFlow(
        VideoLibraryUiState(
            filterSubjectId = initialSubject,
            watchedMediaIds = savedStateHandle
                .get<ArrayList<String>>(QKEY_WATCHED)
                ?.toSet()
                .orEmpty(),
        )
    )
    val state: StateFlow<VideoLibraryUiState> = _state.asStateFlow()

    private var rawAssets: List<MediaAsset> = emptyList()

    init {
        observePassedVideos()
        loadLocalFirstAndSync()
    }

    private fun observePassedVideos() {
        viewModelScope.launch {
            videoWatchLedgerDao.observePassedMediaIds(childId).collect { passedList ->
                val passedSet = passedList.toSet()
                _state.update { current ->
                    current.copy(passedMediaIds = passedSet)
                }
                if (rawAssets.isNotEmpty()) {
                    reorganizeItems(passedSet)
                }
            }
        }
    }

    /**
     * Stale-While-Revalidate pattern:
     * 1. Immediately renders from cached memory or local disk catalog without network delays (0ms).
     * 2. Silently triggers background catalog refresh if network is available, updating state seamlessly.
     */
    private fun loadLocalFirstAndSync() {
        // Fast synchronous attempt from in-memory cache
        val fastCache = runCatchingCancellable { mediaLibrary.getCachedCatalog() }.getOrNull()
        if (fastCache != null) {
            rawAssets = fastCache.media
            reorganizeItems(_state.value.passedMediaIds)
            _state.update { it.copy(isLoading = false) }
        }

        viewModelScope.launch {
            if (rawAssets.isEmpty()) {
                val cached = runCatchingCancellable { mediaLibrary.getCatalog() }.getOrNull()
                if (cached != null) {
                    rawAssets = cached.media
                    reorganizeItems(_state.value.passedMediaIds)
                    _state.update { it.copy(isLoading = false) }
                }
            }

            // Background network synchronization (non-blocking and off the UI thread)
            runCatchingCancellable { withContext(Dispatchers.IO) { mediaLibrary.refreshCatalog() } }
                .onSuccess { freshCatalog ->
                    rawAssets = freshCatalog.media
                    reorganizeItems(_state.value.passedMediaIds)
                    _state.update { it.copy(isLoading = false, error = null) }
                }
                .onFailure { error ->
                    // Only surface an error if we had nothing cached locally
                    if (rawAssets.isEmpty()) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                error = error.message ?: "The video list could not be loaded.",
                            )
                        }
                    }
                }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = rawAssets.isEmpty(), error = null) }
            runCatchingCancellable { withContext(Dispatchers.IO) { mediaLibrary.refreshCatalog() } }
                .onSuccess { catalog ->
                    rawAssets = catalog.media
                    reorganizeItems(_state.value.passedMediaIds)
                    _state.update { it.copy(isLoading = false) }
                }
                .onFailure { error ->
                    if (rawAssets.isEmpty()) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                error = error.message ?: "The video list could not be loaded.",
                            )
                        }
                    }
                }
        }
    }

    private fun reorganizeItems(passedSet: Set<String>) {
        val filterSubj = _state.value.filterSubjectId
        val filtered = (if (!filterSubj.isNullOrBlank()) {
            rawAssets.filter { it.subjectId.equals(filterSubj, ignoreCase = true) }
        } else {
            rawAssets
        }).sortedBy { it.episodeNumber }

        // Sequence guard rail: a lesson video is LOCKED until every earlier video
        // in its subject's curriculum order has been passed. Prevents a child from
        // jumping ahead of the learning sequence.
        val lockedMediaIds = computeSequencedLockedIds(passedSet)

        val upcoming = mutableListOf<VideoLibraryItemUi>()
        val completed = mutableListOf<VideoLibraryItemUi>()

        filtered.forEach { asset ->
            val isPassed = asset.mediaId in passedSet
            val item = VideoLibraryItemUi(
                asset = asset,
                localPath = mediaLibrary.localFile(asset.mediaId)?.absolutePath,
                isPassed = isPassed,
                isLocked = !isPassed && asset.mediaId in lockedMediaIds,
            )
            if (isPassed) {
                completed.add(item)
            } else {
                upcoming.add(item)
            }
        }

        _state.update {
            it.copy(
                upcomingItems = upcoming,
                completedItems = completed,
            )
        }
        restoreAssessmentQuizIfNeeded()
    }

    /**
     * Returns the set of mediaIds that are locked because a predecessor in their
     * subject's curriculum sequence (ordered by episodeNumber) is not yet passed.
     * Computed across the full catalog per subject so the gate is stable whether
     * the hub is viewed filtered or global.
     */
    private fun computeSequencedLockedIds(passedSet: Set<String>): Set<String> {
        val locked = mutableSetOf<String>()
        rawAssets.groupBy { it.subjectId.orEmpty() }.forEach { (subject, assets) ->
            if (subject.isBlank()) return@forEach
            val ordered = assets.sortedBy { it.episodeNumber }
            var allPreviousPassed = true
            ordered.forEach { asset ->
                val isPassed = asset.mediaId in passedSet
                if (!isPassed && !allPreviousPassed) locked += asset.mediaId
                if (!isPassed) allPreviousPassed = false
            }
        }
        return locked
    }

    fun download(mediaId: String) {
        val item = _state.value.allItems.firstOrNull { it.asset.mediaId == mediaId } ?: return
        if (item.isDownloading || item.localPath != null) return
        updateItemInState(mediaId) { it.copy(isDownloading = true, error = null) }

        viewModelScope.launch {
            runCatchingCancellable { withContext(Dispatchers.IO) { mediaLibrary.download(mediaId) } }
                .onSuccess { file ->
                    updateItemInState(mediaId) {
                        it.copy(isDownloading = false, localPath = file.absolutePath)
                    }
                }
                .onFailure { error ->
                    updateItemInState(mediaId) {
                        it.copy(isDownloading = false, error = error.message)
                    }
                }
        }
    }

    private fun updateItemInState(mediaId: String, transform: (VideoLibraryItemUi) -> VideoLibraryItemUi) {
        _state.update { current ->
            current.copy(
                upcomingItems = current.upcomingItems.map {
                    if (it.asset.mediaId == mediaId) transform(it) else it
                },
                completedItems = current.completedItems.map {
                    if (it.asset.mediaId == mediaId) transform(it) else it
                },
            )
        }
    }

    fun downloadAll() {
        if (_state.value.isDownloadingAll) return
        val pendingItems = _state.value.allItems.filter { it.localPath == null }
        if (pendingItems.isEmpty()) return

        val total = pendingItems.size
        _state.update {
            it.copy(
                isDownloadingAll = true,
                downloadAllProgress = 0f,
                downloadAllCompletedCount = 0,
                downloadAllTotalCount = total
            )
        }

        viewModelScope.launch {
            var completed = 0
            for (item in pendingItems) {
                val mediaId = item.asset.mediaId
                updateItemInState(mediaId) { it.copy(isDownloading = true, error = null) }
                runCatchingCancellable { withContext(Dispatchers.IO) { mediaLibrary.download(mediaId) } }
                    .onSuccess { file ->
                        completed++
                        _state.update { current ->
                            current.copy(
                                downloadAllCompletedCount = completed,
                                downloadAllProgress = completed.toFloat() / total.toFloat(),
                            )
                        }
                        updateItemInState(mediaId) {
                            it.copy(isDownloading = false, localPath = file.absolutePath)
                        }
                    }
                    .onFailure { error ->
                        completed++
                        _state.update { current ->
                            current.copy(
                                downloadAllCompletedCount = completed,
                                downloadAllProgress = completed.toFloat() / total.toFloat(),
                            )
                        }
                        updateItemInState(mediaId) {
                            it.copy(isDownloading = false, error = error.message)
                        }
                    }
            }
            _state.update { it.copy(isDownloadingAll = false) }
        }
    }

    fun play(mediaId: String) {
        val item = _state.value.allItems.firstOrNull { it.asset.mediaId == mediaId }
        // Sequence guard rail: do not start a lesson that is locked behind an
        // un-passed predecessor.
        if (item == null || item.isLocked) return
        if (item.localPath != null) {
            _state.update { it.copy(playingMediaId = mediaId) }
        }
    }

    fun stopPlaying() {
        _state.update { it.copy(playingMediaId = null) }
    }

    fun markVideoWatched(mediaId: String) {
        val watched = _state.value.watchedMediaIds + mediaId
        savedStateHandle[QKEY_WATCHED] = ArrayList(watched)
        _state.update { it.copy(watchedMediaIds = watched) }
        openAssessment(mediaId)
    }

    private var restoredAssessmentQuiz = false

    /**
     * T6.4: quiz progress survives process death. Only progress is stored; the
     * questions come back from the refreshed catalog, so an edited or withdrawn
     * assessment cannot be resumed with stale items.
     */
    private fun persistAssessmentQuiz(quiz: MediaAssessmentQuizState?) {
        if (quiz == null) {
            QUIZ_KEYS.forEach { savedStateHandle.remove<Any>(it) }
            return
        }
        savedStateHandle[QKEY_MEDIA] = quiz.mediaId
        savedStateHandle[QKEY_INDEX] = quiz.questionIndex
        savedStateHandle[QKEY_SELECTED] = quiz.selectedOptionId
        savedStateHandle[QKEY_SUBMITTED] = quiz.submitted
        savedStateHandle[QKEY_CORRECT_COUNT] = quiz.correctCount
        savedStateHandle[QKEY_FINISHED] = quiz.finished
        savedStateHandle[QKEY_REPLAY] = quiz.isReplay
        savedStateHandle[QKEY_PASSED] = quiz.isPassed
        savedStateHandle[QKEY_REWARD] = quiz.rewardGranted
        savedStateHandle[QKEY_ATTEMPT] = quiz.attemptNumber
        savedStateHandle[QKEY_CLAIM] = quiz.claimState.name
        savedStateHandle[QKEY_ATTEMPT_ID] = quiz.attemptId
        savedStateHandle[QKEY_ITEM_ORDER] = ArrayList(quiz.itemOrder)
        savedStateHandle[QKEY_OPTION_ORDER] = HashMap(
            quiz.optionOrder.mapValues { (_, options) -> ArrayList(options) }
        )
    }

    private fun restoreAssessmentQuizIfNeeded() {
        if (restoredAssessmentQuiz) return
        val mediaId = savedStateHandle.get<String>(QKEY_MEDIA) ?: return
        restoredAssessmentQuiz = true
        val item = _state.value.allItems.firstOrNull { it.asset.mediaId == mediaId }
        val assessment = item?.asset?.assessment
        val order = savedStateHandle.get<ArrayList<String>>(QKEY_ITEM_ORDER)
        val index = savedStateHandle.get<Int>(QKEY_INDEX) ?: 0
        if (item == null || item.isLocked || assessment == null || assessment.items.isEmpty() ||
            index !in 0 until (order?.size ?: 0)
        ) {
            persistAssessmentQuiz(null)
            return
        }
        val storedOptions = savedStateHandle.get<HashMap<String, ArrayList<String>>>(QKEY_OPTION_ORDER)
        val quiz = MediaAssessmentQuizState(
            mediaId = mediaId,
            questionIndex = index,
            selectedOptionId = savedStateHandle.get<String>(QKEY_SELECTED),
            submitted = savedStateHandle.get<Boolean>(QKEY_SUBMITTED) ?: false,
            correctCount = savedStateHandle.get<Int>(QKEY_CORRECT_COUNT) ?: 0,
            finished = savedStateHandle.get<Boolean>(QKEY_FINISHED) ?: false,
            isReplay = savedStateHandle.get<Boolean>(QKEY_REPLAY) ?: false,
            isPassed = savedStateHandle.get<Boolean>(QKEY_PASSED) ?: false,
            rewardGranted = savedStateHandle.get<Boolean>(QKEY_REWARD) ?: false,
            attemptNumber = savedStateHandle.get<Int>(QKEY_ATTEMPT) ?: 1,
            claimState = runCatchingCancellable {
                ClaimState.valueOf(savedStateHandle.get<String>(QKEY_CLAIM) ?: ClaimState.NONE.name)
            }.getOrDefault(ClaimState.NONE),
            attemptId = savedStateHandle.get<String>(QKEY_ATTEMPT_ID).orEmpty(),
            itemOrder = order.orEmpty().toList(),
            optionOrder = storedOptions?.mapValues { it.value.toList() }.orEmpty(),
        )
        _state.update { it.copy(assessmentQuiz = quiz) }
        // The claim transaction never committed (process death, crash): finish
        // it now instead of showing a score that was never saved.
        if (quiz.finished && quiz.isPassed && quiz.claimState == ClaimState.PENDING) {
            viewModelScope.launch {
                recordAssessmentPass(item.asset, quiz.correctCount, assessment.items.size, quiz.attemptId)
            }
        }
    }

    fun openAssessment(mediaId: String) {
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        if (assessment.items.isEmpty()) return
        // Sequence guard rail: a locked lesson cannot jump ahead to its quiz.
        if (_state.value.allItems.firstOrNull { it.asset.mediaId == mediaId }?.isLocked == true) return
        val isAlreadyPassed = mediaId in _state.value.passedMediaIds
        val order = buildQuizOrder(
            items = assessment.items.map { item -> item.itemId to item.options.map { it.id } },
            random = quizRandom.randomFor(1),
        )
        val newQuiz = MediaAssessmentQuizState(
            mediaId = mediaId,
            isReplay = isAlreadyPassed,
            attemptNumber = 1,
            attemptId = UUID.randomUUID().toString(),
            itemOrder = order.itemOrder,
            optionOrder = order.optionOrder,
        )
        _state.update {
            it.copy(assessmentQuiz = newQuiz)
        }
        persistAssessmentQuiz(newQuiz)
    }

    fun selectAssessmentOption(optionId: String) {
        val quiz = _state.value.assessmentQuiz ?: return
        val updated = selectQuizOption(quiz, optionId)
        _state.update { it.copy(assessmentQuiz = updated) }
        persistAssessmentQuiz(updated)
    }

    fun checkAssessmentAnswer() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        val updated = submitQuizAnswer(quiz, assessment)
        _state.update { it.copy(assessmentQuiz = updated) }
        persistAssessmentQuiz(updated)
    }

    fun nextAssessmentQuestion() {
        val quiz = _state.value.assessmentQuiz ?: return
        // A finished quiz is final. A replayed "next" callback (rotation, double
        // tap, a re-delivered player event) must not claim a second time.
        if (quiz.finished) return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        val advanced = advanceQuiz(quiz, assessment)

        if (!advanced.finished) {
            _state.update { it.copy(assessmentQuiz = advanced) }
            persistAssessmentQuiz(advanced)
            return
        }

        // One pass rule for every quiz surface (T2.2). The UI never computes
        // this itself.
        val total = assessment.items.size
        val passed = QuizPassRule.passed(
            correct = advanced.correctCount,
            total = total,
            authoredPassing = assessment.passingCorrectCount,
        )
        val finishedQuiz = advanced.copy(
            isPassed = passed,
            isReplay = quiz.isReplay,
            claimState = if (passed && !quiz.isReplay) ClaimState.PENDING else ClaimState.NONE,
        )
        _state.update { current ->
            val currentQuiz = current.assessmentQuiz
            if (currentQuiz == null || currentQuiz.finished) {
                current
            } else {
                current.copy(assessmentQuiz = finishedQuiz)
            }
        }
        persistAssessmentQuiz(finishedQuiz)
        if (!passed) {
            // T7.3: failures are evidence too, but they earn nothing — record in
            // their own transaction so a failed write cannot touch the ledger.
            if (!quiz.isReplay) {
                viewModelScope.launch {
                    runCatchingCancellable {
                        transactionRunner.run {
                            masteryRecorder.record(
                                childId = childId.ifBlank { "default_child" },
                                skillId = asset.subjectId.ifBlank { asset.mediaId },
                                lessonId = asset.mediaId,
                                activityId = "video_assessment",
                                eventType = "ASSESSMENT_FAILED",
                                accuracy = advanced.correctCount.toDouble() / total.toDouble(),
                                id = "video-failed:${childId.ifBlank { "default_child" }}:" +
                                    "${asset.mediaId}:${quiz.attemptId}",
                            )
                        }
                    }
                }
            }
            return
        }

        viewModelScope.launch {
            recordAssessmentPass(asset, advanced.correctCount, total, quiz.attemptId)
        }
    }

    /**
     * T2.4: the claim owns the decision. Nothing is unlocked or rewarded until
     * the database write succeeds; a failure is shown and retryable.
     */
    private suspend fun recordAssessmentPass(
        asset: MediaAsset,
        correctCount: Int,
        itemCount: Int,
        attemptId: String,
    ) {
        // Capture the quiz this claim belongs to. The child may close the quiz
        // or open another video while the database write is in flight; the
        // result must never be applied to whatever quiz happens to be current.
        val claimedQuiz = _state.value.assessmentQuiz
        // helper keeps scope teardown from being reported as a DB failure.
        val outcome = runCatchingCancellable { claimAssessmentPass(asset, correctCount, itemCount, attemptId) }
        var persisted: MediaAssessmentQuizState? = null
        _state.update { current ->
            val currentQuiz = current.assessmentQuiz
            val sameQuiz = currentQuiz != null &&
                currentQuiz.mediaId == asset.mediaId &&
                currentQuiz.attemptId == attemptId
            val baseQuiz = currentQuiz ?: claimedQuiz
            val updated = baseQuiz?.let { quiz ->
                outcome.fold(
                    onSuccess = { result ->
                        quiz.copy(
                            isReplay = quiz.isReplay || result.replay,
                            rewardGranted = result.rewardGranted,
                            claimState = ClaimState.COMMITTED,
                            error = null,
                        )
                    },
                    onFailure = {
                        // The ledger row is unchanged by the rolled-back
                        // transaction, so the video stays locked and Retry can
                        // safely re-run this.
                        quiz.copy(
                            claimState = ClaimState.FAILED,
                            error = "Hindi na-save. Subukan ulit. / Couldn't save. Try again.",
                        )
                    },
                )
            }
            val closedOwnQuiz = currentQuiz == null && claimedQuiz != null &&
                claimedQuiz.mediaId == asset.mediaId && claimedQuiz.attemptId == attemptId
            if (sameQuiz || closedOwnQuiz) {
                // Keep the result for restart even when the child has closed the
                // quiz; a process death must not lose an in-flight claim.
                persisted = updated
            }
            current.copy(
                assessmentQuiz = if (sameQuiz) updated else currentQuiz,
                pendingStickerReveals = if (outcome.isSuccess) {
                    current.pendingStickerReveals + outcome.getOrNull()?.badges.orEmpty()
                } else {
                    current.pendingStickerReveals
                },
            )
        }
        persistAssessmentQuiz(persisted)
    }

    fun retryAssessmentClaim() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        if (!quiz.finished || !quiz.isPassed) return
        // A pending claim is already in flight (possibly resumed after process
        // death). Touching it again would post the same proof twice.
        if (quiz.claimState == ClaimState.PENDING) return
        val pending = quiz.copy(claimState = ClaimState.PENDING, error = null)
        _state.update { it.copy(assessmentQuiz = pending) }
        persistAssessmentQuiz(pending)
        viewModelScope.launch {
            recordAssessmentPass(asset, quiz.correctCount, assessment.items.size, quiz.attemptId)
        }
    }

    private data class VideoPassOutcome(
        val badges: List<CollectibleBadge>,
        val rewardGranted: Boolean,
        val replay: Boolean,
    )

    private suspend fun claimAssessmentPass(
        asset: MediaAsset,
        correctCount: Int,
        itemCount: Int,
        attemptId: String,
    ): VideoPassOutcome {
        val score = correctCount.toFloat() / itemCount.toFloat()
        val actualChildId = childId.ifBlank { "default_child" }
        val now = System.currentTimeMillis()
        val existing = videoWatchLedgerDao.getEntry(actualChildId, asset.mediaId)
        if (existing?.quizPassed == true) {
            // Replay pass: refresh the best score only, never re-award. The
            // statement is raise-only, so a lower replay can't erase a better score.
            videoWatchLedgerDao.raiseBestScore(actualChildId, asset.mediaId, score, now)
            return VideoPassOutcome(emptyList(), rewardGranted = false, replay = true)
        }

        // Catalog is a transaction input, so it is loaded first: awaiting it
        // inside would hold the write lock across asset IO (M-VIDEO1). The
        // earned set, however, must be read *inside* the transaction (G-A6):
        // a concurrent caregiver award between the read and the insert would
        // otherwise let us report a sticker whose insert was ignored.
        val allBadges = badgeLoader.loadAll()
        var firstPassGranted = false

        val awardedBadges = transactionRunner.run {
            // Re-read inside the transaction: a concurrent completion may have won.
            val current = videoWatchLedgerDao.getEntry(actualChildId, asset.mediaId)
            if (current?.quizPassed == true) {
                videoWatchLedgerDao.raiseBestScore(actualChildId, asset.mediaId, score, now)
                emptyList()
            } else {
                // Seed an unpassed row when needed. The unique child/media index
                // makes this safe if two completion callbacks arrive together.
                if (current == null) {
                    videoWatchLedgerDao.insertIgnoring(
                        VideoWatchLedgerEntity(
                            id = "${actualChildId}_${asset.mediaId}",
                            childId = actualChildId,
                            mediaId = asset.mediaId,
                            subjectId = asset.subjectId,
                            accreditedSeconds = asset.durationSeconds,
                            quizPassed = false,
                            bestQuizScore = 0.0f,
                            firstPassedAtEpochMillis = null,
                            lastWatchedAtEpochMillis = now,
                        )
                    )
                }

                // Snapshot the total before this video's first pass. The current
                // video's official duration is included only after the claim.
                val prevTotalSeconds = videoWatchLedgerDao.getTotalAccreditedSeconds(actualChildId)
                val prevEarnedStickers = VideoWatchRewardPolicy.calculateEarnedStickers(prevTotalSeconds)

                // This is the sole reward gate. Only the caller that changes
                // quizPassed false -> true may mint first-pass rewards.
                val firstPassClaimed = videoWatchLedgerDao.claimFirstPassingAssessment(
                    childId = actualChildId,
                    mediaId = asset.mediaId,
                    score = score,
                    passedAt = now,
                ) == 1

                if (!firstPassClaimed) {
                    emptyList()
                } else {
                    firstPassGranted = true
                    // T7.3: evidence commits with the reward. Accuracy is this
                    // attempt's score; a replay never reaches this branch.
                    masteryRecorder.record(
                        childId = actualChildId,
                        skillId = asset.subjectId.ifBlank { asset.mediaId },
                        lessonId = asset.mediaId,
                        activityId = "video_assessment",
                        eventType = "ASSESSMENT_PASSED",
                        accuracy = score.toDouble(),
                        timestamp = now,
                        id = "video-pass:${actualChildId}:${asset.mediaId}:" +
                            attemptId.ifBlank { "attempt-$now" },
                    )
                    // G-A6: the earned set is read inside the same transaction
                    // as the insert, so a concurrent caregiver award can never
                    // make us report a sticker that was not actually inserted.
                    val earnedBadges = collectedBadgeDao
                        .getAllByChild(actualChildId)
                        .map { it.badgeId }
                        .toSet()
                    // A plain (aborting) insert: swallowing a conflict here would
                    // commit the claim with no reward. Any failure escapes the
                    // transaction and rolls the claim back.
                    rewardDao.insert(
                        RewardEntity(
                            id = "video-assessment:$actualChildId:${asset.mediaId}:STAR",
                            childId = actualChildId,
                            type = "STAR",
                            subject = asset.subjectId,
                            amount = 5,
                            earnedAt = now,
                            metadata = "video_assessment_passed:${asset.mediaId}",
                        )
                    )

                    val newTotalSeconds = videoWatchLedgerDao.getTotalAccreditedSeconds(actualChildId)
                    val newEarnedStickers = VideoWatchRewardPolicy.calculateEarnedStickers(newTotalSeconds)

                    if (newEarnedStickers > prevEarnedStickers) {
                        val stickersToAward = newEarnedStickers - prevEarnedStickers
                        val availableBadges = allBadges.filter {
                            it.id !in earnedBadges && it.biome != "milestone"
                        }
                        buildList {
                            for (i in 0 until stickersToAward) {
                                val badgeToAward = availableBadges.getOrNull(i) ?: continue
                                val rowId = collectedBadgeDao.insert(
                                    CollectedBadgeEntity(
                                        id = "${actualChildId}_${badgeToAward.id}",
                                        childId = actualChildId,
                                        badgeId = badgeToAward.id,
                                        biome = badgeToAward.biome,
                                        earnedDate = LocalDate.now().toString(),
                                    )
                                )
                                // insertIgnoring semantics: -1 means a concurrent
                                // writer already owns this sticker. Do not report it.
                                if (rowId != -1L) add(badgeToAward)
                            }
                        }
                    } else {
                        emptyList()
                    }
                }
            }
        }

        return VideoPassOutcome(
            badges = awardedBadges,
            rewardGranted = firstPassGranted,
            replay = false,
        )
    }

    /**
     * G-A1: the child has seen the reveal for [badgeId]; queue the next one.
     */
    fun onStickerRevealShown(badgeId: String) {
        _state.update { current ->
            current.copy(pendingStickerReveals = current.pendingStickerReveals.filterNot { it.id == badgeId })
        }
    }

    fun restartAssessment() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        val restarted = restartQuiz(
            state = quiz,
            assessment = assessment,
            random = quizRandom.randomFor(quiz.attemptNumber + 1),
        )
        _state.update {
            it.copy(assessmentQuiz = restarted)
        }
        persistAssessmentQuiz(restarted)
    }

    fun closeAssessment() {
        val quiz = _state.value.assessmentQuiz
        _state.update { it.copy(assessmentQuiz = null) }
        // A claim that is still writing must keep its persisted quiz so process
        // death can resume it; clearing the keys here would lose the claim and
        // let the next launch show a stale/undecided surface.
        if (quiz?.claimState != ClaimState.PENDING) persistAssessmentQuiz(null)
    }

    private companion object {
        const val QKEY_MEDIA = "video_quiz_media_id"
        const val QKEY_INDEX = "video_quiz_question_index"
        const val QKEY_SELECTED = "video_quiz_selected_option"
        const val QKEY_SUBMITTED = "video_quiz_submitted"
        const val QKEY_CORRECT_COUNT = "video_quiz_correct_count"
        const val QKEY_FINISHED = "video_quiz_finished"
        const val QKEY_REPLAY = "video_quiz_replay"
        const val QKEY_PASSED = "video_quiz_passed"
        const val QKEY_REWARD = "video_quiz_reward_granted"
        const val QKEY_ATTEMPT = "video_quiz_attempt_number"
        const val QKEY_CLAIM = "video_quiz_claim_state"
        const val QKEY_ATTEMPT_ID = "video_quiz_attempt_id"
        const val QKEY_ITEM_ORDER = "video_quiz_item_order"
        const val QKEY_OPTION_ORDER = "video_quiz_option_order"
        const val QKEY_WATCHED = "video_library_watched_ids"

        val QUIZ_KEYS = listOf(
            QKEY_MEDIA, QKEY_INDEX, QKEY_SELECTED, QKEY_SUBMITTED, QKEY_CORRECT_COUNT,
            QKEY_FINISHED, QKEY_REPLAY, QKEY_PASSED, QKEY_REWARD, QKEY_ATTEMPT,
            QKEY_CLAIM, QKEY_ATTEMPT_ID, QKEY_ITEM_ORDER, QKEY_OPTION_ORDER,
        )
    }
}
