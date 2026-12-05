package com.maxinesworld.featureparent

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.coredatabase.*
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.corecontent.ModuleCatalog
import com.maxinesworld.coremodel.CollectibleBadge
import com.maxinesworld.coremodel.LocalDateChangeSource
import com.maxinesworld.coremodel.currentLearningStreak
import com.maxinesworld.coremodel.localLearningDates
import com.maxinesworld.coredesignsystem.components.*
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.corenetwork.AppUpdateManager
import com.maxinesworld.corenetwork.AppUpdateResult
import com.maxinesworld.corenetwork.ContentEndpoints
import com.maxinesworld.corenetwork.VideoPrefetchManager
import com.maxinesworld.coredatabase.VideoWatchLedgerDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Self-hosted update APK endpoints, tried in order: primary host, then the optional fallback. */
private val APP_UPDATE_ENDPOINTS = ContentEndpoints.candidates(
    "${ContentEndpoints.baseUrl}/app-release.apk",
)

/** Number of feed rows shown in Recent Activity. */
internal const val RECENT_ACTIVITY_LIMIT = 5

/** Fallback child id when the dashboard is opened without a profile (defensive parity). */
internal const val DEFAULT_CHILD_ID = "default_child"

private val SUBJECT_LABELS = mapOf(
    "english" to "English", "filipino" to "Filipino",
    "mathematics" to "Math", "science" to "Science",
    "araling-panlipunan" to "Araling Panlipunan",
    "makabansa" to "Makabansa", "gmrc" to "GMRC"
)

data class ParentDashboardState(
    val childName: String = "",
    val grade: Int = 3,
    val totalStars: Int = 0,
    val totalCoins: Int = 0,
    val subjectProgress: List<SubjectProgress> = emptyList(),
    val masterySummary: MasterySummary = MasterySummary(),
    val recentActivity: List<String> = emptyList(),
    /** Consecutive-day learning streak in the child's local timezone. */
    val streakDays: Int = 0,
    val godModeEnabled: Boolean = false,
    val isUpdatingApp: Boolean = false,
    val updateProgress: Float = 0f,
    val updateStatusMessage: String? = null,
    val storageUsedMb: Float = 0f,
    val isPreloadingMedia: Boolean = false,
    val prefetchStatusMessage: String? = null,
    val accreditedWatchSeconds: Int = 0,
    val passedVideoCount: Int = 0,
    val filipinoProficiency: String = "BEGINNER",
    val foundationsProgress: List<FoundationsProgress> = emptyList(),
    /** T3.8: the tablet clock was seen running backwards; rewards are paused. */
    val clockMovedBack: Boolean = false,
    /** Non-null when the reactive pipeline failed; the UI must show this instead of numbers. */
    val loadError: String? = null,
    val isLoading: Boolean = true
)

data class FoundationsProgress(val label: String, val completed: Int, val total: Int)

private val FOUNDATIONS_GROUPS = listOf(
    "Greetings & Introductions" to 1..4,
    "Family & Everyday Needs" to 5..8,
    "School Words, Colors & Numbers" to 9..14,
    "Daily Life & Stories" to 15..20,
    "Sounds & Early Reading" to 21..24,
)

data class SubjectProgress(
    val subject: String,
    val label: String,
    val lessonsCompleted: Int,
    val accuracy: Float
)

/** One feed row per completed lesson, never one row per assessment question. */
internal fun recentActivityLabels(
    completions: List<LessonCompletionEntity>,
    titleForLesson: (String) -> String,
): List<String> = completions
    .sortedWith(
        compareByDescending<LessonCompletionEntity> { it.completedAtEpochMillis }
            .thenByDescending { it.id },
    )
    .distinctBy { it.lessonId }
    .take(5)
    .map { completion ->
        "${titleForLesson(completion.lessonId)} — ${(completion.accuracy * 100).toInt()}%"
    }

/** Resolve both current full subject IDs and legacy abbreviated IDs. */
internal fun subjectKeyForLessonId(lessonId: String): String? {
    val prefix = lessonId.substringBefore("-")
    return when {
        lessonId.startsWith("araling-panlipunan-g3-") -> "araling-panlipunan"
        prefix == "english" || prefix == "eng" -> "english"
        prefix == "filipino" || prefix == "fil" -> "filipino"
        prefix == "mathematics" || prefix == "math" -> "mathematics"
        prefix == "science" || prefix == "sci" -> "science"
        prefix == "makabansa" || prefix == "mkb" -> "makabansa"
        prefix == "gmrc" -> "gmrc"
        else -> null
    }
}

data class MasterySummary(
    val mastered: Int = 0,
    val needsReview: Int = 0
)

@HiltViewModel
class ParentDashboardViewModel @Inject constructor(
    private val childProfileDao: ChildProfileDao,
    private val rewardDao: RewardDao,
    private val lessonCompletionDao: LessonCompletionDao,
    private val moduleCatalog: ModuleCatalog,
    private val godModeManager: GodModeManager,
    private val badgeLoader: BadgeLoader,
    private val collectedBadgeDao: CollectedBadgeDao,
    private val videoWatchLedgerDao: VideoWatchLedgerDao,
    private val videoPrefetchManager: VideoPrefetchManager,
    private val appUpdateManager: AppUpdateManager,
    private val parentSession: ParentSession,
    private val wallClockGuard: WallClockGuard,
    private val localDateChangeSource: LocalDateChangeSource,
) : ViewModel() {

    /**
     * DB-independent UI state (update / prefetch / storage / god-mode toggle). Kept separate
     * from the Room-derived dashboard snapshot so imperative actions can patch their own
     * fields without fighting the reactive pipeline.
     */
    private data class UiExtras(
        val godModeEnabled: Boolean = false,
        val isUpdatingApp: Boolean = false,
        val updateProgress: Float = 0f,
        val updateStatusMessage: String? = null,
        val storageUsedMb: Float = 0f,
        val isPreloadingMedia: Boolean = false,
        val prefetchStatusMessage: String? = null,
        val clockMovedBack: Boolean = false,
    )

    /** Snapshot of the Room-backed tables the dashboard derives its numbers from. */
    private data class AcademicSnapshot(
        val child: ChildProfileEntity?,
        val rewards: List<RewardEntity>,
        val completions: List<LessonCompletionEntity>,
    )

    private data class ActivitySnapshot(
        val accreditedSeconds: Int,
        val ledger: List<VideoWatchLedgerEntity>,
    )

    private val extras = MutableStateFlow(UiExtras())

    /** The child whose reactive dashboard pipeline is currently wired, if any. */
    private var observedChildId: String? = null
    private var lastChildId: String? = null
    private var dashboardJob: Job? = null
    private var clockObservationStarted = false

    private val _state = MutableStateFlow(ParentDashboardState(isLoading = true))
    val state: StateFlow<ParentDashboardState> = _state.asStateFlow()

    val availableBadges = MutableStateFlow<List<CollectibleBadge>>(emptyList())

    /** Driven by [CollectedBadgeDao.observeBadgeIdsByChild]; awards/revokes propagate automatically. */
    private val _earnedBadgeIds = MutableStateFlow(emptySet<String>())
    val earnedBadgeIds: StateFlow<Set<String>> = _earnedBadgeIds.asStateFlow()

    /**
     * Starts observing this child's data. Every stat on the dashboard now updates in
     * real time as Room rows change (rewards, completions, watch ledger, stickers);
     * no manual reload is needed while the screen is open.
     */
    fun load(childId: String) {
        if (observedChildId == childId) return
        lastChildId = childId
        observedChildId = childId
        // A second load for a different child must not leave the previous child's Room
        // collectors alive; otherwise both pipelines write _state and the dashboard flickers
        // between two learners.
        dashboardJob?.cancel()
        if (!clockObservationStarted) {
            clockObservationStarted = true
            wallClockGuard.rollbackDetected()
                .onEach { detected -> extras.update { it.copy(clockMovedBack = detected) } }
                .launchIn(viewModelScope)
        }
        dashboardJob = viewModelScope.launch {
            extras.update {
                it.copy(
                    godModeEnabled = runCatching { godModeManager.isEnabledNow(childId) }.getOrDefault(false),
                    storageUsedMb = calculateStorageUsedMb(),
                )
            }
            availableBadges.value = runCatching { badgeLoader.loadAll() }.getOrDefault(emptyList())

            // Sticker stream drives earnedBadgeIds directly, so parent awards and revocations
            // propagate to every collector without manual re-reads.
            collectedBadgeDao.observeBadgeIdsByChild(childId)
                .catch { emit(emptyList()) }
                .onEach { badgeIds -> _earnedBadgeIds.value = badgeIds.toSet() }
                .launchIn(this)

            val titleByLessonId = mutableMapOf<String, String>()
            suspend fun friendlyTitle(lessonId: String): String {
                titleByLessonId[lessonId]?.let { return it }
                val subject = subjectKeyForLessonId(lessonId)
                val title = subject?.let { s ->
                    moduleCatalog.modulesFor(s).asSequence()
                        .flatMap { it.lessons.asSequence() }
                        .firstOrNull { it.lessonId == lessonId }?.title
                } ?: "Lesson"
                titleByLessonId[lessonId] = title
                return title
            }

            val academic = combine(
                childProfileDao.observeById(childId),
                rewardDao.observeByChild(childId),
                lessonCompletionDao.observeByChild(childId),
            ) { child, rewards, completions ->
                AcademicSnapshot(child, rewards, completions)
            }

            val activity = combine(
                videoWatchLedgerDao.observeTotalAccreditedSeconds(childId),
                videoWatchLedgerDao.observeLedger(childId),
            ) { accreditedSeconds, ledger ->
                ActivitySnapshot(accreditedSeconds, ledger)
            }

            // "Today" is a stream, not a value captured when the screen opened: a dashboard
            // left open across midnight must move its streak window with the calendar.
            val today = localDateChangeSource.observe(ZoneId.systemDefault())

            combine(academic, activity, extras, today) { a, act, ui, localDate ->
                a.completions.map { it.lessonId }.distinct().forEach { lessonId -> friendlyTitle(lessonId) }
                buildDashboardState(ui, a, act, localDate) { lessonId -> titleByLessonId[lessonId] ?: "Lesson" }
            }
                .catch {
                    emit(
                        _state.value.copy(
                            isLoading = false,
                            loadError = "Couldn't load progress",
                        ),
                    )
                }
                .onEach { dashboardState -> _state.value = dashboardState }
                .launchIn(this)
        }
    }

    /** Rebuilds the pipeline after a read failure; the same child is re-observed from scratch. */
    fun retry() {
        val childId = lastChildId ?: return
        dashboardJob?.cancel()
        dashboardJob = null
        observedChildId = null
        _state.value = _state.value.copy(isLoading = true, loadError = null)
        load(childId)
    }

    fun onUpdateProficiency(proficiency: String) {
        if (!parentSession.isAuthorized()) return
        if (proficiency !in setOf("BEGINNER", "INTERMEDIATE", "ADVANCED")) return
        val childId = observedChildId ?: return
        viewModelScope.launch {
            val child = childProfileDao.getById(childId) ?: return@launch
            if (child.filipinoProficiency != proficiency) {
                childProfileDao.upsert(child.copy(filipinoProficiency = proficiency))
            }
        }
    }

    /** Pure projection of Room snapshots + imperative UI extras into screen state. */
    private fun buildDashboardState(
        ui: UiExtras,
        academic: AcademicSnapshot,
        activity: ActivitySnapshot,
        today: LocalDate,
        titleForLesson: (String) -> String,
    ): ParentDashboardState {
        val child = academic.child

        // One row per lesson: a retry must replace the earlier attempt, not double-count it.
        val latestCompletions = academic.completions
            .sortedWith(
                compareByDescending<LessonCompletionEntity> { it.completedAtEpochMillis }
                    .thenByDescending { it.id },
            )
            .distinctBy { it.lessonId }

        // Subject progress is sourced from lesson_completions (the written record), not from
        // progress_events (the telemetry stream). Accuracy here means first-try pass rate:
        // a lesson that needed a retry passed, but not on the first attempt.
        val bySubject = latestCompletions.groupBy { completion ->
            subjectKeyForLessonId(completion.lessonId) ?: completion.lessonId.substringBefore("-")
        }
        val subjectProgress = bySubject.map { (subj, completions) ->
            SubjectProgress(
                subject = subj,
                label = SUBJECT_LABELS[subj] ?: subj,
                lessonsCompleted = completions.size,
                accuracy = if (completions.isNotEmpty()) {
                    completions.count { it.passedOnFirstAttempt }.toFloat() / completions.size
                } else {
                    0f
                },
            )
        }.sortedByDescending { it.lessonsCompleted }

        // Mastery here reflects the written completion record: a lesson passed on the first
        // attempt is mastered; a lesson that needed a retry is worth reviewing. There is no
        // "developing" state in the app, so the dashboard must not invent one.
        val mastered = latestCompletions.count { it.passedOnFirstAttempt }
        val needsReview = latestCompletions.count { !it.passedOnFirstAttempt }
        val completedFoundationIds = latestCompletions.map { it.lessonId }
            .filter { it.startsWith("filipino-foundations-") }.toSet()
        val foundationsProgress = FOUNDATIONS_GROUPS.map { (label, lessonNumbers) ->
            FoundationsProgress(
                label = label,
                completed = lessonNumbers.count { number ->
                    "filipino-foundations-${number.toString().padStart(2, '0')}" in completedFoundationIds
                },
                total = lessonNumbers.count(),
            )
        }

        // Streak is built from the three written proof-of-learning tables: completions,
        // passed videos, and Arena passes. Progress telemetry alone never earns a day.
        val learningTimestamps = buildList {
            addAll(latestCompletions.map { it.completedAtEpochMillis })
            addAll(activity.ledger.mapNotNull { it.firstPassedAtEpochMillis })
            addAll(
                academic.rewards
                    .filter { it.metadata.startsWith("assessment_arena_passed:") }
                    .map { it.earnedAt },
            )
        }

        return ParentDashboardState(
            childName = child?.name ?: "Learner",
            grade = child?.grade ?: 3,
            totalStars = academic.rewards.filter { it.type == "STAR" }.sumOf { it.amount },
            totalCoins = academic.rewards.filter { it.type == "COIN" }.sumOf { it.amount },
            subjectProgress = subjectProgress,
            masterySummary = MasterySummary(mastered, needsReview),
            recentActivity = recentActivityLabels(latestCompletions, titleForLesson),
            streakDays = currentLearningStreak(
                localDates = localLearningDates(learningTimestamps, ZoneId.systemDefault()),
                today = today,
            ),
            godModeEnabled = ui.godModeEnabled,
            isUpdatingApp = ui.isUpdatingApp,
            updateProgress = ui.updateProgress,
            updateStatusMessage = ui.updateStatusMessage,
            storageUsedMb = ui.storageUsedMb,
            isPreloadingMedia = ui.isPreloadingMedia,
            prefetchStatusMessage = ui.prefetchStatusMessage,
            accreditedWatchSeconds = activity.accreditedSeconds,
            passedVideoCount = activity.ledger.count { it.quizPassed },
            filipinoProficiency = child?.filipinoProficiency ?: "BEGINNER",
            foundationsProgress = foundationsProgress,
            clockMovedBack = ui.clockMovedBack,
            isLoading = false
        )
    }

    /** Returns false when the caregiver session has expired, so the caller cannot claim success. */
    fun awardSticker(childId: String, badge: CollectibleBadge): Boolean {
        if (!parentSession.isAuthorized()) return false
        viewModelScope.launch {
            val actualChildId = childId.ifBlank { DEFAULT_CHILD_ID }
            collectedBadgeDao.insert(
                CollectedBadgeEntity(
                    id = "${actualChildId}_${badge.id}",
                    childId = actualChildId,
                    badgeId = badge.id,
                    biome = badge.biome,
                    earnedDate = "parent_awarded",
                    earnedAtEpochMillis = System.currentTimeMillis()
                )
            )
            // earnedBadgeIds refreshes via collectedBadgeDao.observeBadgeIdsByChild.
        }
        return true
    }

    fun revokeSticker(childId: String, badgeId: String) {
        if (!parentSession.isAuthorized()) return
        viewModelScope.launch {
            val actualChildId = childId.ifBlank { DEFAULT_CHILD_ID }
            // Actually delete the row — previously this only re-read the earned set,
            // so revoked stickers reappeared on every reload.
            collectedBadgeDao.deleteByChildAndBadgeId(actualChildId, badgeId)
            // earnedBadgeIds refreshes via collectedBadgeDao.observeBadgeIdsByChild.
        }
    }

    fun setGodModeEnabled(childId: String, enabled: Boolean) {
        if (!parentSession.isAuthorized()) return
        viewModelScope.launch {
            godModeManager.setEnabled(childId, enabled)
            extras.update { it.copy(godModeEnabled = enabled) }
        }
    }

    fun clearMediaCache() {
        if (!parentSession.isAuthorized()) return
        videoPrefetchManager.clearStorage()
        val storageMb = calculateStorageUsedMb()
        extras.update { it.copy(storageUsedMb = storageMb, prefetchStatusMessage = "Storage cleared") }
    }

    fun prefetchMedia(count: Int = 3) {
        if (extras.value.isPreloadingMedia) return
        if (!parentSession.isAuthorized()) return
        viewModelScope.launch {
            extras.update { it.copy(isPreloadingMedia = true, prefetchStatusMessage = "Prefetching next $count video lessons...") }
            val countPrefetched = videoPrefetchManager.prefetchNextVideos(count)
            val storageMb = calculateStorageUsedMb()
            val message = if (countPrefetched > 0) {
                "Downloaded $countPrefetched lesson(s) for offline use"
            } else {
                "Videos are already cached or network unavailable"
            }
            extras.update {
                it.copy(
                    isPreloadingMedia = false,
                    storageUsedMb = storageMb,
                    prefetchStatusMessage = message
                )
            }
        }
    }

    private fun calculateStorageUsedMb(): Float {
        val bytes = videoPrefetchManager.getStorageUsedBytes()
        return bytes / (1024f * 1024f)
    }

    /**
     * Delegates the download/verify pipeline to [AppUpdateManager] and only translates the
     * outcome into UI state. The screen itself contains no networking or installer logic.
     */
    fun downloadAndInstallUpdate() {
        if (extras.value.isUpdatingApp) return
        if (!parentSession.isAuthorized()) {
            extras.update { it.copy(updateStatusMessage = "Unlock the parent area again to update.") }
            return
        }
        extras.update {
            it.copy(
                isUpdatingApp = true,
                updateProgress = 0f,
                updateStatusMessage = "Connecting to DreamNAS update server..."
            )
        }

        viewModelScope.launch {
            when (val result = appUpdateManager.downloadVerifiedApk(
                candidateEndpoints = APP_UPDATE_ENDPOINTS,
                onStatus = { message -> extras.update { it.copy(updateStatusMessage = message) } },
                onProgress = { fraction -> extras.update { it.copy(updateProgress = fraction) } },
            )) {
                is AppUpdateResult.ReadyToInstall -> {
                    // The download can outlive the caregiver's session. Never launch
                    // the package installer on a revoked session.
                    if (!parentSession.isAuthorized()) {
                        extras.update {
                            it.copy(isUpdatingApp = false, updateStatusMessage = "Unlock again to install.")
                        }
                        return@launch
                    }
                    extras.update {
                        it.copy(
                            updateProgress = 1.0f,
                            updateStatusMessage = "Download complete! Opening package installer...",
                        )
                    }
                    // Keep the button disabled until the installer intent has actually launched.
                    appUpdateManager.install(result.apkFile) {
                        extras.update { it.copy(isUpdatingApp = false) }
                    }
                }
                is AppUpdateResult.Rejected -> extras.update {
                    it.copy(isUpdatingApp = false, updateStatusMessage = result.reason)
                }
                is AppUpdateResult.Failed -> extras.update {
                    it.copy(isUpdatingApp = false, updateStatusMessage = result.reason)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentDashboardScreen(childId: String, onBack: () -> Unit, viewModel: ParentDashboardViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val availableBadges by viewModel.availableBadges.collectAsStateWithLifecycle()
    val earnedBadgeIds by viewModel.earnedBadgeIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showAwardStickerDialog by remember { mutableStateOf(false) }
    var dbQuarantinedAt by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) { dbQuarantinedAt = DatabaseCorruptionGuard.quarantinedAt(context) }
    LaunchedEffect(childId) { viewModel.load(childId) }

    Column(Modifier.fillMaxSize().background(Cream)) {
        Box(Modifier.padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 12.dp)) {
            PlayTopBar(
                title = "Parent Dashboard",
                eyebrow = "Caregiver",
                onBack = onBack,
                backContentDescription = "Back",
            )
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                PlayLoadingPanel()
            }
        } else if (state.loadError != null) {
            // Never fall through to the stat cards: default zeros would read as real progress.
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                HeroCard(contentPadding = PaddingValues(28.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.loadError.orEmpty(), style = PlayType.Body, color = ReviewText)
                        Spacer(Modifier.height(16.dp))
                        PlayPrimaryButton(text = "Retry", onClick = viewModel::retry)
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Cream)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                dbQuarantinedAt?.let { stamp ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PlayroomColors.ReviewTint,
                        border = androidx.compose.foundation.BorderStroke(2.dp, Review),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = ReviewText)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Database copy kept for support", style = PlayType.Label, color = ReviewText)
                                Text(
                                    "We found a damaged database and kept a copy (" +
                                        "${DatabaseCorruptionGuard.DB_NAME}.corrupt-$stamp) instead of deleting it. " +
                                        "The app started with a fresh database. Contact support to restore.",
                                    style = PlayType.BodyS,
                                    color = Ink,
                                )
                            }
                        }
                    }
                }

                if (state.clockMovedBack) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PlayroomColors.GoldChip,
                        border = androidx.compose.foundation.BorderStroke(2.dp, SunshineGold),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = PlayroomColors.KeepsakeHeading)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Tablet clock moved backwards", style = PlayType.Label, color = PlayroomColors.KeepsakeHeading)
                                Text(
                                    "Daily quests and new reward breaks are paused until the date and time are correct. Nothing was deleted.",
                                    style = PlayType.BodyS,
                                    color = Ink,
                                )
                            }
                        }
                    }
                }

                ProgressRecoveryCard()

                // Child info card
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(state.childName, style = PlayType.CardTitle, color = Ink)
                            Text("Grade ${state.grade}", style = PlayType.Body, color = PlayroomColors.Muted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatBadge("Star", state.totalStars, HeritageGold)
                            StatBadge("Coin", state.totalCoins, VillageTeal)
                        }
                    }
                }

                FilipinoLanguageLevelCard(state.filipinoProficiency, viewModel::onUpdateProficiency)
                FilipinoFoundationsProgressCard(state.foundationsProgress)
                CaregiverPhrasesDeck()

                // App Update Card for LAN & Guest VLAN
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconTile(
                                background = PlayroomColors.TealTile,
                                tint = VillageTeal,
                                icon = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                size = 48.dp,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "App Updates (Local DreamNAS)",
                                    style = PlayType.CardTitleS,
                                    color = Ink
                                )
                                val packageInfo = remember(context) {
                                    runCatching {
                                        context.packageManager.getPackageInfo(context.packageName, 0)
                                    }.getOrNull()
                                }
                                @Suppress("DEPRECATION")
                                val installedVersionCode = runCatching {
                                    context.packageManager.getPackageInfo(context.packageName, 0).versionCode
                                }.getOrNull()
                                val installedVersion = packageInfo?.versionName ?: "Unknown"
                                Text(
                                    "Installed: v$installedVersion (code ${installedVersionCode ?: "?"}) · Direct update over Wi-Fi",
                                    style = PlayType.BodyS,
                                    color = PlayroomColors.Muted
                                )
                            }
                        }

                        if (state.isUpdatingApp) {
                            PlayProgressBar(
                                progress = state.updateProgress,
                                accent = VillageTeal,
                                height = 8.dp,
                            )
                        }

                        if (state.updateStatusMessage != null) {
                            Text(
                                state.updateStatusMessage!!,
                                style = PlayType.LabelS,
                                color = VillageTeal
                            )
                        }

                        PlayPrimaryButton(
                            text = if (state.isUpdatingApp) "Downloading Update..." else "Check & Install Latest Update",
                            onClick = { viewModel.downloadAndInstallUpdate() },
                            enabled = !state.isUpdatingApp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Manual Sticker Awarding Card
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconTile(
                                background = PlayroomColors.GoldChip,
                                tint = HeritageGold,
                                icon = Icons.Default.Stars,
                                contentDescription = null,
                                size = 48.dp,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Manual Sticker Rewards",
                                    style = PlayType.CardTitleS,
                                    color = Ink
                                )
                                Text(
                                    "Unlocked: ${earnedBadgeIds.size} of ${availableBadges.size} Wildlife Stickers",
                                    style = PlayType.BodyS,
                                    color = PlayroomColors.Muted
                                )
                            }
                        }

                        PlayPrimaryButton(
                            text = "Award Animal Sticker to Maxine",
                            onClick = { showAwardStickerDialog = true },
                            gold = true,
                            modifier = Modifier.fillMaxWidth(),
                            leading = {
                                Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Molasses, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                            },
                        )
                    }
                }

                // Mastery summary
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        MasteryChip("Mastered", state.masterySummary.mastered, SuccessGreenText)
                        MasteryChip("Needs Review", state.masterySummary.needsReview, ReviewText)
                    }
                }

                // Subject progress
                Text("Subject Progress", style = PlayType.CardTitle, color = Ink)
                state.subjectProgress.forEach { sp ->
                    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sp.label, style = PlayType.Label, color = Ink)
                            val lessonWord = if (sp.lessonsCompleted == 1) "lesson" else "lessons"
                            Text("${sp.lessonsCompleted} $lessonWord · ${(sp.accuracy * 100).toInt()}% accuracy", style = PlayType.BodyS, color = PlayroomColors.Muted)
                        }
                        Spacer(Modifier.height(8.dp))
                        PlayProgressBar(
                            progress = sp.accuracy.coerceIn(0f, 1f),
                            accent = VillageTeal,
                            height = 8.dp,
                        )
                    }
                }

                // Recent activity
                if (state.recentActivity.isNotEmpty()) {
                    Text("Recent Activity", style = PlayType.CardTitle, color = Ink)
                    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        state.recentActivity.forEachIndexed { idx, activity ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, "Done", tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(activity, style = PlayType.BodyS, color = Ink)
                            }
                            if (idx < state.recentActivity.lastIndex) {
                                HorizontalDivider(color = PlayroomColors.Divider, thickness = 1.dp)
                            }
                        }
                    }
                } else {
                    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Text("No learning activity yet — completed lessons will appear here.", style = PlayType.Body, color = PlayroomColors.Muted)
                    }
                }

                // Day streak — consecutive local days with learning activity
                if (state.streakDays > 0) {
                    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTile(
                                background = PlayroomColors.ReviewTint,
                                tint = Coral,
                                icon = Icons.Default.LocalFireDepartment,
                                contentDescription = "Streak",
                                size = 48.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("${state.streakDays} day streak!", style = PlayType.CardTitleS, color = Ink)
                                Text("Keep learning every day to grow your Playroom", style = PlayType.BodyS, color = PlayroomColors.Muted)
                            }
                        }
                    }
                }

                // Accredited Video Learning Stats Card
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconTile(
                            background = PlayroomColors.TealTile,
                            tint = VillageTeal,
                            icon = Icons.Default.PlayCircle,
                            contentDescription = null,
                            size = 48.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Accredited Video Learning",
                                style = PlayType.CardTitleS,
                                color = Ink
                            )
                            val watchMinutes = state.accreditedWatchSeconds / 60
                            Text(
                                "$watchMinutes mins accredited · ${state.passedVideoCount} video checks passed",
                                style = PlayType.BodyS,
                                color = PlayroomColors.Muted
                            )
                        }
                    }
                }

                // Smart Media Storage Management
                Text("Offline Video Storage", style = PlayType.CardTitle, color = Ink)
                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Cached Video Lessons",
                                    style = PlayType.CardTitleS,
                                    color = Ink,
                                )
                                Text(
                                    "%.1f MB on device".format(state.storageUsedMb),
                                    style = PlayType.BodyS,
                                    color = PlayroomColors.Muted,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PlaySecondaryButton(
                                    text = if (state.isPreloadingMedia) "Loading..." else "Pre-cache Next 3",
                                    onClick = { viewModel.prefetchMedia(3) },
                                    enabled = !state.isPreloadingMedia,
                                )
                                if (state.storageUsedMb > 0f) {
                                    PlaySecondaryButton(
                                        text = "Free Space",
                                        onClick = { viewModel.clearMediaCache() },
                                    )
                                }
                            }
                        }

                        val statusMsg = state.prefetchStatusMessage
                        if (statusMsg != null) {
                            Text(
                                statusMsg,
                                style = PlayType.LabelS,
                                color = VillageTeal
                            )
                        }
                    }
                }

                WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("God mode", style = PlayType.CardTitleS, color = Ink)
                            Text(
                                "Preview unlocks Playground, every sticker, and all sanctuary rewards for 30 minutes. Existing progress is not changed.",
                                style = PlayType.BodyS,
                                color = PlayroomColors.Muted,
                            )
                        }
                        Switch(
                            checked = state.godModeEnabled,
                            onCheckedChange = { enabled -> viewModel.setGodModeEnabled(childId, enabled) },
                            modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp).semantics {
                                contentDescription = if (state.godModeEnabled) "God mode enabled" else "God mode disabled"
                            },
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (showAwardStickerDialog) {
        AwardStickerDialog(
            badges = availableBadges,
            earnedBadgeIds = earnedBadgeIds,
            onDismiss = { showAwardStickerDialog = false },
            onAward = { badge ->
                val awarded = viewModel.awardSticker(childId, badge)
                val message = if (awarded) {
                    context.getString(
                        R.string.parent_award_sticker_success,
                        badge.name,
                        state.childName.ifBlank { context.getString(R.string.parent_default_child_name) },
                    )
                } else {
                    context.getString(R.string.parent_session_expired)
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun AwardStickerDialog(
    badges: List<CollectibleBadge>,
    earnedBadgeIds: Set<String>,
    onDismiss: () -> Unit,
    onAward: (CollectibleBadge) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = White,
        title = {
            Text("Award Sticker to Child", style = PlayType.CardTitle, color = Ink)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                Text(
                    "Select a wildlife sticker to unlock immediately:",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                androidx.compose.foundation.lazy.LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val sortedBadges = badges.sortedWith(
                        compareBy<CollectibleBadge> { it.id in earnedBadgeIds }
                            .thenBy { it.name }
                    )

                    items(sortedBadges.size) { index ->
                        val badge = sortedBadges[index]
                        val isEarned = badge.id in earnedBadgeIds

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isEarned) PlayroomColors.SuccessTint else Cream,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconTile(
                                    background = if (isEarned) PlayroomColors.TealTile else PlayroomColors.GoldChip,
                                    tint = if (isEarned) VillageTeal else HeritageGold,
                                    icon = Icons.Default.Pets,
                                    contentDescription = null,
                                    size = 40.dp,
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        badge.name,
                                        style = PlayType.Label,
                                        color = Ink
                                    )
                                    Text(
                                        "${badge.biome.replace('_', ' ').replaceFirstChar(Char::titlecase)} · ${badge.title}",
                                        style = PlayType.BodyS,
                                        color = PlayroomColors.Muted
                                    )
                                }

                                if (isEarned) {
                                    StatusChip(text = "Unlocked", kind = StatusChipKind.Success, compact = true)
                                } else {
                                    PlayPrimaryButton(
                                        text = "Award",
                                        onClick = { onAward(badge) },
                                        gold = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PlaySecondaryButton(text = "Done", onClick = onDismiss)
        }
    )
}

@Composable
private fun FilipinoLanguageLevelCard(selected: String, onSelected: (String) -> Unit) {
    val choices = listOf(
        "BEGINNER" to "Baguhan / Zero-Beginner",
        "INTERMEDIATE" to "May Kaunti / Some Basics",
        "ADVANCED" to "Handa sa Baitang 3 / Grade Ready",
    )
    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Filipino Language Level", style = PlayType.CardTitleS, color = Ink)
            Text("Choose the level that best describes your child today.", style = PlayType.BodyS, color = PlayroomColors.Muted)
            choices.forEach { (value, label) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected == value, onClick = { onSelected(value) })
                    Text(label, modifier = Modifier.weight(1f), style = PlayType.Body, color = Ink)
                }
            }
        }
    }
}

@Composable
private fun FilipinoFoundationsProgressCard(groups: List<FoundationsProgress>) {
    val completed = groups.sumOf { it.completed }
    val total = groups.sumOf { it.total }.coerceAtLeast(1)
    WhiteCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Filipino Foundations Progress", style = PlayType.CardTitleS, color = Ink)
            Text("$completed of 24 Pre-A1 micro-lessons complete", style = PlayType.BodyS, color = PlayroomColors.Muted)
            PlayProgressBar(
                progress = completed.toFloat() / total,
                accent = VillageTeal,
                height = 8.dp,
            )
            groups.forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(group.label, style = PlayType.BodyS, color = Ink)
                    Text("${group.completed}/${group.total}", style = PlayType.LabelS, color = VillageTeal)
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = PlayType.CardTitleS, color = color)
        Text(label, style = PlayType.LabelXS, color = PlayroomColors.Muted)
    }
}

@Composable
private fun MasteryChip(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$count", style = PlayType.CardTitle, color = color)
        Text(label, style = PlayType.BodyS, color = PlayroomColors.Muted)
    }
}
