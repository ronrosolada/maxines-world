package com.maxinesworld.featurechildhome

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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.maxinesworld.coredesignsystem.components.PlayProgressBar
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt


// ─── Wide 1a Subject Grid (6 columns, one row, DESIGN.md §4.2) ──────

@Composable
internal fun WideSubjectGrid(
    subjects: List<SubjectCardUi>,
    openingSubjectId: String?,
    firstFocusId: String?,
    firstFocusRequester: FocusRequester,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PlayroomHomeTestTags.SubjectGrid),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        subjects.forEach { subject ->
            WideSubjectCard(
                subject = subject,
                opening = subject.id == openingSubjectId,
                firstFocus = subject.id == firstFocusId,
                firstFocusRequester = firstFocusRequester,
                onClick = { onSubjectClick(subject.id) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WideSubjectCard(
    subject: SubjectCardUi,
    opening: Boolean,
    firstFocus: Boolean,
    firstFocusRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = subjectAccent(subject.id)
    val pale = subjectPale(subject.id)
    val isLocked = subject.availability == SubjectAvailability.Locked
    val enabled = subject.isAvailable && !opening
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    var focused by remember { mutableStateOf(false) }
    val reduceMotion = LocalAnimationsDisabled.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(100),
        label = "wideSubjectScale",
    )
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    val completedVideos = subject.completedVideos
    val totalVideos = subject.totalVideos
    val videoProgress = if (completedVideos != null && totalVideos != null) {
        completedVideos.coerceIn(0, totalVideos.coerceAtLeast(0)) to totalVideos.coerceAtLeast(0)
    } else {
        null
    }
    val progressFraction = videoProgress?.let { (completed, total) ->
        if (total > 0) completed.toFloat() / total.toFloat() else 0f
    } ?: (subject.progressPercent?.coerceIn(0, 100)?.div(100f) ?: 0f)

    // Keep exact stateDescription for accessibility and contract tests
    val stateLabel = when {
        videoProgress == null -> stringResource(R.string.home_progress_unavailable)
        videoProgress.second == 0 -> stringResource(R.string.home_no_videos)
        videoProgress.first >= videoProgress.second -> stringResource(
            R.string.home_video_progress_complete,
            videoProgress.first,
            videoProgress.second,
        )
        videoProgress.first == 0 -> stringResource(
            R.string.home_video_progress_not_started,
            videoProgress.first,
            videoProgress.second,
        )
        else -> stringResource(
            R.string.home_video_progress,
            videoProgress.first,
            videoProgress.second,
        )
    }
    // Compact visual label in the 6-column card: "72%", "Not started", "Complete"
    val compactProgressText = when {
        videoProgress != null && videoProgress.second > 0 && videoProgress.first >= videoProgress.second ->
            stringResource(R.string.home_complete)
        videoProgress != null && videoProgress.first == 0 ->
            stringResource(R.string.home_not_started)
        progressFraction <= 0f ->
            stringResource(R.string.home_not_started)
        progressFraction >= 1f ->
            stringResource(R.string.home_complete)
        else -> "${(progressFraction * 100).roundToInt()}%"
    }
    val spoken = buildString {
        append(subject.formalName).append(", ").append(subject.playfulName)
        if (isLocked) {
            append(". ").append(stringResource(R.string.home_locked)).append(".")
            subject.lockReason?.let { append(" ").append(it).append(".") }
        }
    }

    val shape = RoundedCornerShape(20.dp)
    val showOutline = opening || focused

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 6.dp,
                shape = shape,
                ambientColor = Color(0x245C2E00),
                spotColor = Color(0x245C2E00),
            )
            .clip(shape)
            .background(White)
            .then(if (showOutline) Modifier.border(3.dp, accent, shape) else Modifier)
            .testTag(PlayroomHomeTestTags.subject(subject.id))
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                role = Role.Button
                if (!enabled) disabled()
                stateDescription = stateLabel
            }
            .focusable(enabled = enabled, interactionSource = interaction)
            .then(if (firstFocus) Modifier.focusRequester(firstFocusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${subject.formalName}",
                onClick = onClick,
            )
            .then(
                // V11: a 2 dp subject-coloured base once the child has started.
                if (progressFraction > 0f && !isLocked) {
                    Modifier.drawWithContent {
                        drawContent()
                        val stroke = 2.dp.toPx()
                        drawRect(
                            color = accent,
                            topLeft = Offset(0f, size.height - stroke),
                            size = androidx.compose.ui.geometry.Size(size.width, stroke),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Illustration tile: 56 dp tall (L08: was 86 dp; the six-card row must
        // clear the taskbar at 720 dp height), corner 14 dp, pale fill
        // (locked -> #F3EFE2 + greyscale + lock circle)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (isLocked) PlayroomColors.StickerLockedStart else pale),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(subject.illustrationRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (isLocked) grayscaleFilter else null,
                modifier = Modifier
                    .size(50.dp)
                    .alpha(if (isLocked) 0.45f else 1f),
            )
            if (isLocked) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = PlayroomColors.StickerLockedText,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        // Formal + playful names (4 dp side inset)
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = subject.formalName,
                style = PlayType.Label.copy(fontSize = 16.sp, lineHeight = 20.sp),
                color = if (isLocked) PlayroomColors.Muted else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subject.playfulName,
                style = PlayType.BodyS.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = PlayroomColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Progress bar stacked above a 13 sp caption, or locked status line.
        // The old side-by-side row crushed the bar to a stub beside the label.
        if (isLocked) {
            Text(
                text = subject.lockReason?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.state_coming_soon),
                style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 16.sp),
                color = PlayroomColors.StickerLockedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlayProgressBar(
                    progress = progressFraction,
                    accent = accent,
                    height = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = compactProgressText,
                    style = PlayType.LabelXS.copy(fontSize = 13.sp, lineHeight = 16.sp),
                    color = PlayroomColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ─── Subject grid + card (Compact/Medium, design.md §10) ─────────────

private fun subjectAccent(id: String): Color = SubjectAccent[id] ?: PlayTeal
private fun subjectPale(id: String): Color = SubjectPale[id] ?: PlayroomColors.FallbackSurface

@Composable
internal fun SubjectGrid(
    subjects: List<SubjectCardUi>,
    columns: Int,
    openingSubjectId: String?,
    firstFocusId: String?,
    firstFocusRequester: FocusRequester,
    onSubjectClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val featured = subjects.firstOrNull { it.id == firstFocusId } ?: subjects.firstOrNull()
    val remaining = subjects.filterNot { it.id == featured?.id }
    Column(
        modifier = modifier.testTag(PlayroomHomeTestTags.SubjectGrid),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        featured?.let { subject ->
            SubjectCard(
                subject = subject,
                opening = subject.id == openingSubjectId,
                firstFocus = subject.id == firstFocusId,
                firstFocusRequester = firstFocusRequester,
                onClick = { onSubjectClick(subject.id) },
                featured = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        remaining.chunked(columns).forEach { rowSubjects ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowSubjects.forEach { subject ->
                    SubjectCard(
                        subject = subject,
                        opening = subject.id == openingSubjectId,
                        firstFocus = subject.id == firstFocusId,
                        firstFocusRequester = firstFocusRequester,
                        onClick = { onSubjectClick(subject.id) },
                        compactIllustration = columns >= 3,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowSubjects.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SubjectCard(
    subject: SubjectCardUi,
    opening: Boolean,
    firstFocus: Boolean,
    firstFocusRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    featured: Boolean = false,
    compactIllustration: Boolean = false,
) {
    val accent = subjectAccent(subject.id)
    val pale = subjectPale(subject.id)
    val enabled = subject.isAvailable && !opening
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val completedVideos = subject.completedVideos
    val totalVideos = subject.totalVideos
    val videoProgress = if (completedVideos != null && totalVideos != null) {
        completedVideos.coerceIn(0, totalVideos.coerceAtLeast(0)) to totalVideos.coerceAtLeast(0)
    } else {
        null
    }
    val progressFraction = videoProgress?.let { (completed, total) ->
        if (total > 0) completed.toFloat() / total.toFloat() else 0f
    } ?: 0f
    val progressLabel = when {
        videoProgress == null -> stringResource(R.string.home_progress_unavailable)
        videoProgress.second == 0 -> stringResource(R.string.home_no_videos)
        videoProgress.first >= videoProgress.second -> stringResource(
            R.string.home_video_progress_complete,
            videoProgress.first,
            videoProgress.second,
        )
        videoProgress.first == 0 -> stringResource(
            R.string.home_video_progress_not_started,
            videoProgress.first,
            videoProgress.second,
        )
        else -> stringResource(
            R.string.home_video_progress,
            videoProgress.first,
            videoProgress.second,
        )
    }
    val spoken = buildString {
        append(subject.formalName).append(", ").append(subject.playfulName)
        // Progress is announced via stateDescription below — not repeated here
        // (design.md §10.4 / audit AC18, 2026-08-06).
        if (subject.availability == SubjectAvailability.Locked) {
            append(". ").append(stringResource(R.string.home_locked)).append(".")
            subject.lockReason?.let { append(" ").append(it).append(".") }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (featured) 120.dp else 104.dp)
            .testTag(PlayroomHomeTestTags.subject(subject.id))
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                role = Role.Button
                if (!enabled) disabled()
                stateDescription = progressLabel
            }
            .focusable(enabled = enabled, interactionSource = interaction)
            .then(if (firstFocus) Modifier.focusRequester(firstFocusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .border(
                width = if (focused) 3.dp else 0.dp,
                color = if (focused) PlayTeal else Color.Transparent,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${subject.formalName}",
                onClick = onClick,
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = pale),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxHeight().width(4.dp).background(accent))
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Top content row (baseline 132dp): illustration + text
                val illustrationContainerSize = if (compactIllustration && !featured) 68.dp else 96.dp
                val illustrationIconSize = if (compactIllustration && !featured) 60.dp else 88.dp
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(illustrationContainerSize)
                            .clip(RoundedCornerShape(16.dp))
                            .background(pale, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(subject.illustrationRes),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(illustrationIconSize),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            subject.formalName,
                            style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
                            color = Ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            subject.playfulName,
                            style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = Ink,
                        )
                    }
                }

                // Keep the locked explanation in normal layout flow. It must
                // remain readable beside the lock icon instead of covering
                // the illustration with an overlaid chip.
                if (subject.availability == SubjectAvailability.Locked) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PlayInkDark)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = PlayroomColors.LockedSurfaceText,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                stringResource(R.string.home_locked),
                                style = PlayType.LabelS,
                                color = PlayroomColors.LockedSurfaceText,
                            )
                            subject.lockReason
                                ?.takeIf { it.isNotBlank() }
                                ?.let { reason ->
                                    Text(
                                        stringResource(R.string.home_locked_reason_label, reason),
                                        style = PlayType.LabelS,
                                        color = PlayroomColors.LockedSurfaceText,
                                    )
                                }
                        }
                    }
                }

                // Bottom row: progress bar + arrow
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PlayProgressBar(
                            progress = if (videoProgress != null && videoProgress.second > 0) progressFraction else 0f,
                            accent = accent,
                            height = 8.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (videoProgress != null &&
                                videoProgress.second > 0 &&
                                videoProgress.first >= videoProgress.second
                            ) {
                                Icon(Icons.Filled.CheckCircle, null, tint = PlaySuccess, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                progressLabel,
                                style = PlayType.LabelS.copy(fontSize = 15.sp),
                                color = PlayroomColors.Muted,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(if (opening) pale else accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (opening) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = accent,
                                strokeWidth = 2.5.dp,
                            )
                        } else if (enabled) {
                            Text("›", style = PlayType.CardTitle, color = White)
                        } else {
                            Icon(Icons.Filled.Lock, null, tint = White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

        }
    }
}
