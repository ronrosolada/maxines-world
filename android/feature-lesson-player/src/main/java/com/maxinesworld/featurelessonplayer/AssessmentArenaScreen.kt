package com.maxinesworld.featurelessonplayer

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.Review
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import com.maxinesworld.coremodel.AssessmentPackMetadata
import com.maxinesworld.coremodel.AssessmentQuestionItem
import com.maxinesworld.coremodel.AssessmentQuestionOption
import kotlinx.coroutines.launch

@Composable
fun AssessmentArenaRoute(
    onBack: () -> Unit,
    viewModel: AssessmentArenaViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
    @DrawableRes mascotRes: Int? = null,
    subjectArtRes: (String) -> Int? = { null },
    starBalance: Int? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    AssessmentArenaScreen(
        state = state,
        onBack = onBack,
        onSelectSubject = viewModel::selectSubject,
        onSelectCurriculum = viewModel::selectCurriculum,
        onStartQuiz = viewModel::startQuiz,
        onSelectOption = viewModel::selectOption,
        onToggleHint = viewModel::toggleHint,
        onSubmitAnswer = viewModel::submitAnswer,
        onNextQuestion = viewModel::nextQuestion,
        onRestartQuiz = viewModel::restartQuiz,
        onExitQuiz = viewModel::exitQuiz,
        onDismissCelebration = viewModel::dismissCelebration,
        onRetryClaim = viewModel::retryClaim,
        modifier = modifier,
        mascotRes = mascotRes,
        subjectArtRes = subjectArtRes,
        starBalance = starBalance,
    )
}

@Composable
fun AssessmentArenaScreen(
    state: AssessmentArenaUiState,
    onBack: () -> Unit,
    onSelectSubject: (String) -> Unit,
    onSelectCurriculum: (String) -> Unit,
    onStartQuiz: (String) -> Unit,
    onSelectOption: (String) -> Unit,
    onToggleHint: () -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onRestartQuiz: () -> Unit,
    onExitQuiz: () -> Unit,
    onDismissCelebration: () -> Unit,
    onRetryClaim: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes mascotRes: Int? = null,
    subjectArtRes: (String) -> Int? = { null },
    starBalance: Int? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (state.activeQuiz != null) {
            val packMeta = remember(state.packs, state.activeQuiz.packId) {
                state.packs.firstOrNull { it.id == state.activeQuiz.packId }
            }
            ActiveQuizView(
                quiz = state.activeQuiz,
                packTitleSubject = state.currentPack?.subjectId ?: packMeta?.subjectId ?: state.selectedSubjectId,
                curriculumName = state.currentPack?.curriculumName ?: packMeta?.curriculumName.orEmpty(),
                starBalance = starBalance,
                mascotRes = mascotRes,
                onSelectOption = onSelectOption,
                onToggleHint = onToggleHint,
                onSubmitAnswer = onSubmitAnswer,
                onNextQuestion = onNextQuestion,
                onRestartQuiz = onRestartQuiz,
                onExitQuiz = onExitQuiz,
                onRetryClaim = onRetryClaim,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ArenaHubView(
                state = state,
                starBalance = starBalance,
                mascotRes = mascotRes,
                subjectArtRes = subjectArtRes,
                onBack = onBack,
                onSelectSubject = onSelectSubject,
                onSelectCurriculum = onSelectCurriculum,
                onStartQuiz = onStartQuiz,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val animationsDisabled = LocalAnimationsDisabled.current
        AnimatedVisibility(
            visible = state.showCelebrationDialog && state.activeQuiz?.isPassed == true,
            enter = if (animationsDisabled) {
                fadeIn(animationSpec = snap())
            } else {
                fadeIn(animationSpec = tween(360)) + slideInVertically(
                    animationSpec = tween(360),
                    initialOffsetY = { it / 8 },
                )
            },
            exit = fadeOut(animationSpec = if (animationsDisabled) snap() else tween(180)),
        ) {
            state.activeQuiz?.let { quiz ->
                MiloCelebrationDialog(
                    stars = quiz.earnedStars,
                    tokens = quiz.earnedTokens,
                    score = quiz.correctCount,
                    total = quiz.total.takeIf { it > 0 } ?: quiz.items.size,
                    onDismiss = onDismissCelebration,
                )
            }
        }
    }
}

private data class ArenaSubjectTab(
    val id: String,
    val label: String,
    val shortLabel: String,
)

internal fun isArenaHubWide(maxWidth: Dp, fontScale: Float): Boolean =
    maxWidth >= 1100.dp && fontScale < 1.3f

/**
 * L13 (F07): from the 600 dp Narrow floor the hub is two columns — six equal
 * compact tabs instead of a horizontally scrolling strip, and a two-column pack
 * grid — so a landscape child sees every subject and a whole pack card. Wide
 * (>= 1100 dp) keeps its own 3-column layout; a large font scale keeps the
 * scrollable strip.
 */
internal fun isArenaHubTwoColumn(maxWidth: Dp, fontScale: Float): Boolean =
    maxWidth >= 600.dp && fontScale < 1.3f && !isArenaHubWide(maxWidth = maxWidth, fontScale = fontScale)

@Composable
private fun ArenaHubView(
    state: AssessmentArenaUiState,
    starBalance: Int?,
    @DrawableRes mascotRes: Int?,
    subjectArtRes: (String) -> Int?,
    onBack: () -> Unit,
    onSelectSubject: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSelectCurriculum: (String) -> Unit,
    onStartQuiz: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val subjects = listOf(
        ArenaSubjectTab(
            "mathematics",
            stringResource(R.string.arena_subject_mathematics),
            stringResource(R.string.arena_subject_mathematics_short),
        ),
        ArenaSubjectTab(
            "english",
            stringResource(R.string.arena_subject_english),
            stringResource(R.string.arena_subject_english_short),
        ),
        ArenaSubjectTab(
            "science",
            stringResource(R.string.arena_subject_science),
            stringResource(R.string.arena_subject_science_short),
        ),
        ArenaSubjectTab(
            "filipino",
            stringResource(R.string.arena_subject_filipino),
            stringResource(R.string.arena_subject_filipino_short),
        ),
        ArenaSubjectTab(
            "makabansa",
            stringResource(R.string.arena_subject_makabansa),
            stringResource(R.string.arena_subject_makabansa_short),
        ),
        ArenaSubjectTab(
            "gmrc",
            stringResource(R.string.arena_subject_gmrc),
            stringResource(R.string.arena_subject_gmrc_short),
        ),
    )

    val currentSubjNormalized = normalizeArenaSubjectId(state.selectedSubjectId)
    val subjectPacks = remember(state.packs, currentSubjNormalized) {
        state.packs.filter { pack ->
            normalizeArenaSubjectId(pack.subjectId) == currentSubjNormalized
        }
    }
    val samplePack = subjectPacks.firstOrNull() ?: state.packs.firstOrNull()
    val passingCount = samplePack?.passingCount ?: 8
    val questionCount = samplePack?.questionCount ?: 10
    val passedCount = state.passedPackIds.size
    val totalChallenges = state.packs.size

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(playroomBackdropBrush())
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val isCompact = maxWidth < 600.dp
        val isWide = isArenaHubWide(maxWidth = maxWidth, fontScale = fontScale)
        val twoColumn = isArenaHubTwoColumn(maxWidth = maxWidth, fontScale = fontScale)
        // Only the short two-column window needs compressed chrome.
        val shortTwoColumn = twoColumn && maxHeight < 500.dp
        val compactVertical = maxHeight < 740.dp
        val horizontalPad = if (isCompact) 16.dp else 32.dp
        val topPad = when {
            isCompact -> 12.dp
            shortTwoColumn -> 8.dp
            compactVertical -> 14.dp
            else -> 24.dp
        }
        val bottomPad = when {
            isCompact -> 12.dp
            shortTwoColumn -> 8.dp
            compactVertical -> 14.dp
            else -> 28.dp
        }
        val sectionGap = when {
            isCompact -> 12.dp
            shortTwoColumn -> 10.dp
            compactVertical -> 12.dp
            else -> 18.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPad, end = horizontalPad, top = topPad, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(sectionGap),
        ) {
            PlayTopBar(
                title = stringResource(R.string.arena_title),
                eyebrow = stringResource(R.string.arena_eyebrow),
                onBack = onBack,
                backContentDescription = stringResource(R.string.lessons_back_description),
                right = if (starBalance != null) {
                    {
                        StarsPill(
                            starBalance = starBalance,
                            label = pluralStringResource(R.plurals.lessons_stars_pill, starBalance, starBalance),
                        )
                    }
                } else {
                    null
                },
            )

            if (shortTwoColumn) {
                ArenaSummaryStrip(
                    passedCount = passedCount,
                    totalCount = totalChallenges,
                    passingCount = passingCount,
                    questionCount = questionCount,
                )
            } else {
                ArenaSummaryBanner(
                    passedCount = passedCount,
                    totalCount = totalChallenges,
                    passingCount = passingCount,
                    questionCount = questionCount,
                )
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    subjects.forEach { tab ->
                        ArenaSubjectTabButton(
                            tab = tab,
                            isSelected = currentSubjNormalized == tab.id,
                            artRes = subjectArtRes(tab.id),
                            onClick = { onSelectSubject(tab.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else if (twoColumn) {
                // L13 (F07): six equal compact tabs, so none of them is off-screen
                // and no label needs an ellipsis.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    subjects.forEach { tab ->
                        ArenaSubjectTabButton(
                            tab = tab,
                            isSelected = currentSubjNormalized == tab.id,
                            artRes = subjectArtRes(tab.id),
                            onClick = { onSelectSubject(tab.id) },
                            compact = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(subjects, key = { it.id }) { tab ->
                        ArenaSubjectTabButton(
                            tab = tab,
                            isSelected = currentSubjNormalized == tab.id,
                            artRes = subjectArtRes(tab.id),
                            onClick = { onSelectSubject(tab.id) },
                        )
                    }
                }
            }

            state.error?.let { message ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PlayroomColors.ReviewTint)
                        .border(2.dp, Review, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        style = PlayType.Label,
                        color = ReviewText,
                    )
                }
            }

            when {
                subjectPacks.isEmpty() && state.isLoading -> {
                    PlayLoadingPanel(modifier = Modifier.weight(1f))
                }

                subjectPacks.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        WhiteCard(modifier = Modifier.widthIn(max = 520.dp)) {
                            Text(
                                text = stringResource(R.string.arena_empty_subject),
                                style = PlayType.Body,
                                color = PlayroomColors.Muted,
                            )
                        }
                    }
                }

                twoColumn -> {
                    // L13 (F07): a 2-column grid from 600 dp. The first row is
                    // whole without scrolling, so a card's title and CTA are above
                    // the fold in landscape. One LazyColumn drives both columns so
                    // the header row and cards stay aligned.
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("arena-pack-viewport"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(subjectPacks.chunked(2), key = { row -> row.joinToString(",") { it.id } }) { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                row.forEach { pack ->
                                    val cardModifier = Modifier.weight(1f).fillMaxHeight()
                                    if (shortTwoColumn) {
                                        CurriculumPackCompactCard(
                                            pack = pack,
                                            subjectKey = currentSubjNormalized,
                                            isPassed = pack.id in state.passedPackIds,
                                            artRes = subjectArtRes(currentSubjNormalized),
                                            onStart = { onStartQuiz(pack.id) },
                                            modifier = cardModifier,
                                        )
                                    } else {
                                        CurriculumPackCard(
                                            pack = pack,
                                            subjectKey = currentSubjNormalized,
                                            isPassed = pack.id in state.passedPackIds,
                                            artRes = subjectArtRes(currentSubjNormalized),
                                            fillHeight = false,
                                            compactVertical = compactVertical,
                                            onStart = { onStartQuiz(pack.id) },
                                            modifier = cardModifier,
                                        )
                                    }
                                }
                                if (row.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                isWide && subjectPacks.size <= 3 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        subjectPacks.forEach { pack ->
                            CurriculumPackCard(
                                pack = pack,
                                subjectKey = currentSubjNormalized,
                                isPassed = pack.id in state.passedPackIds,
                                artRes = subjectArtRes(currentSubjNormalized),
                                fillHeight = true,
                                compactVertical = compactVertical,
                                onStart = { onStartQuiz(pack.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        items(subjectPacks, key = { it.id }) { pack ->
                            CurriculumPackCard(
                                pack = pack,
                                subjectKey = currentSubjNormalized,
                                isPassed = pack.id in state.passedPackIds,
                                artRes = subjectArtRes(currentSubjNormalized),
                                fillHeight = false,
                                compactVertical = false,
                                onStart = { onStartQuiz(pack.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * L13 (F07): the short-window summary. At 731x411 dp the 84 dp banner leaves no
 * room for a pack card, so the same counts collapse to one row with no box.
 */
@Composable
private fun ArenaSummaryStrip(
    passedCount: Int,
    totalCount: Int,
    passingCount: Int,
    questionCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.EmojiEvents,
            contentDescription = null,
            tint = PlayroomColors.KeepsakeHeading,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.arena_summary, passedCount, totalCount),
            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 20.sp),
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.arena_summary_body, passingCount, questionCount),
            style = PlayType.LabelS.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = PlayroomColors.Muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ArenaSummaryBanner(
    passedCount: Int,
    totalCount: Int,
    passingCount: Int,
    questionCount: Int,
    modifier: Modifier = Modifier,
) {
    val minBannerHeight = 84.dp
    WhiteCard(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minBannerHeight),
        contentPadding = PaddingValues(
            start = 18.dp,
            top = 12.dp,
            bottom = 12.dp,
            end = 18.dp,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minBannerHeight - 24.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                IconTile(
                    background = SunshineGold,
                    tint = PlayroomColors.KeepsakeHeading,
                    icon = Icons.Outlined.EmojiEvents,
                    contentDescription = null,
                    size = 56.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.arena_summary, passedCount, totalCount),
                        style = PlayType.Label.copy(fontSize = 19.sp, lineHeight = 26.sp),
                        color = Ink,
                    )
                    Text(
                        text = stringResource(R.string.arena_summary_body, passingCount, questionCount),
                        style = PlayType.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                        color = PlayroomColors.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArenaSubjectTabButton(
    tab: ArenaSubjectTab,
    isSelected: Boolean,
    @DrawableRes artRes: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val accent = PlayroomColors.SubjectAccent[tab.id] ?: VillageTeal
    val shape = RoundedCornerShape(18.dp)

    if (compact) {
        // L13 (F07): six equal tabs across a 667 dp row — icon above the label so
        // the short labels fit their ~96 dp columns without ellipsis.
        Column(
            modifier = modifier
                .heightIn(min = 64.dp)
                .clip(shape)
                .background(if (isSelected) White else Cream)
                .then(
                    if (isSelected) {
                        Modifier.border(3.dp, accent, shape)
                    } else {
                        Modifier
                    },
                )
                .selectable(
                    selected = isSelected,
                    role = Role.Tab,
                    onClick = onClick,
                )
                .semantics(mergeDescendants = true) { contentDescription = tab.label }
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TabArt(tab = tab, artRes = artRes, accent = accent, size = 28.dp, glyph = 18.dp)
            Text(
                text = tab.shortLabel,
                style = PlayType.LabelS.copy(fontSize = 13.sp, lineHeight = 16.sp),
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    Row(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (isSelected) White else Cream)
            .then(
                if (isSelected) {
                    Modifier.border(3.dp, accent, shape)
                } else {
                    Modifier
                },
            )
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) { contentDescription = tab.label }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabArt(tab = tab, artRes = artRes, accent = accent, size = 40.dp, glyph = 22.dp)
        Text(
            text = tab.label,
            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 18.sp),
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The tab's subject art, or the fallback glyph in its subject-pale tile. */
@Composable
private fun TabArt(
    tab: ArenaSubjectTab,
    @DrawableRes artRes: Int?,
    accent: Color,
    size: Dp,
    glyph: Dp,
) {
    if (artRes != null) {
        Image(
            painter = painterResource(artRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(if (size == 40.dp) 12.dp else 9.dp))
                .background(PlayroomColors.SubjectPale[tab.id] ?: PlayroomColors.TealTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.School,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(glyph),
            )
        }
    }
}

/**
 * L13 (F07): the card for the 2-column landscape grid. Same data, same claim
 * path, but the art becomes a square rail beside the copy so a card fits the
 * ~300 dp the 731x411 dp body can give it — title, meta and CTA all above the
 * fold without scrolling.
 */
@Composable
private fun CurriculumPackCompactCard(
    pack: AssessmentPackMetadata,
    subjectKey: String,
    isPassed: Boolean,
    @DrawableRes artRes: Int?,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subjectAccent = PlayroomColors.SubjectAccent[subjectKey] ?: VillageTeal
    val subjectPale = PlayroomColors.SubjectPale[subjectKey] ?: PlayroomColors.TealTint
    WhiteCard(
        modifier = modifier.testTag("arena-pack-${pack.id}"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier
                        .width(48.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(subjectPale),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (artRes != null) {
                        Image(
                            painter = painterResource(artRes),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(34.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = subjectAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = pack.title,
                        style = PlayType.CardTitleS.copy(fontSize = 16.sp, lineHeight = 20.sp),
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.arena_pack_meta, pack.questionCount, pack.passingCount),
                            style = PlayType.LabelS.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = PlayroomColors.Muted,
                            maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                        StatusChip(
                            text = stringResource(
                                if (isPassed) R.string.arena_passed_plain else R.string.arena_not_tried,
                            ),
                            kind = if (isPassed) StatusChipKind.Success else StatusChipKind.Neutral,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (isPassed) {
                PlaySecondaryButton(
                    text = stringResource(R.string.arena_retake_quiz),
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                PlayPrimaryButton(
                    text = stringResource(R.string.arena_take_quiz),
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CurriculumPackCard(
    pack: AssessmentPackMetadata,
    subjectKey: String,
    isPassed: Boolean,
    @DrawableRes artRes: Int?,
    fillHeight: Boolean,
    compactVertical: Boolean,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subjectAccent = PlayroomColors.SubjectAccent[subjectKey] ?: VillageTeal
    val subjectPale = PlayroomColors.SubjectPale[subjectKey] ?: PlayroomColors.TealTint
    val codeInk: Color = if (subjectKey == "english") PlayroomColors.EnglishInk else subjectAccent

    WhiteCard(
        modifier = modifier.testTag("arena-pack-${pack.id}"),
        contentPadding = PaddingValues(if (compactVertical) 16.dp else 20.dp),
    ) {
        Column(
            modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .padding(bottom = if (fillHeight) 12.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactVertical) 8.dp else 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compactVertical) 42.dp else 46.dp)
                        .clip(CircleShape)
                        .background(subjectPale),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = pack.curriculum.uppercase(),
                        style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                        color = codeInk,
                    )
                }

                Text(
                    text = pack.curriculumName,
                    style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 19.sp),
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                StatusChip(
                    text = stringResource(if (isPassed) R.string.arena_passed_plain else R.string.arena_not_tried),
                    kind = if (isPassed) StatusChipKind.Success else StatusChipKind.Neutral,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compactVertical) 74.dp else 96.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(subjectPale),
                contentAlignment = Alignment.Center,
            ) {
                if (artRes != null) {
                    Image(
                        painter = painterResource(artRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(if (compactVertical) 62.dp else 80.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = subjectAccent,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            Text(
                text = pack.title,
                style = PlayType.CardTitleS.copy(
                    fontSize = if (compactVertical) 19.sp else 21.sp,
                    lineHeight = if (compactVertical) 24.sp else 27.sp,
                ),
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = pack.description,
                style = PlayType.Body.copy(
                    fontSize = if (compactVertical) 14.sp else 15.sp,
                    lineHeight = if (compactVertical) 19.sp else 21.sp,
                ),
                color = PlayroomColors.Muted,
                maxLines = if (compactVertical) 2 else 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (fillHeight) {
                Spacer(Modifier.weight(1f))
            } else {
                Spacer(Modifier.height(4.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.arena_pack_meta, pack.questionCount, pack.passingCount),
                    style = PlayType.LabelS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = PlayroomColors.Muted,
                )
                StatusChip(
                    text = stringResource(R.string.arena_pack_reward_stars, 10),
                    kind = StatusChipKind.Reward,
                )
            }

            if (isPassed) {
                PlaySecondaryButton(
                    text = stringResource(R.string.arena_retake_quiz),
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                PlayPrimaryButton(
                    text = stringResource(R.string.arena_take_quiz),
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ActiveQuizView(
    quiz: ActiveAssessmentQuizState,
    packTitleSubject: String,
    curriculumName: String,
    starBalance: Int?,
    @DrawableRes mascotRes: Int?,
    onSelectOption: (String) -> Unit,
    onToggleHint: () -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onRestartQuiz: () -> Unit,
    onExitQuiz: () -> Unit,
    onRetryClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentItem = quiz.currentItem()
    val attemptOptions = currentItem?.let {
        orderedOptions(it.options, quiz.optionOrder[it.sequence.toString()], id = { option -> option.id })
    }.orEmpty()
    val copy = arenaCopy(quiz.language)
    var showExitDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showVoiceUnavailable = {
        scope.launch { snackbarHostState.showSnackbar(copy.voiceUnavailable) }
        Unit
    }

    val ttsContext = LocalContext.current
    val ttsPlayer = remember { LessonTtsPlayer(ttsContext) }
    val soundPlayer = remember { ArenaSoundEffectPlayer(ttsContext) }
    val haptic = LocalHapticFeedback.current
    val feedbackDisabled = LocalAnimationsDisabled.current
    DisposableEffect(Unit) {
        onDispose { ttsPlayer.shutdown(); soundPlayer.close() }
    }
    LaunchedEffect(quiz.currentIndex) { ttsPlayer.stop() }
    LaunchedEffect(quiz.currentIndex, quiz.isAnswerSubmitted) {
        arenaAnswerSound(quiz.isAnswerSubmitted, quiz.isCorrect)?.let { effect ->
            if (!feedbackDisabled) {
                soundPlayer.play(effect)
                haptic.performHapticFeedback(
                    if (effect == ArenaSoundEffect.CORRECT) HapticFeedbackType.LongPress
                    else HapticFeedbackType.TextHandleMove,
                )
            }
        }
    }
    LaunchedEffect(quiz.isFinished, quiz.isPassed, quiz.claimState) {
        if (quiz.isFinished && quiz.isPassed && quiz.claimState == ClaimState.COMMITTED && !feedbackDisabled) {
            soundPlayer.play(ArenaSoundEffect.CELEBRATION)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val handleExitRequest = {
        if (!quiz.isFinished && (quiz.currentIndex > 0 || quiz.selectedOptionId != null || quiz.isAnswerSubmitted)) {
            showExitDialog = true
        } else {
            onExitQuiz()
        }
    }

    BackHandler(enabled = true) {
        handleExitRequest()
    }

    if (showExitDialog) {
        PlayLeaveQuizDialog(
            onStay = { showExitDialog = false },
            onLeave = {
                showExitDialog = false
                onExitQuiz()
            },
        )
    }

    val subjectLabel = arenaSubjectDisplayName(packTitleSubject)
    val eyebrow = if (curriculumName.isNotBlank()) {
        "$subjectLabel · $curriculumName"
    } else {
        subjectLabel
    }
    val totalQuestions = quiz.total.takeIf { it > 0 } ?: quiz.items.size

    Box(modifier = modifier.fillMaxSize()) {
        if (quiz.isFinished) {
            val resultsTitle = when {
                quiz.isPassed && quiz.isPractice -> if (copy.isFilipino) {
                    stringResource(R.string.results_title_practice_fil)
                } else {
                    stringResource(R.string.results_title_practice)
                }

                quiz.isPassed -> if (copy.isFilipino) {
                    arenaCompletionState(isPassed = true, isFilipino = true).message
                } else {
                    stringResource(R.string.results_title_pass)
                }

                else -> if (copy.isFilipino) {
                    arenaCompletionState(isPassed = false, isFilipino = true).message
                } else {
                    stringResource(R.string.results_title_retry)
                }
            }

            val scoreLine = if (copy.isFilipino) {
                stringResource(R.string.results_score_fil, quiz.correctCount, totalQuestions)
            } else {
                stringResource(R.string.results_score, quiz.correctCount, totalQuestions)
            }

            val rewardChips = if (quiz.isPassed && !quiz.isPractice && quiz.claimState == ClaimState.COMMITTED) {
                buildList {
                    if (quiz.earnedStars > 0) {
                        add(stringResource(R.string.results_reward_stars, quiz.earnedStars))
                    }
                    if (quiz.earnedTokens > 0) {
                        add(stringResource(R.string.results_reward_tokens, quiz.earnedTokens))
                    }
                }
            } else {
                emptyList()
            }

            val bodyNote = if (!quiz.isPassed) {
                if (copy.isFilipino) {
                    stringResource(R.string.results_retry_body_fil)
                } else {
                    stringResource(R.string.results_retry_body)
                }
            } else {
                null
            }

            val primaryButtonText = when {
                quiz.isPassed && quiz.isPractice -> stringResource(R.string.results_done)
                quiz.isPassed -> stringResource(R.string.results_claim)
                else -> copy.retry
            }
            val onPrimaryClick: () -> Unit = when {
                quiz.isPassed -> onExitQuiz
                else -> onRestartQuiz
            }
            val secondaryButtonText = if (quiz.isPassed && quiz.isPractice) {
                null
            } else {
                stringResource(R.string.results_back_to_arena)
            }
            val onSecondaryClick: (() -> Unit)? = if (secondaryButtonText != null) onExitQuiz else null

            PlayQuizResultsLayout(
                eyebrow = eyebrow,
                totalSegments = totalQuestions,
                title = resultsTitle,
                scoreLine = scoreLine,
                primaryButtonText = primaryButtonText,
                onPrimaryClick = onPrimaryClick,
                topTitle = if (copy.isFilipino) {
                    stringResource(R.string.quiz_complete_title_fil)
                } else {
                    stringResource(R.string.quiz_complete_title)
                },
                starBalance = starBalance,
                mascotRes = mascotRes,
                rewardChips = rewardChips,
                bodyNote = bodyNote,
                secondaryButtonText = secondaryButtonText,
                onSecondaryClick = onSecondaryClick,
                isSaving = quiz.isPassed && !quiz.isPractice && quiz.claimState == ClaimState.PENDING,
                savingText = stringResource(R.string.quiz_saving_stars),
                saveErrorText = if (quiz.isPassed && !quiz.isPractice && quiz.claimState == ClaimState.FAILED) {
                    stringResource(R.string.quiz_save_failed_body)
                } else {
                    null
                },
                retrySaveText = stringResource(R.string.quiz_save_failed_action),
                onRetrySave = onRetryClaim,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (currentItem != null) {
            val miloHeader: String
            val miloBody: String
            val miloTone: PlayQuizBubbleTone
            when {
                quiz.isAnswerSubmitted && quiz.isCorrect -> {
                    miloHeader = copy.correctHeader
                    miloBody = currentItem.explanation
                    miloTone = PlayQuizBubbleTone.Correct
                }

                quiz.isAnswerSubmitted -> {
                    miloHeader = copy.clueHeader
                    miloBody = currentItem.explanation
                    miloTone = PlayQuizBubbleTone.Wrong
                }

                quiz.isHintVisible -> {
                    miloHeader = copy.hint
                    miloBody = currentItem.hint.ifBlank { copy.hintFallback }
                    miloTone = PlayQuizBubbleTone.Hint
                }

                else -> {
                    miloHeader = if (copy.isFilipino) {
                        stringResource(R.string.quiz_milo_says_fil)
                    } else {
                        stringResource(R.string.quiz_milo_says)
                    }
                    miloBody = if (copy.isFilipino) {
                        stringResource(R.string.quiz_default_line_fil)
                    } else {
                        stringResource(R.string.quiz_default_line)
                    }
                    miloTone = PlayQuizBubbleTone.Neutral
                }
            }

            PlayQuizLayout(
                eyebrow = eyebrow,
                questionIndex = quiz.currentIndex,
                totalQuestions = totalQuestions,
                prompt = currentItem.prompt,
                options = attemptOptions.map { option ->
                    PlayQuizOption(
                        id = option.id,
                        text = option.text,
                        isCorrect = option.id in currentItem.correctOptionIds,
                    )
                },
                selectedOptionId = quiz.selectedOptionId,
                isSubmitted = quiz.isAnswerSubmitted,
                correctCount = quiz.correctCount,
                miloHeader = miloHeader,
                miloBody = miloBody,
                miloTone = miloTone,
                onSelectOption = onSelectOption,
                onCheckAnswer = onSubmitAnswer,
                onNextQuestion = onNextQuestion,
                onLeaveRequest = handleExitRequest,
                mascotRes = mascotRes,
                questionTitle = if (copy.isFilipino) {
                    stringResource(R.string.quiz_title_fil, quiz.currentIndex + 1, totalQuestions)
                } else {
                    null
                },
                scoreText = if (copy.isFilipino) {
                    stringResource(R.string.quiz_score_fil, quiz.correctCount)
                } else {
                    null
                },
                checkAnswerLabel = copy.checkAnswer,
                nextQuestionLabel = copy.nextQuestion,
                finishQuizLabel = copy.finishQuiz,
                correctTagLabel = if (copy.isFilipino) {
                    stringResource(R.string.quiz_option_correct_fil)
                } else {
                    null
                },
                wrongTagLabel = if (copy.isFilipino) {
                    stringResource(R.string.quiz_option_wrong_fil)
                } else {
                    null
                },
                listenLabel = copy.listen,
                onListen = {
                    val fullSpeechText = "${currentItem.prompt}. " + attemptOptions.mapIndexed { index, option ->
                        "${copy.optionSpeechPrefix} ${optionLabel(index)}: ${option.text}"
                    }.joinToString(". ") + "."
                    ttsPlayer.speak(
                        fullSpeechText,
                        copy.ttsLanguage,
                        onUnavailable = showVoiceUnavailable,
                    )
                },
                hintLabel = copy.hint,
                hideHintLabel = copy.hideHint,
                isHintVisible = quiz.isHintVisible,
                onToggleHint = if (!quiz.isAnswerSubmitted) onToggleHint else null,
                readExplanationLabel = copy.readExplanation,
                onReadExplanation = {
                    val prefix = if (quiz.isCorrect) copy.correctTtsPrefix else copy.clueTtsPrefix
                    ttsPlayer.speak(
                        prefix + currentItem.explanation,
                        copy.ttsLanguage,
                        onUnavailable = showVoiceUnavailable,
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
private fun MiloCelebrationDialog(
    stars: Int,
    tokens: Int,
    score: Int,
    total: Int,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        HeroCard(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(28.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(SunshineGold),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = stringResource(R.string.arena_trophy_description),
                        tint = PlayroomColors.KeepsakeHeading,
                        modifier = Modifier.size(42.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.arena_celebration_title),
                    style = PlayType.CardTitleL,
                    color = Ink,
                    modifier = Modifier.semantics { heading() },
                )

                Text(
                    text = stringResource(R.string.arena_celebration_body, score, total),
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (stars > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PlayroomColors.GoldChip)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.results_reward_stars, stars),
                                style = PlayType.Label,
                                color = PlayroomColors.KeepsakeHeading,
                            )
                        }
                    }
                    if (tokens > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PlayroomColors.GoldChip)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.results_reward_tokens, tokens),
                                style = PlayType.Label,
                                color = PlayroomColors.KeepsakeHeading,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                PlayPrimaryButton(
                    text = stringResource(R.string.results_back_to_arena),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun normalizeArenaSubjectId(raw: String): String = when (raw.lowercase().trim()) {
    "math", "mathematics", "number_fun" -> "mathematics"
    "sci", "science", "discovery" -> "science"
    "eng", "english", "story_time" -> "english"
    "gmrc", "values", "kindness" -> "gmrc"
    "fil", "filipino", "tagalog", "kwentuhan" -> "filipino"
    "makabansa", "araling_panlipunan", "araling-panlipunan", "ap", "bayan_at_kultura", "heritage-harbor" -> "makabansa"
    else -> raw.lowercase().trim()
}

@Composable
private fun arenaSubjectDisplayName(subjectId: String): String = when (normalizeArenaSubjectId(subjectId)) {
    "mathematics" -> stringResource(R.string.arena_subject_mathematics)
    "english" -> stringResource(R.string.arena_subject_english)
    "science" -> stringResource(R.string.arena_subject_science)
    "filipino" -> stringResource(R.string.arena_subject_filipino)
    "makabansa" -> stringResource(R.string.arena_subject_makabansa)
    "gmrc" -> stringResource(R.string.arena_subject_gmrc)
    else -> subjectId.replaceFirstChar { it.uppercase() }
}

@Preview(name = "Assessment Arena Hub (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun ArenaHubPreview() {
    val samplePacks = listOf(
        AssessmentPackMetadata(
            id = "eng_ph",
            subjectId = "english",
            curriculum = "ph",
            curriculumName = "Philippine DepEd",
            flagEmoji = "",
            title = "Grade 3 English: DepEd Curriculum",
            description = "Reading comprehension, parts of speech, sentence types, and vocabulary in context.",
            badgeKey = "eng_ph",
            questionCount = 10,
            passingCount = 8,
            file = "eng_ph.json",
        ),
        AssessmentPackMetadata(
            id = "eng_sg",
            subjectId = "english",
            curriculum = "sg",
            curriculumName = "Singapore MOE",
            flagEmoji = "",
            title = "Grade 3 English: Singapore MOE Synthesis",
            description = "Grammar cloze, sentence synthesis, contextual vocabulary and connectors.",
            badgeKey = "eng_sg",
            questionCount = 10,
            passingCount = 8,
            file = "eng_sg.json",
        ),
        AssessmentPackMetadata(
            id = "eng_us",
            subjectId = "english",
            curriculum = "us",
            curriculumName = "US Common Core",
            flagEmoji = "",
            title = "Grade 3 English: US Common Core ELA",
            description = "Textual evidence, main idea, figurative language, point of view and context clues.",
            badgeKey = "eng_us",
            questionCount = 10,
            passingCount = 8,
            file = "eng_us.json",
        ),
    )
    MaxinesWorldTheme {
        AssessmentArenaScreen(
            state = AssessmentArenaUiState(
                isLoading = false,
                selectedSubjectId = "english",
                packs = samplePacks,
                passedPackIds = setOf("eng_ph"),
                totalStarsEarned = 240,
            ),
            onBack = {},
            onSelectSubject = {},
            onSelectCurriculum = {},
            onStartQuiz = {},
            onSelectOption = {},
            onToggleHint = {},
            onSubmitAnswer = {},
            onNextQuestion = {},
            onRestartQuiz = {},
            onExitQuiz = {},
            onDismissCelebration = {},
            onRetryClaim = {},
            starBalance = 240,
        )
    }
}

@Preview(name = "Assessment Arena Question (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun ArenaQuestionPreview() {
    val item = AssessmentQuestionItem(
        sequence = 1,
        prompt = "Choose the correct verb form to complete the sentence. Read the sentence: \"Maxine and Milo ___ to the library yesterday.\"",
        options = listOf(
            AssessmentQuestionOption("a", "walk"),
            AssessmentQuestionOption("b", "walked"),
            AssessmentQuestionOption("c", "walks"),
            AssessmentQuestionOption("d", "walking"),
        ),
        correctOptionIds = listOf("b"),
        hint = "Look for the time word in the sentence. Did it happen already?",
        explanation = "'Yesterday' means it already happened, so we use the past tense: walked.",
    )
    MaxinesWorldTheme {
        AssessmentArenaScreen(
            state = AssessmentArenaUiState(
                isLoading = false,
                selectedSubjectId = "english",
                activeQuiz = ActiveAssessmentQuizState(
                    packId = "eng_ph",
                    items = List(10) { item },
                    currentIndex = 2,
                    selectedOptionId = "b",
                    correctCount = 2,
                    total = 10,
                ),
            ),
            onBack = {},
            onSelectSubject = {},
            onSelectCurriculum = {},
            onStartQuiz = {},
            onSelectOption = {},
            onToggleHint = {},
            onSubmitAnswer = {},
            onNextQuestion = {},
            onRestartQuiz = {},
            onExitQuiz = {},
            onDismissCelebration = {},
            onRetryClaim = {},
            starBalance = 240,
        )
    }
}

@Preview(name = "Assessment Arena Results (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun ArenaResultsPreview() {
    MaxinesWorldTheme {
        AssessmentArenaScreen(
            state = AssessmentArenaUiState(
                isLoading = false,
                selectedSubjectId = "english",
                activeQuiz = ActiveAssessmentQuizState(
                    packId = "eng_ph",
                    items = emptyList(),
                    correctCount = 9,
                    total = 10,
                    isFinished = true,
                    isPassed = true,
                    earnedStars = 10,
                    earnedTokens = 2,
                    claimState = ClaimState.COMMITTED,
                ),
            ),
            onBack = {},
            onSelectSubject = {},
            onSelectCurriculum = {},
            onStartQuiz = {},
            onSelectOption = {},
            onToggleHint = {},
            onSubmitAnswer = {},
            onNextQuestion = {},
            onRestartQuiz = {},
            onExitQuiz = {},
            onDismissCelebration = {},
            onRetryClaim = {},
            starBalance = 250,
        )
    }
}
