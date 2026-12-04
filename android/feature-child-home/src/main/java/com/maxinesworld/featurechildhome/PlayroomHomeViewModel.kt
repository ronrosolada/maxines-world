package com.maxinesworld.featurechildhome

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.corecontent.ModuleCatalog
import com.maxinesworld.coremodel.MediaAsset
import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.ChildProfileEntity
import com.maxinesworld.coredatabase.DailyQuestCompletionDao
import com.maxinesworld.coredatabase.GodModeManager
import com.maxinesworld.coredatabase.InventoryDao
import com.maxinesworld.coredatabase.LessonCompletionDao
import com.maxinesworld.coredatabase.PlaygroundUnlockReceiptDao
import com.maxinesworld.coredatabase.ProgressEventDao
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.DailyQuestRewardWriter
import com.maxinesworld.featurerewards.MiniGameCollectibles
import com.maxinesworld.featurerewards.SanctuaryCatalog
import com.maxinesworld.featurerewards.TreatShopCatalog
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val ARENA_REWARD_PREFIX = "assessment_arena_passed:"

internal fun rangerDaysThisWeek(
    dayKeys: Iterable<String>,
    today: LocalDate,
): Set<DayOfWeek> {
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    return dayKeys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        .filter { !it.isBefore(monday) && !it.isAfter(today) }
        .map { it.dayOfWeek }
        .toSet()
}

internal fun millisUntilNextLocalMidnight(now: Instant, zone: ZoneId): Long {
    val today = now.atZone(zone).toLocalDate()
    val nextMidnight = today.plusDays(1).atStartOfDay(zone).toInstant()
    return Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1L)
}

/** Emits the current local date, then wakes at each following local midnight. */
internal fun localDateChanges(
    zone: ZoneId,
    clock: Clock = Clock.system(zone),
    delayUntilNextMidnight: suspend (Long) -> Unit = { millis -> delay(millis) },
): Flow<LocalDate> = flow {
    var emittedDate: LocalDate? = null
    while (currentCoroutineContext().isActive) {
        val now = Instant.now(clock)
        val today = now.atZone(zone).toLocalDate()
        if (today != emittedDate) {
            emit(today)
            emittedDate = today
        }
        delayUntilNextMidnight(millisUntilNextLocalMidnight(now, zone))
    }
}

class LocalDateChangeSource @Inject constructor() {
    fun observe(zone: ZoneId): Flow<LocalDate> = localDateChanges(zone)
}

private data class HomeDataTuple(
    val profile: com.maxinesworld.coredatabase.ChildProfileEntity?,
    val lessonIds: List<String>,
    val passedMediaIds: Set<String>,
    val mediaAssets: List<MediaAsset>?,
    val totalAccreditedSeconds: Int,
    val godModeEnabled: Boolean,
    val godModePreviewMinutes: Int? = null,
    val playgroundUnlocked: Boolean = false,
    val passedArenaPackIds: Set<String> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayroomHomeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val catalog: ModuleCatalog,
    private val mediaLibrary: MediaLibrary,
    private val childProfileDao: ChildProfileDao,
    private val lessonCompletionDao: LessonCompletionDao,
    private val progressEventDao: ProgressEventDao,
    private val dailyQuestCompletionDao: DailyQuestCompletionDao,
    private val badgeAwarder: BadgeAwarder,
    private val rewardDao: RewardDao,
    private val inventoryDao: InventoryDao,
    private val videoWatchLedgerDao: VideoWatchLedgerDao,
    private val dailyQuestManager: DailyQuestManager,
    private val godModeManager: GodModeManager,
    private val playgroundUnlockReceiptDao: PlaygroundUnlockReceiptDao,
    private val localDateChangeSource: LocalDateChangeSource,
) : ViewModel() {

    private val childId: String = checkNotNull(savedStateHandle["childId"])

    private val _state = MutableStateFlow<PlayroomHomeUiState>(PlayroomHomeUiState.Loading)
    val state: StateFlow<PlayroomHomeUiState> = _state.asStateFlow()

    private var openingSubjectId: String? = null
    private var stateJob: Job? = null
    private var streakJob: Job? = null
    private var videoProgressJob: Job? = null
    private var finalContentJob: Job? = null
    private val baseContent = MutableStateFlow<PlayroomHomeUiState.Content?>(null)
    private val rangerDays = MutableStateFlow<Set<DayOfWeek>>(emptySet())
    private val videoAssets = MutableStateFlow<List<MediaAsset>?>(null)
    private val passedVideoIds = MutableStateFlow<Set<String>>(emptySet())

    init {
        collectState()
        collectStreak()
        collectVideoProgress()
        collectFinalContent()
    }

    private fun collectStreak() {
        streakJob?.cancel()
        rangerDays.value = emptySet()
        streakJob = viewModelScope.launch {
            try {
                val zone = ZoneId.systemDefault()
                // G-A5: progress_events has no live writer, so the old streak was
                // always zero. Daily-quest completions are the one table the live
                // loop actually writes; count distinct days, never a consecutive
                // run, so a missed day is simply an unfilled paw.
                combine(
                    dailyQuestCompletionDao.observeDistinctDayKeys(childId),
                    localDateChangeSource.observe(zone),
                ) { dayKeys, today ->
                    rangerDaysThisWeek(dayKeys, today)
                }.collect { days ->
                    rangerDays.value = days
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Informational only; a read failure must not replace the home.
                rangerDays.value = emptySet()
            }
        }
    }

    private fun collectVideoProgress() {
        videoProgressJob?.cancel()
        videoAssets.value = null
        videoProgressJob = viewModelScope.launch {
            launch {
                videoWatchLedgerDao.observePassedMediaIds(childId).collect { ids ->
                    passedVideoIds.value = ids.toSet()
                }
            }
            launch {
                // Video progress is optional for the home screen. A missing LAN
                // catalog must not turn a usable home into an error state, and
                // legacy lesson completion must never be shown as video progress.
                try {
                    videoAssets.value = mediaLibrary.getCatalog().media
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the home usable and explicitly show unavailable
                    // progress instead of substituting legacy lesson counts.
                }
            }
        }
    }

    private fun collectFinalContent() {
        finalContentJob?.cancel()
        finalContentJob = viewModelScope.launch {
            combine(baseContent, videoAssets, passedVideoIds, rangerDays) { content, assets, passed, days ->
                content?.let {
                    withVideoProgress(it, assets, passed).copy(rangerDaysThisWeek = days)
                }
            }.collect { content ->
                if (content != null) _state.value = content
            }
        }
    }

    private fun collectState() {
        stateJob?.cancel()
        val profileFlow = childProfileDao.observeById(childId)
        val lessonIdsFlow = lessonCompletionDao.observeDistinctLessonIds(childId)
        val passedMediaIdsFlow = videoWatchLedgerDao.observePassedMediaIds(childId)
        val accreditedSecondsFlow = videoWatchLedgerDao.observeTotalAccreditedSeconds(childId)
        val arenaRewardsFlow = rewardDao.observeByChild(childId)

        stateJob = viewModelScope.launch {
            try {
                val zone = ZoneId.systemDefault()
                // T3.2: the home follows the calendar instead of the process
                // lifetime. Every downstream read is keyed to the day the
                // source emitted, so midnight swaps the quest set and resets
                // the playground without a relaunch.
                val days = localDateChangeSource.observe(zone).flatMapLatest { day ->
                    val dayKey = day.toString()
                    val playgroundUnlockFlow = playgroundUnlockReceiptDao.observeByChildAndDay(
                        childId = childId,
                        dayKey = dayKey,
                    )
                val coreQuestInputs = combine(
                    profileFlow,
                    lessonIdsFlow,
                    passedMediaIdsFlow,
                    videoAssets,
                    accreditedSecondsFlow,
                ) { profile, lessonIds, passedMediaIds, assets, seconds ->
                    HomeDataTuple(
                        profile = profile,
                        lessonIds = lessonIds,
                        passedMediaIds = passedMediaIds.toSet(),
                        mediaAssets = assets,
                        totalAccreditedSeconds = seconds,
                        godModeEnabled = false,
                    )
                }
                val questInputs = combine(coreQuestInputs, arenaRewardsFlow) { data, rewards ->
                    data.copy(
                        passedArenaPackIds = rewards.asSequence()
                            .mapNotNull { reward ->
                                reward.metadata
                                    .takeIf { it.startsWith(ARENA_REWARD_PREFIX) }
                                    ?.removePrefix(ARENA_REWARD_PREFIX)
                                    ?.takeIf(String::isNotBlank)
                            }
                            .toSet(),
                    )
                }
                combine(
                    questInputs,
                    godModeManager.previewState(childId),
                    playgroundUnlockFlow,
                ) { data, godPreview, playgroundReceipt ->
                    data.copy(
                        godModeEnabled = godPreview.isActive,
                        godModePreviewMinutes = godPreview.remainingMinutes.takeIf { godPreview.isActive },
                        playgroundUnlocked = playgroundReceipt != null,
                    )
                }.map { data -> dayKey to data }
                }
                days.collect { (dayKey, data) ->
                    val dailyQuest = dailyQuestManager.ensureToday(
                        childId = childId,
                        dayKey = dayKey,
                        passedMediaIds = data.passedMediaIds,
                        passedArenaPackIdsOverride = data.passedArenaPackIds,
                    )
                    val badges = badgeAwarder.getCollectedBadges(childId).let { loaded ->
                        if (data.godModeEnabled) loaded.map { badge -> badge.copy(isCollected = true) } else loaded
                    }
                    val stars = rewardDao.getTotalByType(childId, "STAR") ?: 0
                    val coins = rewardDao.getTotalByType(childId, "COIN") ?: 0
                    val sanctuaryRewards = rewardDao.getByChildAndType(
                        childId,
                        DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE,
                    )
                    val sanctuaryPieces = sanctuaryRewards
                        .mapNotNull { reward -> SanctuaryCatalog.byId(reward.metadata) }
                        .distinctBy { piece -> piece.id }
                    val sanctuaryCount = sanctuaryRewards.sumOf { reward -> reward.amount }.coerceAtLeast(0)
                    val sanctuary = SanctuaryUi(
                        earnedPieces = sanctuaryCount,
                        visiblePieces = sanctuaryPieces.map { piece ->
                            SanctuaryPieceUi(
                                id = piece.id,
                                name = piece.name,
                                description = piece.description,
                                iconKey = piece.iconKey,
                                residentWildlife = piece.residentWildlife,
                                funFact = piece.funFact,
                            )
                        },
                        nextPiece = SanctuaryCatalog.pieces
                            .getOrNull(sanctuaryCount)
                            ?.let { piece ->
                                SanctuaryPieceUi(
                                    id = piece.id,
                                    name = piece.name,
                                    description = piece.description,
                                    iconKey = piece.iconKey,
                                    residentWildlife = piece.residentWildlife,
                                    funFact = piece.funFact,
                                )
                            },
                        totalPieces = SanctuaryCatalog.pieces.size,
                    )
                    val keepsakes = inventoryDao.getOwnedItemIds(childId)
                        .filter { it.isNotBlank() }
                        .map { id ->
                            val shopItem = TreatShopCatalog.byId(id)
                            val gameItem = MiniGameCollectibles.byId(id)
                            when {
                                shopItem != null -> KeepsakeUi(shopItem.id, shopItem.name, shopItem.iconKey)
                                gameItem != null -> KeepsakeUi(gameItem.id, gameItem.name, gameItem.iconKey)
                                else -> KeepsakeUi(id, MiniGameCollectibles.displayName(id), "keepsake")
                            }
                        }
                    val visibleKeepsakes = if (data.godModeEnabled) {
                        TreatShopCatalog.items.map { item -> KeepsakeUi(item.id, item.name, item.iconKey) }
                    } else {
                        keepsakes
                    }
                    baseContent.value = buildContent(
                        data.profile?.name,
                        data.lessonIds,
                        data.passedMediaIds,
                        data.mediaAssets,
                        dailyQuest,
                        badges,
                        stars,
                        coins,
                        data.totalAccreditedSeconds,
                        visibleKeepsakes,
                        sanctuary,
                        data.godModeEnabled,
                        data.playgroundUnlocked,
                        data.godModePreviewMinutes,
                    ).copy(openingSubjectId = openingSubjectId, dayKey = dailyQuest.dayKey)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                baseContent.value = null
                _state.value = PlayroomHomeUiState.Error(
                    message = "We couldn't load your Playroom. Try again."
                )
            }
        }
    }

    fun onSubjectSelected(subjectId: String): Boolean {
        if (openingSubjectId != null) return false
        val current = _state.value as? PlayroomHomeUiState.Content ?: return false
        val subject = current.subjects.firstOrNull { it.id == subjectId } ?: return false
        if (!subject.isAvailable) return false
        openingSubjectId = subjectId
        baseContent.value = baseContent.value?.copy(openingSubjectId = subjectId)
        return true
    }

    fun onOpenFinished() {
        openingSubjectId = null
        baseContent.value = baseContent.value?.copy(openingSubjectId = null)
    }

    /** Marks the BEGINNER home-phrase mission done for today (C3). */
    fun onHomePhrasePracticed(questId: String) {
        // A tap belongs to the day the card was rendered for; after midnight
        // the flow will already have replaced the card, and a stale tap must
        // never write into the new day's quest set.
        val dayKey = (_state.value as? PlayroomHomeUiState.Content)
            ?.dayKey
            ?.takeIf { it.isNotBlank() }
            ?: return
        viewModelScope.launch {
            runCatching {
                dailyQuestManager.markHomePhrasePracticed(
                    childId = childId,
                    dayKey = dayKey,
                    questId = questId,
                )
            }.onFailure {
                // A stale card (day rollover, revoked assignment) is not an
                // error: the UI refreshes from the quest flow. Never crash.
            }
        }
    }

    fun retry() {
        openingSubjectId = null
        baseContent.value = null
        _state.value = PlayroomHomeUiState.Loading
        collectState()
        collectStreak()
        collectVideoProgress()
    }

    private suspend fun buildContent(
        childName: String?,
        lessonIds: List<String>,
        passedMediaIds: Set<String>,
        mediaAssets: List<MediaAsset>?,
        dailyQuest: DailyQuestProgress,
        badges: List<com.maxinesworld.coremodel.CollectibleBadge>,
        starBalance: Int,
        coinBalance: Int,
        totalAccreditedSeconds: Int,
        keepsakes: List<KeepsakeUi>,
        sanctuary: SanctuaryUi,
        godModeEnabled: Boolean,
        playgroundUnlocked: Boolean = false,
        godModePreviewMinutes: Int? = null,
    ): PlayroomHomeUiState.Content {
        val completed = lessonIds.toSet()

        val subjects = canonicalSubjects.map { subject ->
            val total = runCatching {
                catalog.modulesFor(subject.destination).sumOf { it.lessons.size }
            }.getOrDefault(0)
            val done = completed.count {
                it.startsWith("${subject.destination}-g3-") ||
                    (subject.id == "makabansa" && it.startsWith("araling-panlipunan-g3-"))
            }
            val progress = if (total > 0) (done * 100 / total) else null
            subject.copy(
                // Kept for compatibility with internal/legacy calculations only;
                // the child-facing card renders video counts below.
                progressPercent = if (progress == 0) null else progress,
                availability = SubjectAvailability.Available,
                lockReason = null,
            )
        }

        val availableFirst = subjects.firstOrNull { it.isAvailable }
        val targets = QuestTargetResolver.resolve(
            assigned = dailyQuest.assignedMediaIds,
            completed = passedMediaIds + dailyQuest.completedMediaIds,
            assets = mediaAssets,
            arenaPacks = dailyQuest.arenaPacks,
            homePhraseCards = dailyQuest.homePhraseCards,
            isAssetDownloaded = { asset -> mediaLibrary.isDownloaded(asset.mediaId) },
        )
        val questTotal = dailyQuest.totalCount
        val completedCount = dailyQuest.completedCount.coerceIn(0, questTotal)
        val sanctuaryComplete = sanctuary.earnedPieces >= SanctuaryCatalog.pieces.size
        val nextTargetId = targets.firstOrNull { !it.isCompleted }?.mediaId
            ?: targets.firstOrNull()?.mediaId
        val assignedMediaIds = dailyQuest.assignedMediaIds.distinct()
        val resolvedMediaIds = targets.map { it.mediaId }.toSet()
        val missionUnavailable = assignedMediaIds.isEmpty() ||
            resolvedMediaIds != assignedMediaIds.toSet()
        val questUi = if (godModeEnabled) {
            QuestUi(
                task = QuestTaskCopy.ParentMode,
                pawPrintsCompleted = completedCount,
                pawPrintTotal = questTotal,
                isComplete = dailyQuest.isComplete,
                recommendedSubjectId = availableFirst?.id,
                buttonLabel = QuestButtonLabel.OpenPlayground,
                buttonAction = QuestAction.OpenPlayground,
                targets = targets,
                nextTargetId = nextTargetId,
                godModeEnabled = true,
                godModePreviewMinutes = godModePreviewMinutes,
                sanctuaryComplete = true,
            )
        } else if (missionUnavailable) {
            QuestUi(
                task = QuestTaskCopy.Unavailable,
                pawPrintsCompleted = 0,
                pawPrintTotal = 0,
                recommendedSubjectId = availableFirst?.id,
                buttonLabel = QuestButtonLabel.Retry,
                buttonAction = QuestAction.RetryMission,
                targets = emptyList(),
                sanctuaryComplete = sanctuaryComplete,
            )
        } else if (dailyQuest.isComplete) {
            val showPlayground = playgroundUnlocked || godModeEnabled
            QuestUi(
                task = QuestTaskCopy.CompleteToday,
                pawPrintsCompleted = questTotal,
                pawPrintTotal = questTotal,
                isComplete = true,
                recommendedSubjectId = availableFirst?.id,
                buttonLabel = if (showPlayground) QuestButtonLabel.OpenPlayground else QuestButtonLabel.OpenSanctuary,
                buttonAction = if (showPlayground) QuestAction.OpenPlayground else QuestAction.ViewReward,
                targets = targets,
                nextTargetId = nextTargetId,
                sanctuaryComplete = sanctuaryComplete,
                playgroundUnlocked = playgroundUnlocked,
            )
        } else {
            val hasQuestTarget = nextTargetId != null
            QuestUi(
                task = QuestTaskCopy.IncompleteToday,
                pawPrintsCompleted = completedCount,
                pawPrintTotal = questTotal,
                recommendedSubjectId = availableFirst?.id,
                buttonLabel = when {
                    hasQuestTarget && completedCount == 0 -> QuestButtonLabel.StartQuest
                    hasQuestTarget -> QuestButtonLabel.ContinueQuest
                    completedCount == 0 -> QuestButtonLabel.Start
                    else -> QuestButtonLabel.Continue
                },
                buttonAction = when {
                    hasQuestTarget -> QuestAction.OpenVideoQuest
                    else -> QuestAction.Continue
                },
                targets = targets,
                nextTargetId = nextTargetId,
                sanctuaryComplete = sanctuaryComplete,
            )
        }

        val collected = badges.count { it.isCollected }
        val wildlifeStickers = WildlifeStickersUi(
            collectedCount = collected,
            totalCount = badges.size,
            stickers = badges
                .filter { it.isCollected }
                .sortedByDescending { it.collectedAtEpochMillis }
                .map { badge -> StickerUi(id = badge.id, won = true) },
        )

        val visibleSanctuary = if (godModeEnabled) {
            SanctuaryUi(
                earnedPieces = SanctuaryCatalog.pieces.size,
                visiblePieces = SanctuaryCatalog.pieces.map { piece ->
                    SanctuaryPieceUi(
                        id = piece.id,
                        name = piece.name,
                        description = piece.description,
                        iconKey = piece.iconKey,
                        residentWildlife = piece.residentWildlife,
                        funFact = piece.funFact,
                    )
                },
                nextPiece = null,
                totalPieces = SanctuaryCatalog.pieces.size,
            )
        } else {
            sanctuary
        }

        return PlayroomHomeUiState.Content(
            childName = childName?.takeIf { it.isNotBlank() } ?: "",
            subjects = subjects,
            quest = questUi,
            wildlifeStickers = wildlifeStickers,
            offline = false,
            starBalance = starBalance,
            coinBalance = coinBalance,
            totalAccreditedSeconds = totalAccreditedSeconds,
            ownedKeepsakes = keepsakes,
            sanctuary = visibleSanctuary,
        )
    }
}
