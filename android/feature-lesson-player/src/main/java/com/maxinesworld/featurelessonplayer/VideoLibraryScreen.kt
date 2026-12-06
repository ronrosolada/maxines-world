package com.maxinesworld.featurelessonplayer

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlayErrorCard
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlayProgressBar
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.HeritageGold
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.SuccessGreenText
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White
import com.maxinesworld.coremodel.MediaAssessment
import com.maxinesworld.coremodel.MediaAssessmentItem
import com.maxinesworld.coremodel.MediaAssessmentOption
import com.maxinesworld.coremodel.MediaAsset
import com.maxinesworld.featurerewards.BadgeRevealScreen
import com.maxinesworld.featurerewards.ChallengeProgress
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SubjectDisplayMeta(
    val key: String,
    val formal: String,
    val playful: String,
    val accent: Color,
    val pale: Color,
    val upNextInk: Color,
)

private fun subjectMetaFor(subjectId: String?): SubjectDisplayMeta {
    val normalized = subjectId?.trim()?.lowercase()
    val canonicalKey = when (normalized) {
        "mathematics", "math" -> "mathematics"
        "english" -> "english"
        "science" -> "science"
        "filipino" -> "filipino"
        "araling-panlipunan", "araling_panlipunan", "makabansa", "heritage-harbor" -> "makabansa"
        "gmrc" -> "gmrc"
        else -> "english"
    }
    val accent = PlayroomColors.SubjectAccent[canonicalKey] ?: VillageTeal
    val pale = PlayroomColors.SubjectPale[canonicalKey] ?: PlayroomColors.TealTint
    val upNextInk = if (canonicalKey == "english") PlayroomColors.EnglishInk else accent
    return when (canonicalKey) {
        "mathematics" -> SubjectDisplayMeta(canonicalKey, "Mathematics", "Number Fun", accent, pale, upNextInk)
        "science" -> SubjectDisplayMeta(canonicalKey, "Science", "Discovery", accent, pale, upNextInk)
        "filipino" -> SubjectDisplayMeta(canonicalKey, "Filipino", "Kwentuhan", accent, pale, upNextInk)
        "makabansa" -> SubjectDisplayMeta(canonicalKey, "Makabansa", "Bayan at Kultura", accent, pale, upNextInk)
        "gmrc" -> SubjectDisplayMeta(canonicalKey, "GMRC", "Kindness", accent, pale, upNextInk)
        else -> SubjectDisplayMeta("english", "English", "Story Time", accent, pale, upNextInk)
    }
}

/**
 * Strips curriculum prefixes like "English Q1 Ep5: " from lesson titles,
 * showing only the text after the first ":" (DESIGN.md §5.4).
 */
internal fun displayLessonTitle(rawTitle: String): String {
    val colonIndex = rawTitle.indexOf(':')
    if (colonIndex < 0) return rawTitle.trim()
    val after = rawTitle.substring(colonIndex + 1).trim()
    return after.ifEmpty { rawTitle.trim() }
}

@Composable
fun VideoLibraryScreen(
    onBack: () -> Unit,
    onOpenFieldGuide: (badgeId: String) -> Unit = {},
    @DrawableRes subjectArtRes: Int? = null,
    @DrawableRes mascotRes: Int? = null,
    starBalance: Int? = null,
    viewModel: VideoLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    VideoLibraryContent(
        state = state,
        subjectArtRes = subjectArtRes,
        mascotRes = mascotRes,
        starBalance = starBalance,
        onDownload = viewModel::download,
        onDownloadAll = viewModel::downloadAll,
        onPlay = viewModel::play,
        onStopPlaying = viewModel::stopPlaying,
        onVideoCompleted = viewModel::markVideoWatched,
        onOpenAssessment = viewModel::openAssessment,
        onSelectAssessmentOption = viewModel::selectAssessmentOption,
        onCheckAssessmentAnswer = viewModel::checkAssessmentAnswer,
        onNextAssessmentQuestion = viewModel::nextAssessmentQuestion,
        onCloseAssessment = viewModel::closeAssessment,
        onRestartAssessment = viewModel::restartAssessment,
        onRetryAssessmentClaim = viewModel::retryAssessmentClaim,
        onStickerRevealShown = viewModel::onStickerRevealShown,
        onOpenFieldGuide = onOpenFieldGuide,
        onRetry = viewModel::refresh,
        onBack = onBack,
    )
}

@Composable
internal fun VideoLibraryContent(
    state: VideoLibraryUiState,
    @DrawableRes subjectArtRes: Int?,
    @DrawableRes mascotRes: Int?,
    starBalance: Int?,
    onDownload: (String) -> Unit,
    onDownloadAll: () -> Unit,
    onPlay: (String) -> Unit,
    onStopPlaying: () -> Unit,
    onVideoCompleted: (String) -> Unit,
    onOpenAssessment: (String) -> Unit,
    onSelectAssessmentOption: (String) -> Unit,
    onCheckAssessmentAnswer: () -> Unit,
    onNextAssessmentQuestion: () -> Unit,
    onCloseAssessment: () -> Unit,
    onRestartAssessment: () -> Unit,
    onRetryAssessmentClaim: () -> Unit,
    onStickerRevealShown: (String) -> Unit,
    onOpenFieldGuide: (badgeId: String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    // G-A1: reveal queued stickers one at a time after the quiz closes.
    val reveal = state.pendingStickerReveals.firstOrNull()
    if (reveal != null && state.assessmentQuiz == null) {
        BadgeRevealScreen(
            badge = reveal,
            challengeProgress = ChallengeProgress(),
            onViewFieldGuide = {
                onStickerRevealShown(reveal.id)
                onOpenFieldGuide(reveal.id)
            },
            onReturnToVillage = { onStickerRevealShown(reveal.id) },
        )
        return
    }

    val subjectMeta = remember(state.filterSubjectId) { subjectMetaFor(state.filterSubjectId) }

    // §5.3 Memory check (full-screen PlayQuizLayout with 5 segments)
    val assessment = state.assessmentQuiz
    val assessmentAsset = assessment?.let { quiz ->
        state.allItems.firstOrNull { it.asset.mediaId == quiz.mediaId }?.asset
    }
    val currentAssessment = assessmentAsset?.assessment
    if (assessment != null && currentAssessment != null) {
        MemoryCheckQuizScreen(
            quiz = assessment,
            assessment = currentAssessment,
            subjectFormal = subjectMeta.formal,
            starBalance = starBalance,
            mascotRes = mascotRes,
            onSelectOption = onSelectAssessmentOption,
            onCheckAnswer = onCheckAssessmentAnswer,
            onNextQuestion = onNextAssessmentQuestion,
            onRestart = onRestartAssessment,
            onRetryClaim = onRetryAssessmentClaim,
            onClose = onCloseAssessment,
        )
        return
    }

    // §5.2 Video playing (full-screen over Playroom backdrop)
    val playing = state.allItems.firstOrNull { it.asset.mediaId == state.playingMediaId }
    if (playing?.localPath != null) {
        FullScreenLessonPlayer(
            title = displayLessonTitle(playing.asset.title),
            file = File(playing.localPath),
            onClose = onStopPlaying,
            onCompleted = { onVideoCompleted(playing.asset.mediaId) },
        )
        return
    }

    // §5.1 Subject lessons screen (mockup 2a)
    val combinedItems = remember(state.completedItems, state.upcomingItems) {
        state.completedItems + state.upcomingItems
    }
    val upNextItem = remember(state.upcomingItems, state.completedItems) {
        state.upcomingItems.firstOrNull { !it.isLocked } ?: state.completedItems.lastOrNull()
    }
    val quarterNumber = combinedItems.firstOrNull()?.asset?.quarter ?: 1
    val topBarTitle = if (state.filterSubjectId.isNullOrBlank()) {
        stringResource(R.string.lessons_title_default)
    } else {
        "${subjectMeta.formal} · ${subjectMeta.playful}"
    }
    val topBarEyebrow = if (combinedItems.isNotEmpty()) {
        stringResource(R.string.lessons_eyebrow, quarterNumber)
    } else {
        stringResource(R.string.lessons_eyebrow_all)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(playroomBackdropBrush())
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val isWide = maxWidth >= 1100.dp && fontScale < 1.3f
        val isCompact = maxWidth < 600.dp
        val isShort = maxHeight < 760.dp
        val horizontalPad = if (isCompact) 16.dp else 32.dp
        val topPad = if (isCompact) 16.dp else 24.dp
        val bottomPad = if (isCompact) 16.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPad, end = horizontalPad, top = topPad, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PlayTopBar(
                title = topBarTitle,
                eyebrow = topBarEyebrow,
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

            when {
                state.isLoading && state.allItems.isEmpty() -> {
                    PlayLoadingPanel(modifier = Modifier.fillMaxWidth())
                }

                state.error != null -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayErrorCard(
                            title = stringResource(R.string.state_error_title),
                            message = state.error.ifBlank { stringResource(R.string.state_error_video_list) },
                            onRetry = onRetry,
                            onBack = onBack,
                            modifier = Modifier.widthIn(max = 520.dp),
                        )
                    }
                }

                isWide -> {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        SubjectSummaryCard(
                            meta = subjectMeta,
                            subjectArtRes = subjectArtRes,
                            items = combinedItems,
                            completedCount = state.completedItems.size,
                            isDownloadingAll = state.isDownloadingAll,
                            downloadAllProgress = state.downloadAllProgress,
                            downloadAllCompleted = state.downloadAllCompletedCount,
                            downloadAllTotal = state.downloadAllTotalCount,
                            onDownloadAll = onDownloadAll,
                            fillHeight = true,
                            shortWindow = isShort,
                            modifier = Modifier
                                .width(330.dp)
                                .fillMaxHeight(),
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (upNextItem != null) {
                                UpNextHeroCard(
                                    item = upNextItem,
                                    meta = subjectMeta,
                                    subjectArtRes = subjectArtRes,
                                    compact = false,
                                    onPlay = { onPlay(upNextItem.asset.mediaId) },
                                    onDownload = { onDownload(upNextItem.asset.mediaId) },
                                )
                            }

                            AllLessonsCard(
                                items = combinedItems,
                                quarter = quarterNumber,
                                upNextMediaId = upNextItem?.asset?.mediaId,
                                watchedMediaIds = state.watchedMediaIds,
                                meta = subjectMeta,
                                onPlay = onPlay,
                                onDownload = onDownload,
                                onOpenAssessment = onOpenAssessment,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }

                else -> {
                    // §9 Medium / Narrow / fontScale >= 1.3 stacked fallback.
                    // T12 (L12/F31): Up Next leads so a lesson is above the fold;
                    // the summary follows, compact and collapsible. Keys unchanged.
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (upNextItem != null) {
                            item(key = "up-next") {
                                UpNextHeroCard(
                                    item = upNextItem,
                                    meta = subjectMeta,
                                    subjectArtRes = subjectArtRes,
                                    compact = isCompact,
                                    onPlay = { onPlay(upNextItem.asset.mediaId) },
                                    onDownload = { onDownload(upNextItem.asset.mediaId) },
                                )
                            }
                        }

                        item(key = "summary") {
                            SubjectSummaryCard(
                                meta = subjectMeta,
                                subjectArtRes = subjectArtRes,
                                items = combinedItems,
                                completedCount = state.completedItems.size,
                                isDownloadingAll = state.isDownloadingAll,
                                downloadAllProgress = state.downloadAllProgress,
                                downloadAllCompleted = state.downloadAllCompletedCount,
                                downloadAllTotal = state.downloadAllTotalCount,
                                onDownloadAll = onDownloadAll,
                                fillHeight = false,
                                collapsible = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        item(key = "all-lessons-stacked") {
                            WhiteCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
                            ) {
                                AllLessonsHeader(
                                    quarter = quarterNumber,
                                    totalCount = combinedItems.size,
                                )
                                Spacer(Modifier.height(6.dp))
                                combinedItems.forEachIndexed { index, item ->
                                    LessonRowItem(
                                        item = item,
                                        isUpNext = item.asset.mediaId == upNextItem?.asset?.mediaId && !item.isPassed,
                                        isWatched = item.asset.mediaId in state.watchedMediaIds,
                                        meta = subjectMeta,
                                        onPlay = { onPlay(item.asset.mediaId) },
                                        onDownload = { onDownload(item.asset.mediaId) },
                                        onOpenAssessment = { onOpenAssessment(item.asset.mediaId) },
                                    )
                                    if (index < combinedItems.lastIndex) {
                                        HorizontalDivider(color = PlayroomColors.Divider, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Test tag on the summary card's subject art container (large art or 64 dp emblem). */
internal const val SUMMARY_ART_TAG = "lessons-summary-art"

/** T14 test tags: the Up Next card, its stage, its two slots, and each list row. */
internal const val UP_NEXT_CARD_TAG = "lessons-up-next-card"
internal const val UP_NEXT_THUMB_TAG = "lessons-up-next-thumb"
internal const val UP_NEXT_PRIMARY_TAG = "lessons-up-next-primary"
internal const val UP_NEXT_SECONDARY_TAG = "lessons-up-next-secondary"
internal fun lessonRowTag(mediaId: String) = "lessons-row-$mediaId"

@Composable
private fun SubjectSummaryCard(
    meta: SubjectDisplayMeta,
    @DrawableRes subjectArtRes: Int?,
    items: List<VideoLibraryItemUi>,
    completedCount: Int,
    isDownloadingAll: Boolean,
    downloadAllProgress: Float,
    downloadAllCompleted: Int,
    downloadAllTotal: Int,
    onDownloadAll: () -> Unit,
    fillHeight: Boolean,
    modifier: Modifier = Modifier,
    collapsible: Boolean = false,
    shortWindow: Boolean = false,
) {
    // Stacked view: compact header, progress, then a toggle for the rest.
    // Split pane: same compact header, everything shown.
    var expanded by rememberSaveable { mutableStateOf(false) }
    val showDetails = !collapsible || expanded
    val totalCount = items.size
    val savedCount = items.count { it.localPath != null }
    val unDownloadedCount = (totalCount - savedCount).coerceAtLeast(0)
    val progress = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
    val percent = (progress * 100f).roundToInt()

    val sampleAssessment = items.firstNotNullOfOrNull { it.asset.assessment }
    val tipQuestionCount = sampleAssessment?.questionCount ?: 5
    val tipPassCount = sampleAssessment?.passingCorrectCount ?: 4

    HeroCard(
        modifier = modifier,
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(
            modifier = if (fillHeight) {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            },
            verticalArrangement = Arrangement.spacedBy(if (fillHeight && shortWindow) 10.dp else 12.dp),
        ) {
            // T13 (L24/V4): the split pane (the only fillHeight caller) shows the
            // 64 dp emblem header too, so the Up Next thumbnail owns the
            // illustration and the memory-check tip fits at 725 dp.
            if (collapsible || fillHeight) {
                SubjectSummaryCompactHeader(meta = meta, subjectArtRes = subjectArtRes)
            } else {
                Box(
                    modifier = Modifier
                        .testTag(SUMMARY_ART_TAG)
                        .fillMaxWidth()
                        .height(136.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(meta.pale),
                    contentAlignment = Alignment.Center,
                ) {
                    if (subjectArtRes != null) {
                        Image(
                            painter = painterResource(subjectArtRes),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(124.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = meta.accent,
                            modifier = Modifier.size(72.dp),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = meta.formal,
                        style = PlayType.CardTitleL.copy(fontSize = 28.sp, lineHeight = 34.sp),
                        color = Ink,
                    )
                    Text(
                        text = meta.playful,
                        style = PlayType.Body,
                        color = PlayroomColors.Muted,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.lessons_done, completedCount, totalCount),
                        style = PlayType.Label,
                        color = Ink,
                    )
                    Text(
                        text = "$percent%",
                        style = PlayType.LabelS,
                        color = meta.accent,
                    )
                }
                PlayProgressBar(
                    progress = progress,
                    accent = meta.accent,
                    height = 10.dp,
                )
            }

            if (showDetails) {
                HorizontalDivider(color = PlayroomColors.Divider, thickness = 1.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(
                        background = PlayroomColors.SuccessTint,
                        tint = SuccessGreenText,
                        icon = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        size = 40.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.lessons_offline_count, savedCount, totalCount),
                            style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = Ink,
                        )
                        Text(
                            text = stringResource(R.string.lessons_offline_hint),
                            style = PlayType.BodyS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = PlayroomColors.Muted,
                        )
                    }
                }

                if (isDownloadingAll || unDownloadedCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaySecondaryButton(
                            text = if (isDownloadingAll) {
                                stringResource(R.string.lessons_saving, downloadAllCompleted, downloadAllTotal)
                            } else {
                                stringResource(R.string.lessons_save_all, unDownloadedCount)
                            },
                            onClick = onDownloadAll,
                            enabled = !isDownloadingAll,
                            leading = {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = if (isDownloadingAll) PlayroomColors.Muted else VillageTeal,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(20.dp),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (isDownloadingAll) {
                            PlayProgressBar(
                                progress = downloadAllProgress,
                                accent = VillageTeal,
                                height = 6.dp,
                            )
                        }
                    }
                }

                if (fillHeight) {
                    Spacer(Modifier.weight(1f, fill = true))
                }

                CreamCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayGoldStarGlyph(modifier = Modifier.size(26.dp))
                        val tipBold = stringResource(R.string.lessons_tip_bold)
                        val tipBody = stringResource(R.string.lessons_tip_body, tipQuestionCount, tipPassCount)
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Ink, fontWeight = FontWeight.Bold)) {
                                    append(tipBold)
                                }
                                withStyle(SpanStyle(color = PlayroomColors.Muted, fontWeight = FontWeight.Normal)) {
                                    append(tipBody)
                                }
                            },
                            style = PlayType.BodyS,
                        )
                    }
                }
            }

            if (collapsible) {
                SummaryExpandToggle(expanded = expanded, onToggle = { expanded = !expanded })
            }
        }
    }
}

/** T12: 64 dp emblem + title for the collapsible stacked summary. */
@Composable
private fun SubjectSummaryCompactHeader(
    meta: SubjectDisplayMeta,
    @DrawableRes subjectArtRes: Int?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .testTag(SUMMARY_ART_TAG)
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(meta.pale),
            contentAlignment = Alignment.Center,
        ) {
            if (subjectArtRes != null) {
                Image(
                    painter = painterResource(subjectArtRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(56.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    tint = meta.accent,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = meta.formal,
                style = PlayType.CardTitle,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta.playful,
                style = PlayType.BodyS,
                color = PlayroomColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SummaryExpandToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onToggle),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(if (expanded) R.string.lessons_summary_less else R.string.lessons_summary_more),
            style = PlayType.Label,
            color = VillageTeal,
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = VillageTeal,
            modifier = Modifier
                .padding(start = 4.dp)
                .size(24.dp),
        )
    }
}

@Composable
private fun UpNextHeroCard(
    item: VideoLibraryItemUi,
    meta: SubjectDisplayMeta,
    @DrawableRes subjectArtRes: Int?,
    compact: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
) {
    val shortWindow = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 760
    val cleanTitle = displayLessonTitle(item.asset.title)
    val playDescription = stringResource(R.string.lessons_play_description, cleanTitle)
    val thumbGradient = remember(meta.pale, meta.accent) {
        Brush.linearGradient(
            listOf(meta.pale, lerp(meta.pale, meta.accent, 0.15f)),
        )
    }

    HeroCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(UP_NEXT_CARD_TAG),
        contentPadding = PaddingValues(if (shortWindow) 16.dp else 20.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val innerGutter = 22.dp
            val minThumbWidth = 240.dp
            val maxThumbWidth = if (shortWindow) 240.dp else 330.dp
            val minDetailsWidth = 340.dp
            val preferredDetailsWidth = 360.dp * fontScale
            val useStacked = compact || maxWidth < (minThumbWidth + innerGutter + minDetailsWidth)

            if (useStacked) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    UpNextThumbnail(
                        gradient = thumbGradient,
                        subjectArtRes = subjectArtRes,
                        accent = meta.accent,
                        durationLabel = formatDuration(item.asset.durationSeconds),
                        contentDescription = playDescription,
                        enabled = !item.isLocked && !item.isDownloading,
                        onClick = { if (item.localPath != null) onPlay() else onDownload() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .testTag(UP_NEXT_THUMB_TAG),
                    )
                    UpNextDetails(
                        item = item,
                        cleanTitle = cleanTitle,
                        onPlay = onPlay,
                        onDownload = onDownload,
                    )
                }
            } else {
                val thumbWidth = (maxWidth - innerGutter - preferredDetailsWidth)
                    .coerceIn(minThumbWidth, maxThumbWidth)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(innerGutter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UpNextThumbnail(
                        gradient = thumbGradient,
                        subjectArtRes = subjectArtRes,
                        accent = meta.accent,
                        durationLabel = formatDuration(item.asset.durationSeconds),
                        contentDescription = playDescription,
                        enabled = !item.isLocked && !item.isDownloading,
                        onClick = { if (item.localPath != null) onPlay() else onDownload() },
                        modifier = Modifier
                            .width(thumbWidth)
                            .aspectRatio(16f / 9f)
                            .testTag(UP_NEXT_THUMB_TAG),
                    )
                    UpNextDetails(
                        item = item,
                        cleanTitle = cleanTitle,
                        onPlay = onPlay,
                        onDownload = onDownload,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpNextThumbnail(
    gradient: Brush,
    @DrawableRes subjectArtRes: Int?,
    accent: Color,
    durationLabel: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(gradient)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    ) {
        if (subjectArtRes != null) {
            Image(
                painter = painterResource(subjectArtRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(130.dp)
                    .alpha(0.9f),
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                contentDescription = null,
                tint = accent.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(68.dp)
                .bottomLip(34.dp, 5.dp, PlayroomColors.TealPressed)
                .clip(CircleShape)
                .background(VillageTeal),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = White,
                modifier = Modifier.size(34.dp),
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Ink.copy(alpha = 0.85f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                text = durationLabel,
                style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = White,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpNextDetails(
    item: VideoLibraryItemUi,
    cleanTitle: String,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val questionCount = item.asset.assessment?.questionCount
    val downloadIsPrimary = item.localPath == null && !item.isLocked && !item.isDownloading
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.lessons_up_next, item.asset.episodeNumber),
            style = PlayType.Eyebrow,
            color = VillageTeal,
        )
        Text(
            text = cleanTitle,
            style = PlayType.CardTitleL,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (questionCount != null) {
                stringResource(R.string.lessons_up_next_body, questionCount)
            } else {
                stringResource(R.string.lessons_up_next_body_no_quiz)
            },
            style = PlayType.Body,
            color = PlayroomColors.Muted,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayPrimaryButton(
                text = if (downloadIsPrimary) stringResource(R.string.lessons_download_to_watch)
                    else stringResource(R.string.lessons_watch),
                onClick = { if (item.localPath != null) onPlay() else onDownload() },
                enabled = !item.isLocked && !item.isDownloading && (item.localPath != null || downloadIsPrimary),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .testTag(UP_NEXT_PRIMARY_TAG),
            )
            when {
                item.localPath != null -> {
                    Row(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = SuccessGreenText,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.lessons_saved_offline),
                            style = PlayType.LabelS,
                            color = SuccessGreenText,
                        )
                    }
                }

                item.isDownloading -> {
                    Row(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = VillageTeal,
                            trackColor = PlayroomColors.Track,
                        )
                        Text(
                            text = stringResource(R.string.lessons_downloading),
                            style = PlayType.LabelS,
                            color = VillageTeal,
                        )
                    }
                }

                downloadIsPrimary -> {
                    PlaySecondaryButton(
                        text = stringResource(R.string.lessons_watch_after_download),
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.align(Alignment.CenterVertically).testTag(UP_NEXT_SECONDARY_TAG),
                    )
                }

                else -> {
                    PlaySecondaryButton(
                        text = stringResource(R.string.lessons_download),
                        onClick = onDownload,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag(UP_NEXT_SECONDARY_TAG),
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = VillageTeal,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(20.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AllLessonsCard(
    items: List<VideoLibraryItemUi>,
    quarter: Int,
    upNextMediaId: String?,
    watchedMediaIds: Set<String>,
    meta: SubjectDisplayMeta,
    onPlay: (String) -> Unit,
    onDownload: (String) -> Unit,
    onOpenAssessment: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    WhiteCard(
        modifier = modifier,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
    ) {
        AllLessonsHeader(quarter = quarter, totalCount = items.size)
        Spacer(Modifier.height(6.dp))
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lessons_empty_title),
                        style = PlayType.CardTitleS,
                        color = Ink,
                    )
                    Text(
                        text = stringResource(R.string.lessons_empty_body),
                        style = PlayType.Body,
                        color = PlayroomColors.Muted,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                itemsIndexed(items, key = { _, item -> item.asset.mediaId }) { index, item ->
                    LessonRowItem(
                        item = item,
                        isUpNext = item.asset.mediaId == upNextMediaId && !item.isPassed,
                        isWatched = item.asset.mediaId in watchedMediaIds,
                        meta = meta,
                        onPlay = { onPlay(item.asset.mediaId) },
                        onDownload = { onDownload(item.asset.mediaId) },
                        onOpenAssessment = { onOpenAssessment(item.asset.mediaId) },
                    )
                    if (index < items.lastIndex) {
                        HorizontalDivider(color = PlayroomColors.Divider, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AllLessonsHeader(
    quarter: Int,
    totalCount: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.lessons_all),
            style = PlayType.CardTitle,
            color = Ink,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.lessons_quarter_count, quarter, totalCount),
            style = PlayType.LabelS,
            color = PlayroomColors.Muted,
        )
    }
}

@Composable
private fun LessonRowItem(
    item: VideoLibraryItemUi,
    isUpNext: Boolean,
    isWatched: Boolean,
    meta: SubjectDisplayMeta,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onOpenAssessment: () -> Unit,
) {
    val cleanTitle = displayLessonTitle(item.asset.title)
    val minutes = maxOf(1, (item.asset.durationSeconds + 30) / 60)
    val isWatchedOpen = !item.isPassed && isWatched && item.localPath != null && item.asset.assessment != null
    val hasDownloadError = !item.isDownloading && item.error != null && item.localPath == null

    val rowBackground = if (isUpNext && !item.isDownloading && !hasDownloadError) {
        meta.pale
    } else {
        Color.Transparent
    }
    val rowClickable = !item.isLocked && !item.isDownloading && !hasDownloadError
    val onRowClick: () -> Unit = {
        when {
            isWatchedOpen -> onOpenAssessment()
            item.localPath != null -> onPlay()
            else -> onDownload()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(lessonRowTag(item.asset.mediaId))
            .clip(RoundedCornerShape(14.dp))
            .background(rowBackground)
            .then(
                if (rowClickable) {
                    Modifier.clickable(role = Role.Button, onClick = onRowClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Leading 34 dp status circle
        when {
            item.isDownloading -> {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = VillageTeal,
                        trackColor = PlayroomColors.Track,
                    )
                }
            }

            hasDownloadError -> {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PlayroomColors.ReviewTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "!",
                        style = PlayType.Label,
                        color = ReviewText,
                    )
                }
            }

            item.isPassed || isWatchedOpen -> {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PlayroomColors.SuccessTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.lessons_completed_description),
                        tint = SuccessGreenText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            item.isLocked -> {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PlayroomColors.StickerLockedStart),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.lessons_locked_description),
                        tint = PlayroomColors.StickerLockedText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            isUpNext -> {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(meta.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(White)
                        .border(2.dp, meta.accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = meta.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Title + second line
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = cleanTitle,
                style = PlayType.Label,
                color = if (item.isLocked) PlayroomColors.Muted else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    item.isDownloading -> stringResource(R.string.lessons_row_saving)
                    hasDownloadError -> stringResource(R.string.lessons_row_download_error)
                    else -> stringResource(R.string.lessons_row_meta, item.asset.episodeNumber, minutes)
                },
                style = PlayType.BodyS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = if (hasDownloadError) ReviewText else PlayroomColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Trailing status / action
        when {
            item.isDownloading -> {
                Text(
                    text = stringResource(R.string.lessons_downloading),
                    style = PlayType.LabelS,
                    color = VillageTeal,
                )
            }

            hasDownloadError -> {
                PlaySecondaryButton(
                    text = stringResource(R.string.lessons_row_try_again),
                    onClick = onDownload,
                )
            }

            item.isPassed -> {
                Text(
                    text = stringResource(R.string.lessons_row_passed),
                    style = PlayType.LabelS,
                    color = SuccessGreenText,
                )
            }

            isWatchedOpen -> {
                Text(
                    text = stringResource(R.string.lessons_row_open),
                    style = PlayType.LabelS,
                    color = PlayroomColors.Muted,
                )
            }

            item.isLocked -> {
                val prevEpisode = item.asset.episodeNumber - 1
                Text(
                    text = if (prevEpisode >= 1) {
                        stringResource(R.string.lessons_row_locked, prevEpisode)
                    } else {
                        stringResource(R.string.lessons_row_locked_fallback)
                    },
                    style = PlayType.LabelS,
                    color = PlayroomColors.StickerLockedText,
                )
            }

            isUpNext -> {
                Text(
                    text = stringResource(R.string.lessons_row_next),
                    style = PlayType.LabelS,
                    color = meta.upNextInk,
                )
            }

            else -> {
                Text(
                    text = formatDuration(item.asset.durationSeconds),
                    style = PlayType.LabelS,
                    color = PlayroomColors.Muted,
                )
            }
        }
    }
}

@Composable
private fun FullScreenLessonPlayer(
    title: String,
    file: File,
    onClose: () -> Unit,
    onCompleted: () -> Unit,
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(playroomBackdropBrush())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val closeDesc = stringResource(R.string.lessons_close_player)
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Cream)
                        .clickable(role = Role.Button, onClick = onClose)
                        .semantics { contentDescription = closeDesc },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Ink.copy(alpha = 0.4f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = title,
                        style = PlayType.CardTitle,
                        color = White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Ink),
                contentAlignment = Alignment.Center,
            ) {
                OfflineVideoPlayer(
                    file = file,
                    onCompleted = onCompleted,
                )
            }
        }
    }
}

@Composable
private fun MemoryCheckQuizScreen(
    quiz: MediaAssessmentQuizState,
    assessment: MediaAssessment,
    subjectFormal: String,
    starBalance: Int?,
    @DrawableRes mascotRes: Int?,
    onSelectOption: (String) -> Unit,
    onCheckAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onRestart: () -> Unit,
    onRetryClaim: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val ttsPlayer = remember { LessonTtsPlayer(context) }
    val soundPlayer = remember { ArenaSoundEffectPlayer(context) }
    val haptic = LocalHapticFeedback.current
    val animationsDisabled = LocalAnimationsDisabled.current

    DisposableEffect(Unit) {
        onDispose {
            ttsPlayer.shutdown()
            soundPlayer.close()
        }
    }

    val totalQuestions = quiz.itemOrder.size.takeIf { it > 0 } ?: assessment.items.size
    val currentItem = currentQuizItem(quiz, assessment)
    val isCurrentCorrect = currentItem != null && quiz.selectedOptionId in currentItem.correctOptionIds

    LaunchedEffect(quiz.questionIndex) { ttsPlayer.stop() }
    LaunchedEffect(quiz.questionIndex, quiz.submitted) {
        arenaAnswerSound(quiz.submitted, isCurrentCorrect)?.let { effect ->
            if (!animationsDisabled) {
                soundPlayer.play(effect)
                haptic.performHapticFeedback(
                    if (effect == ArenaSoundEffect.CORRECT) HapticFeedbackType.LongPress
                    else HapticFeedbackType.TextHandleMove,
                )
            }
        }
    }
    LaunchedEffect(quiz.finished, quiz.isPassed, quiz.claimState) {
        if (quiz.finished && quiz.isPassed && quiz.claimState == ClaimState.COMMITTED && !animationsDisabled) {
            soundPlayer.play(ArenaSoundEffect.CELEBRATION)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    var showLeaveDialog by remember { mutableStateOf(false) }
    val requestLeave = {
        if (!quiz.finished && (quiz.questionIndex > 0 || quiz.selectedOptionId != null || quiz.submitted)) {
            showLeaveDialog = true
        } else {
            onClose()
        }
    }
    BackHandler(onBack = requestLeave)

    if (showLeaveDialog) {
        PlayLeaveQuizDialog(
            onStay = { showLeaveDialog = false },
            onLeave = {
                showLeaveDialog = false
                onClose()
            },
        )
    }

    val eyebrow = stringResource(R.string.quiz_memory_eyebrow, subjectFormal.uppercase())

    if (quiz.finished) {
        val passed = quiz.isPassed
        val title = when {
            passed && quiz.isReplay -> stringResource(R.string.memory_results_replay)
            passed -> stringResource(R.string.memory_results_pass)
            else -> stringResource(R.string.memory_results_fail)
        }
        val rewardChips = if (passed && !quiz.isReplay && quiz.claimState == ClaimState.COMMITTED && quiz.rewardGranted) {
            listOf(stringResource(R.string.results_reward_stars, 5))
        } else {
            emptyList()
        }
        val bodyNote = when {
            passed && !quiz.isReplay && quiz.claimState == ClaimState.COMMITTED && quiz.rewardGranted ->
                stringResource(R.string.memory_results_stars_earned)
            !passed -> stringResource(R.string.results_retry_body)
            else -> null
        }

        PlayQuizResultsLayout(
            eyebrow = eyebrow,
            totalSegments = totalQuestions,
            title = title,
            scoreLine = stringResource(R.string.results_score, quiz.correctCount, totalQuestions),
            primaryButtonText = if (passed) stringResource(R.string.results_done) else stringResource(R.string.results_try_again),
            onPrimaryClick = if (passed) onClose else onRestart,
            secondaryButtonText = if (passed) stringResource(R.string.results_try_again) else stringResource(R.string.results_done),
            onSecondaryClick = if (passed) onRestart else onClose,
            starBalance = starBalance,
            mascotRes = mascotRes,
            rewardChips = rewardChips,
            bodyNote = bodyNote,
            isSaving = passed && !quiz.isReplay && quiz.claimState == ClaimState.PENDING,
            saveErrorText = quiz.error,
            onRetrySave = if (quiz.error != null) onRetryClaim else null,
        )
    } else if (currentItem != null) {
        val ordered = orderedOptions(
            options = currentItem.options,
            order = quiz.optionOrder[currentItem.itemId],
            id = { it.id },
        )
        val quizOptions = ordered.map { option ->
            PlayQuizOption(
                id = option.id,
                text = option.text,
                isCorrect = option.id in currentItem.correctOptionIds,
            )
        }
        val (miloHeader, miloBody, miloTone) = when {
            quiz.submitted && isCurrentCorrect -> Triple(
                stringResource(R.string.quiz_correct_header),
                currentItem.explanation,
                PlayQuizBubbleTone.Correct,
            )
            quiz.submitted -> Triple(
                stringResource(R.string.quiz_clue_header),
                currentItem.explanation,
                PlayQuizBubbleTone.Wrong,
            )
            else -> Triple(
                stringResource(R.string.quiz_milo_says),
                stringResource(R.string.memory_default_line),
                PlayQuizBubbleTone.Neutral,
            )
        }

        PlayQuizLayout(
            eyebrow = eyebrow,
            questionIndex = quiz.questionIndex,
            totalQuestions = totalQuestions,
            prompt = currentItem.prompt,
            options = quizOptions,
            selectedOptionId = quiz.selectedOptionId,
            isSubmitted = quiz.submitted,
            correctCount = quiz.correctCount,
            miloHeader = miloHeader,
            miloBody = miloBody,
            miloTone = miloTone,
            onSelectOption = onSelectOption,
            onCheckAnswer = onCheckAnswer,
            onNextQuestion = onNextQuestion,
            onLeaveRequest = requestLeave,
            mascotRes = mascotRes,
            onListen = { ttsPlayer.speak(currentItem.prompt) },
            onReadExplanation = { ttsPlayer.speak(currentItem.explanation) },
        )
    }
}

@Composable
private fun PlayGoldStarGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outer = size.minDimension * 0.45f
        val inner = outer * 0.44f
        val path = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians(-90.0 + i * 36.0)
            val r = if (i % 2 == 0) outer else inner
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = SunshineGold)
        drawPath(
            path = path,
            color = HeritageGold,
            style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round),
        )
    }
}

private fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%d:%02d".format(mins, secs)
}

@Preview(name = "Subject Lessons - English (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun VideoLibraryScreenPreview() {
    val sampleAssessment = MediaAssessment(
        questionCount = 5,
        passingCorrectCount = 4,
        items = listOf(
            MediaAssessmentItem(
                itemId = "q1",
                sequence = 1,
                prompt = "What did Maxine write in her diary?",
                options = listOf(
                    MediaAssessmentOption("a", "A story about her day"),
                    MediaAssessmentOption("b", "A shopping list"),
                ),
                correctOptionIds = listOf("a"),
                explanation = "A diary records events and feelings from your day.",
            ),
        ),
    )
    fun item(ep: Int, title: String, secs: Int, passed: Boolean = false, locked: Boolean = false, saved: Boolean = true) =
        VideoLibraryItemUi(
            asset = MediaAsset(
                mediaId = "eng-ep-$ep",
                title = "English Q1 Ep$ep: $title",
                file = "ep$ep.mp4",
                sha256 = "",
                sizeBytes = 10_000_000L,
                durationSeconds = secs,
                width = 1280,
                height = 720,
                subjectId = "english",
                quarter = 1,
                episodeNumber = ep,
                assessment = sampleAssessment,
            ),
            localPath = if (saved) "/tmp/ep$ep.mp4" else null,
            isPassed = passed,
            isLocked = locked,
        )

    val previewState = VideoLibraryUiState(
        isLoading = false,
        filterSubjectId = "english",
        completedItems = listOf(
            item(1, "Picture Talk", 360, passed = true),
            item(2, "Noting Details", 480, passed = true),
            item(3, "Character and Ending", 420, passed = true),
        ),
        upcomingItems = listOf(
            item(4, "Closer Look at Endings", 360, passed = false),
            item(5, "Lesson in a Diary", 465, passed = false),
            item(6, "Writing Your Own Simple Diary", 540, locked = true, saved = false),
        ),
        watchedMediaIds = setOf("eng-ep-4"),
    )

    MaxinesWorldTheme {
        VideoLibraryContent(
            state = previewState,
            subjectArtRes = null,
            mascotRes = null,
            starBalance = 240,
            onDownload = {},
            onDownloadAll = {},
            onPlay = {},
            onStopPlaying = {},
            onVideoCompleted = {},
            onOpenAssessment = {},
            onSelectAssessmentOption = {},
            onCheckAssessmentAnswer = {},
            onNextAssessmentQuestion = {},
            onCloseAssessment = {},
            onRestartAssessment = {},
            onRetryAssessmentClaim = {},
            onStickerRevealShown = {},
            onOpenFieldGuide = {},
            onRetry = {},
            onBack = {},
        )
    }
}
