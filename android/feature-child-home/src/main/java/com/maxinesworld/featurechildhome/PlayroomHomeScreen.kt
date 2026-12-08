package com.maxinesworld.featurechildhome

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxinesworld.coredesignsystem.WindowProfile
import com.maxinesworld.coredesignsystem.components.PlayPreviewModeBanner
import com.maxinesworld.coredesignsystem.components.PlayStaleBanner
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.coredesignsystem.windowProfileFor
import com.maxinesworld.coredesignsystem.windowProfileForWidth
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt

// ─── Playroom aliases ────────────────────────────────────────────────
// Feature code uses the shared design-system tokens; these aliases preserve
// the concise names used throughout this screen.
internal val PlayGoldTop = PlayroomColors.GoldTop
internal val PlayGoldMid = PlayroomColors.GoldMid
internal val PlayCoralBottom = Coral
internal val PlayTeal = VillageTeal
internal val PlayTealPressed = PlayroomColors.TealPressed
internal val PlayInk = Ink
internal val PlayInkDark = DeepNight
internal val PlayCream = Cream
internal val PlayWhite = White
internal val PlaySunshine = SunshineGold
internal val PlayCoral = Coral
internal val PlaySuccess = SuccessGreen
internal val PlayError = OnError
internal val PlayMuted = PlayroomColors.Muted

internal val SubjectAccent = PlayroomColors.SubjectAccent
internal val SubjectPale = PlayroomColors.SubjectPale

/** Stable semantics hooks for child-home interaction and accessibility tests. */
internal object PlayroomHomeTestTags {
    const val LoadingCard = "home_loading_card"
    const val TodayQuest = "home_today_quest"
    const val Streak = "home_streak"
    const val Collection = "home_collection"
    const val Sanctuary = "home_sanctuary"
    const val Parents = "home_parents"
    const val SelectedNavigation = "home_nav_selected"

    /** Container for the wide-window navigation rail (not the bottom bar). */
    const val NavRail = "home_nav_rail"

    /** Container for the compact/medium bottom navigation bar (not the rail). */
    const val BottomNav = "home_nav_bottom_bar"
    const val SubjectGrid = "home_subjects"
    const val SubjectsHeading = "home_subjects_heading"
    const val GodModeBanner = "home_god_mode_banner"

    fun subject(id: String): String = "home_subject_$id"
}

// ─── Width classes (DESIGN.md §9 / design.md §7.1) ───

/**
 * Home's width class is the shared ladder, not a second copy of it (F15).
 * A width is Wide here exactly when `WindowProfile.isWide` says so.
 */
internal enum class HomeWidthClass { Wide, Medium, Narrow, Compact }

internal fun homeWidthClassFor(maxWidth: Dp): HomeWidthClass = when (windowProfileForWidth(maxWidth)) {
    WindowProfile.EXPANDED, WindowProfile.LARGE_TABLET -> HomeWidthClass.Wide
    WindowProfile.MEDIUM -> HomeWidthClass.Medium
    WindowProfile.NARROW -> HomeWidthClass.Narrow
    WindowProfile.COMPACT -> HomeWidthClass.Compact
}

/**
 * Two-column Arena + Quick Bits row (DESIGN.md §9, L11/F30):
 * - `>= 680 dp` and fontScale < 1.3: two equal columns with 16 dp gap. 680 dp is
 *   Home's own threshold inside Narrow, not a fifth band (T02): at 725 dp
 *   portrait (Class B) the stacked row pushed every subject card below the fold.
 * - `>= 840 dp` (Medium) keeps the same row; 1099 dp is still two-up.
 * - Narrow below 680 dp, Compact (< 600 dp), or fontScale >= 1.3: stack full
 *   width so scaled text and trailing actions never clip.
 */
internal fun shouldUseTwoColumnFeatureRow(maxWidth: Dp, fontScale: Float): Boolean =
    maxWidth >= 680.dp && fontScale < 1.3f

/**
 * Maximum subject columns given width class + font scale (DESIGN.md §9, design.md §7.1–7.2):
 * - fontScale >= 1.8: 1 column everywhere
 * - fontScale >= 1.3: 2 columns at >= 720 dp, 1 column below 720 dp
 * - fontScale < 1.3: 3 columns at Medium (840–1099 dp) and Wide fallback,
 *   2 columns at Narrow (600–839 dp), 1 column at Compact (< 600 dp).
 */
internal fun subjectGridColumns(maxWidth: Dp, fontScale: Float): Int {
    val widthClass = homeWidthClassFor(maxWidth)
    return when {
        fontScale >= 1.8f -> 1
        fontScale >= 1.3f -> if (maxWidth >= 720.dp) 2 else 1
        else -> when (widthClass) {
            HomeWidthClass.Wide -> 3
            HomeWidthClass.Medium -> 3
            HomeWidthClass.Narrow -> 2
            HomeWidthClass.Compact -> 1
        }
    }
}

/**
 * Option 3 Playroom Collections home (design.md). Stateless and previewable;
 * the route owns the ViewModel and navigation.
 */
@Composable
fun PlayroomHomeScreen(
    state: PlayroomHomeUiState,
    onSubjectClick: (String) -> Unit,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    onHomeClick: () -> Unit,
    onCollectionClick: () -> Unit,
    onTreatShopClick: () -> Unit = {},
    onVideosClick: () -> Unit = {},
    onAssessmentsClick: () -> Unit = {},
    onQuickBitsClick: () -> Unit = onVideosClick,
    onParentsClick: () -> Unit,
    onOpenCollection: () -> Unit = onCollectionClick,
    onVisitSanctuary: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onRetry: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to PlayroomColors.GoldTop,
                    0.4f to PlayroomColors.GoldMid,
                    1f to PlayroomColors.SunsetBottom,
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val fullWidth = maxWidth
        val windowLayout = windowProfileFor(fullWidth, maxHeight)
        val widthClass = homeWidthClassFor(fullWidth)
        val columns = subjectGridColumns(fullWidth, fontScale)
        val isWide1a = widthClass == HomeWidthClass.Wide && fontScale < 1.3f
        // F01/L03: a landscape phone (731x411 dp) or split window cannot afford a
        // pinned header plus a pinned bottom bar. From 600 dp up the nav rail
        // replaces the bottom bar and the header scrolls inline; below 600 dp the
        // bar stays and only the header unpins.
        val compactHeight = windowLayout.isCompactHeight
        val useRail = isWide1a || (windowLayout.profile != WindowProfile.COMPACT && compactHeight)

        val context = LocalContext.current
        val networkOnline by produceState(initialValue = isOnline(context)) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            if (manager == null) {
                value = false
                return@produceState
            }
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    value = true
                }

                override fun onLost(network: Network) {
                    value = isOnline(context)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            }
            manager.registerDefaultNetworkCallback(callback)
            awaitDispose { manager.unregisterNetworkCallback(callback) }
        }
        val isOffline = !networkOnline

        if (useRail) {
            val contentState = state as? PlayroomHomeUiState.Content
            Row(modifier = Modifier.fillMaxSize()) {
                PlayroomNavRail(
                    onHomeClick = onHomeClick,
                    onCollectionClick = onCollectionClick,
                    onVisitSanctuary = onVisitSanctuary,
                    onParentsClick = onParentsClick,
                    compactHeight = compactHeight,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp, vertical = 14.dp),
                ) {
                    WidePlayroomHeader(
                        childName = contentState?.childName.orEmpty(),
                        offline = contentState?.offline == true || isOffline,
                        showPills = contentState != null,
                        rangerDays = contentState?.rangerDaysThisWeek.orEmpty(),
                        starBalance = contentState?.starBalance ?: 0,
                        coinBalance = contentState?.coinBalance ?: 0,
                        keepsakes = contentState?.ownedKeepsakes.orEmpty(),
                        compactHeight = compactHeight,
                    )

                    when (state) {
                        is PlayroomHomeUiState.Loading -> {
                            Spacer(Modifier.height(if (compactHeight) 16.dp else 24.dp))
                            if (compactHeight) {
                                CompactLoadingPlaceholder()
                            } else {
                                LoadingPlaceholders(columns = 6)
                            }
                        }
                        is PlayroomHomeUiState.Error -> ErrorCard(
                            message = state.message,
                            canRetry = state.canRetry,
                            onRetry = onRetry,
                            onBack = onBack,
                        )
                        is PlayroomHomeUiState.Content -> if (compactHeight) {
                            // Short window: keep the portrait reading order inside
                            // the recovered viewport instead of the wide hero row,
                            // which is a landscape-with-height layout (T10).
                            val railContentWidth = (fullWidth - 104.dp).coerceAtLeast(0.dp)
                            Spacer(Modifier.height(12.dp))
                            ContentLayout(
                                content = state,
                                columns = subjectGridColumns(railContentWidth, fontScale),
                                twoColumnFeatureRow = shouldUseTwoColumnFeatureRow(railContentWidth, fontScale),
                                compactRail = true,
                                compactContentWidth = railContentWidth,
                                sanctuaryBoardColumns = sanctuaryBoardColumnsFor(fullWidth),
                                onSubjectClick = onSubjectClick,
                                onQuestAction = onQuestAction,
                                onQuestTargetClick = onQuestTargetClick,
                                onOpenCollection = onOpenCollection,
                                onVisitSanctuary = onVisitSanctuary,
                                onOpenJournal = onOpenJournal,
                                onTreatShopClick = onTreatShopClick,
                                onAssessmentsClick = onAssessmentsClick,
                                onQuickBitsClick = onQuickBitsClick,
                            )
                        } else {
                            WideContentLayout(
                                content = state,
                                onSubjectClick = onSubjectClick,
                                onQuestAction = onQuestAction,
                                onQuestTargetClick = onQuestTargetClick,
                                onOpenCollection = onOpenCollection,
                                onAssessmentsClick = onAssessmentsClick,
                                onQuickBitsClick = onQuickBitsClick,
                            )
                        }
                    }
                }
            }
        } else {
            val contentState = state as? PlayroomHomeUiState.Content
            val twoColumnFeatureRow = shouldUseTwoColumnFeatureRow(fullWidth, fontScale)
            val header: @Composable () -> Unit = {
                PlayroomHeader(
                    childName = contentState?.childName.orEmpty(),
                    offline = contentState?.offline == true || isOffline,
                    wide = false,
                    showStreak = contentState != null,
                    rangerDays = contentState?.rangerDaysThisWeek.orEmpty(),
                    starBalance = contentState?.starBalance ?: 0,
                    coinBalance = contentState?.coinBalance ?: 0,
                    keepsakes = contentState?.ownedKeepsakes.orEmpty(),
                )
            }
            val body: @Composable () -> Unit = {
                when (state) {
                    is PlayroomHomeUiState.Loading -> if (compactHeight) {
                        CompactLoadingPlaceholder()
                    } else {
                        LoadingPlaceholders(columns = columns)
                    }
                    is PlayroomHomeUiState.Error -> ErrorCard(
                        message = state.message,
                        canRetry = state.canRetry,
                        onRetry = onRetry,
                        onBack = onBack,
                    )
                    is PlayroomHomeUiState.Content -> ContentLayout(
                        content = state,
                        columns = columns,
                        twoColumnFeatureRow = twoColumnFeatureRow,
                        sanctuaryBoardColumns = sanctuaryBoardColumnsFor(fullWidth),
                        onSubjectClick = onSubjectClick,
                        onQuestAction = onQuestAction,
                        onQuestTargetClick = onQuestTargetClick,
                        onOpenCollection = onOpenCollection,
                        onVisitSanctuary = onVisitSanctuary,
                        onOpenJournal = onOpenJournal,
                        onTreatShopClick = onTreatShopClick,
                        onAssessmentsClick = onAssessmentsClick,
                        onQuickBitsClick = onQuickBitsClick,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (fullWidth >= 600.dp) 32.dp else 16.dp, vertical = 16.dp),
            ) {
                if (!compactHeight) {
                    header()
                    Spacer(Modifier.height(16.dp))
                }

                // Only the body (and, in a short window, the header) scrolls; the
                // bottom navigation stays fixed and reachable.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (compactHeight) {
                        header()
                    }
                    body()
                }

                Spacer(Modifier.height(16.dp))
                PlayroomBottomNav(
                    onHomeClick = onHomeClick,
                    onCollectionClick = onCollectionClick,
                    onVisitSanctuary = onVisitSanctuary,
                    onParentsClick = onParentsClick,
                    compact = widthClass == HomeWidthClass.Compact || fontScale >= 1.3f,
                )
            }
        }
    }
}

// ─── Wide 1a Content layout (DESIGN.md §4.2) ─────────────────────────

@Composable
private fun WideContentLayout(
    content: PlayroomHomeUiState.Content,
    onSubjectClick: (String) -> Unit,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    onOpenCollection: () -> Unit,
    onAssessmentsClick: () -> Unit,
    onQuickBitsClick: () -> Unit,
) {
    val firstAvailableId = content.subjects.firstOrNull { it.isAvailable }?.id
    val focusRequester = remember { FocusRequester() }
    val questAction: (QuestAction) -> Unit = { action ->
        if (action == QuestAction.ChooseSubject && firstAvailableId != null) {
            focusRequester.requestFocus()
        } else {
            onQuestAction(action)
        }
    }

    if (content.staleBanner) {
        Spacer(Modifier.height(12.dp))
        PlayStaleBanner(text = stringResource(R.string.home_stale_banner))
    }

    content.quest.godModePreviewMinutes?.let { minutes ->
        Spacer(Modifier.height(12.dp))
        PlayPreviewModeBanner(
            text = stringResource(R.string.home_preview_mode_banner, minutes),
            modifier = Modifier
                .testTag(PlayroomHomeTestTags.GodModeBanner)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Preview mode ends in $minutes minutes"
                },
        )
    }

    Spacer(Modifier.height(14.dp))

    // Hero row: Quest card (1.5f) + side column (1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.Top,
    ) {
        WideTodayQuestCard(
            quest = content.quest,
            onQuestAction = questAction,
            onQuestTargetClick = onQuestTargetClick,
            modifier = Modifier
                .weight(1.5f)
                .fillMaxHeight(),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WideAssessmentArenaRow(onClick = onAssessmentsClick)
            WideQuickBitsRow(onClick = onQuickBitsClick)
            WideWildlifeStickersCard(
                wildlifeStickers = content.wildlifeStickers,
                questComplete = content.quest.isComplete,
                onOpenCollection = onOpenCollection,
                modifier = Modifier.weight(1f),
            )
        }
    }

    // L08: 12 + 8 dp (was 16 + 10) so the subject row clears the taskbar at 720 dp.
    Spacer(Modifier.height(12.dp))

    Text(
        text = stringResource(R.string.home_explore_subjects),
        style = PlayType.CardTitle.copy(fontSize = 22.sp, lineHeight = 26.sp),
        color = Ink,
        maxLines = 2,
        modifier = Modifier
            .testTag(PlayroomHomeTestTags.SubjectsHeading)
            .semantics { heading() },
    )

    Spacer(Modifier.height(8.dp))

    WideSubjectGrid(
        subjects = content.subjects,
        openingSubjectId = content.openingSubjectId,
        firstFocusId = firstAvailableId,
        firstFocusRequester = focusRequester,
        onSubjectClick = onSubjectClick,
    )
}

// ─── Content layout (Compact/Medium/Large font) ──────────────────────

@Composable
private fun ContentLayout(
    content: PlayroomHomeUiState.Content,
    columns: Int,
    twoColumnFeatureRow: Boolean,
    onSubjectClick: (String) -> Unit,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    onOpenCollection: () -> Unit,
    onVisitSanctuary: () -> Unit,
    onOpenJournal: () -> Unit = {},
    onTreatShopClick: () -> Unit,
    onAssessmentsClick: () -> Unit = {},
    onQuickBitsClick: () -> Unit,
    compactRail: Boolean = false,
    compactContentWidth: Dp = 0.dp,
    sanctuaryBoardColumns: Int = 3,
) {
    // “Choose a subject” moves focus to the first available card (§11.4)
    val firstAvailableId = content.subjects.firstOrNull { it.isAvailable }?.id
    val focusRequester = remember { FocusRequester() }
    val questAction: (QuestAction) -> Unit = { action ->
        if (action == QuestAction.ChooseSubject && firstAvailableId != null) {
            focusRequester.requestFocus()
        } else {
            onQuestAction(action)
        }
    }

    if (content.staleBanner) {
        PlayStaleBanner(text = stringResource(R.string.home_stale_banner))
    }

    content.quest.godModePreviewMinutes?.let { minutes ->
        PlayPreviewModeBanner(
            text = stringResource(R.string.home_preview_mode_banner, minutes),
            modifier = Modifier
                .testTag(PlayroomHomeTestTags.GodModeBanner)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Preview mode ends in $minutes minutes"
                },
        )
    }

    Column {
        if (compactRail) {
            // Use the existing mission summary and steps dialog instead of putting all
            // assigned adventures between the heading and the action in a short window.
            WideTodayQuestCard(
                quest = content.quest,
                onQuestAction = questAction,
                onQuestTargetClick = onQuestTargetClick,
                compactHeight = true,
                availableContentWidth = compactContentWidth,
            )
        } else {
            TodayQuestCard(
                quest = content.quest,
                onQuestAction = questAction,
                onQuestTargetClick = onQuestTargetClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(20.dp))
        if (twoColumnFeatureRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                AssessmentArenaBannerCard(
                    onClick = onAssessmentsClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                QuickBitsHomeCard(
                    onClick = onQuickBitsClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AssessmentArenaBannerCard(
                    onClick = onAssessmentsClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                QuickBitsHomeCard(
                    onClick = onQuickBitsClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(32.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.home_explore_subjects),
                modifier = Modifier
                    .testTag(PlayroomHomeTestTags.SubjectsHeading)
                    .semantics { heading() },
                style = PlayType.CardTitle,
                color = Ink,
            )
            SubjectGrid(
                subjects = content.subjects,
                columns = columns,
                openingSubjectId = content.openingSubjectId,
                firstFocusId = firstAvailableId,
                firstFocusRequester = focusRequester,
                onSubjectClick = onSubjectClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(40.dp))
        WildlifeStickersPreview(
            wildlifeStickers = content.wildlifeStickers,
            onOpenCollection = onOpenCollection,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(32.dp))
        SanctuaryPreview(
            sanctuary = content.sanctuary,
            questTotal = content.quest.pawPrintTotal,
            onTreatShopClick = onTreatShopClick,
            onVisitSanctuary = onVisitSanctuary,
            onOpenJournal = onOpenJournal,
            modifier = Modifier.fillMaxWidth(),
            boardColumns = sanctuaryBoardColumns,
        )
    }
}
