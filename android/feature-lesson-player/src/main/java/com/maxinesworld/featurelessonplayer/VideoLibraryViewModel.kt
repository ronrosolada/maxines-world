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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    savedStateHandle: SavedStateHandle,
    private val mediaLibrary: MediaLibrary,
    private val videoWatchLedgerDao: VideoWatchLedgerDao,
    private val rewardDao: RewardDao,
    private val collectedBadgeDao: CollectedBadgeDao,
    private val badgeLoader: BadgeLoader,
    private val transactionRunner: RoomTransactionRunner,
    private val quizRandom: QuizRandomSource,
) : ViewModel() {

    val childId: String = savedStateHandle["childId"] ?: "default_child"
    val initialSubject: String? = savedStateHandle.get<String>("subject")?.takeIf { it.isNotBlank() }

    private val _state = MutableStateFlow(VideoLibraryUiState(filterSubjectId = initialSubject))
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
        val fastCache = runCatching { mediaLibrary.getCachedCatalog() }.getOrNull()
        if (fastCache != null) {
            rawAssets = fastCache.media
            reorganizeItems(_state.value.passedMediaIds)
            _state.update { it.copy(isLoading = false) }
        }

        viewModelScope.launch {
            if (rawAssets.isEmpty()) {
                val cached = runCatching { mediaLibrary.getCatalog() }.getOrNull()
                if (cached != null) {
                    rawAssets = cached.media
                    reorganizeItems(_state.value.passedMediaIds)
                    _state.update { it.copy(isLoading = false) }
                }
            }

            // Background network synchronization (non-blocking and off the UI thread)
            runCatching { withContext(Dispatchers.IO) { mediaLibrary.refreshCatalog() } }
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
            runCatching { withContext(Dispatchers.IO) { mediaLibrary.refreshCatalog() } }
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
            runCatching { withContext(Dispatchers.IO) { mediaLibrary.download(mediaId) } }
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
                runCatching { withContext(Dispatchers.IO) { mediaLibrary.download(mediaId) } }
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
        _state.update { it.copy(watchedMediaIds = it.watchedMediaIds + mediaId) }
        openAssessment(mediaId)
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
        _state.update {
            it.copy(
                assessmentQuiz = MediaAssessmentQuizState(
                    mediaId = mediaId,
                    isReplay = isAlreadyPassed,
                    attemptNumber = 1,
                    itemOrder = order.itemOrder,
                    optionOrder = order.optionOrder,
                )
            )
        }
    }

    fun selectAssessmentOption(optionId: String) {
        val quiz = _state.value.assessmentQuiz ?: return
        _state.update { it.copy(assessmentQuiz = selectQuizOption(quiz, optionId)) }
    }

    fun checkAssessmentAnswer() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        _state.update { it.copy(assessmentQuiz = submitQuizAnswer(quiz, assessment)) }
    }

    fun nextAssessmentQuestion() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        val advanced = advanceQuiz(quiz, assessment)

        if (!advanced.finished) {
            _state.update { it.copy(assessmentQuiz = advanced) }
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
        _state.update { current ->
            val currentQuiz = current.assessmentQuiz
            if (currentQuiz == null || currentQuiz.finished) {
                current
            } else {
                current.copy(assessmentQuiz = advanced.copy(isPassed = passed, isReplay = currentQuiz.isReplay))
            }
        }
        if (!passed) return

        viewModelScope.launch {
            recordAssessmentPass(asset, advanced.correctCount, total)
        }
    }

    /**
     * T2.4: the claim owns the decision. Nothing is unlocked or rewarded until
     * the database write succeeds; a failure is shown and retryable.
     */
    private suspend fun recordAssessmentPass(asset: MediaAsset, correctCount: Int, itemCount: Int) {
        val outcome = runCatching { claimAssessmentPass(asset, correctCount, itemCount) }
        _state.update { current ->
            val quiz = current.assessmentQuiz ?: return@update current
            outcome.fold(
                onSuccess = { result ->
                    current.copy(
                        assessmentQuiz = quiz.copy(
                            isReplay = quiz.isReplay || result.replay,
                            rewardGranted = result.rewardGranted,
                            error = null,
                        ),
                        pendingStickerReveals = current.pendingStickerReveals + result.badges,
                    )
                },
                onFailure = {
                    // The ledger row is unchanged by the rolled-back transaction,
                    // so the video stays locked and Retry can safely re-run this.
                    current.copy(
                        assessmentQuiz = quiz.copy(
                            error = "Hindi na-save. Subukan ulit. / Couldn't save. Try again.",
                        )
                    )
                },
            )
        }
    }

    fun retryAssessmentClaim() {
        val quiz = _state.value.assessmentQuiz ?: return
        val asset = _state.value.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset ?: return
        val assessment = asset.assessment ?: return
        if (!quiz.finished || !quiz.isPassed) return
        viewModelScope.launch {
            recordAssessmentPass(asset, quiz.correctCount, assessment.items.size)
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
    ): VideoPassOutcome {
        val score = correctCount.toFloat() / itemCount.toFloat()
        val actualChildId = childId.ifBlank { "default_child" }
        val now = System.currentTimeMillis()
        val existing = videoWatchLedgerDao.getEntry(actualChildId, asset.mediaId)
        if (existing?.quizPassed == true) {
            // Replay pass: refresh the best score only, never re-award.
            if (score > existing.bestQuizScore) {
                videoWatchLedgerDao.insertOrUpdate(
                    existing.copy(
                        bestQuizScore = score,
                        lastWatchedAtEpochMillis = now,
                    )
                )
            }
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
                if (score > current.bestQuizScore) {
                    videoWatchLedgerDao.insertOrUpdate(
                        current.copy(
                            bestQuizScore = score,
                            lastWatchedAtEpochMillis = now,
                        )
                    )
                }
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
        _state.update {
            it.copy(
                assessmentQuiz = restartQuiz(
                    state = quiz,
                    assessment = assessment,
                    random = quizRandom.randomFor(quiz.attemptNumber + 1),
                )
            )
        }
    }

    fun closeAssessment() {
        _state.update { it.copy(assessmentQuiz = null) }
    }
}
