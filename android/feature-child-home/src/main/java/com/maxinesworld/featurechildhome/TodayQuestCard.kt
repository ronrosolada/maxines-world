package com.maxinesworld.featurechildhome

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.MaxinesQuestCardHeader
import com.maxinesworld.coredesignsystem.components.MaxinesQuestCardSurface
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import kotlinx.coroutines.launch
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt


// ─── Wide 1a Today's Quest (DESIGN.md §4.2) ─────────────────────────

@Composable
internal fun WideTodayQuestCard(
    quest: QuestUi,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showStepsDialog by rememberSaveable { mutableStateOf(false) }
    val activeTarget = quest.targets.firstOrNull { !it.isCompleted } ?: quest.targets.firstOrNull()
    val pendingHomePhrase = quest.targets.firstOrNull {
        !it.isCompleted && it.type == QuestTargetType.HOME_PRACTICE
    }
    val subjectLabel = activeTarget?.displaySubject
        ?: canonicalSubjects.firstOrNull { it.id == quest.recommendedSubjectId }?.formalName
    val eyebrow = if (!subjectLabel.isNullOrBlank()) {
        stringResource(R.string.home_quest_eyebrow_with_subject, subjectLabel.uppercase())
    } else {
        stringResource(R.string.home_quest_eyebrow)
    }
    val questTitle = activeTarget?.title?.substringAfter(": ", activeTarget.title)
        ?: stringResource(R.string.home_today_quest)
    val taskText = questTaskCopy(quest)
    val buttonText = questButtonCopy(quest)
    val rewardText = when {
        quest.godModeEnabled -> stringResource(R.string.home_quest_reward_parent)
        quest.sanctuaryComplete -> stringResource(R.string.home_quest_reward_sanctuary_complete)
        quest.isComplete -> stringResource(R.string.home_quest_reward_sticker_earned, "Tamaraw")
        quest.task == QuestTaskCopy.Unavailable -> stringResource(R.string.home_quest_reward_unavailable)
        else -> stringResource(R.string.home_quest_reward_sticker_pending, "Tamaraw")
    }
    val rewardEarned = quest.isComplete || quest.godModeEnabled
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val reduceMotion = LocalAnimationsDisabled.current

    HeroCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PlayroomHomeTestTags.TodayQuest)
            .clickable(
                enabled = pendingHomePhrase == null,
                role = Role.Button,
                onClickLabel = "Open today's mission",
                onClick = { onQuestAction(quest.buttonAction) },
            )
            .semantics {
                contentDescription = "Today's mission. ${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
                stateDescription = "${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
            },
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
    ) {
        val titleStyle = if (questTitle.length > 24) {
            PlayType.CardTitleL.copy(fontSize = 26.sp, lineHeight = 31.sp)
        } else {
            PlayType.Display.copy(fontSize = 32.sp, lineHeight = 36.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = eyebrow,
                    style = PlayType.Eyebrow,
                    color = VillageTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(4.dp))
                Text(
                    text = questTitle,
                    style = titleStyle,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    text = taskText,
                    style = PlayType.BodyL.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    color = PlayroomColors.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val totalPaws = quest.pawPrintTotal.coerceAtLeast(1)
                    repeat(totalPaws) { index ->
                        val isDone = index < quest.pawPrintsCompleted
                        val isCurrent = index == quest.pawPrintsCompleted && !quest.isComplete
                        val pawScale by animateFloatAsState(
                            targetValue = if (isDone) 1f else 0.96f,
                            animationSpec = if (reduceMotion) snap() else tween(240, easing = FastOutSlowInEasing),
                            label = "widePawScale$index",
                        )
                        val fill = when {
                            isDone -> SunshineGold
                            isCurrent -> White
                            else -> PlayroomColors.StickerLockedStart
                        }
                        val ring = when {
                            isDone -> HeritageGold
                            isCurrent -> VillageTeal
                            else -> Color(0xFFE2DCCB)
                        }
                        val glyphTint = when {
                            isDone -> PlayroomColors.KeepsakeHeading
                            isCurrent -> VillageTeal
                            else -> Color(0xFFCFC6B0)
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer(scaleX = pawScale, scaleY = pawScale)
                                .clip(CircleShape)
                                .background(fill)
                                .border(2.dp, ring, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            PawGlyph(color = glyphTint, size = 20.dp)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (quest.isComplete && quest.pawPrintTotal > 0) {
                            stringResource(R.string.home_quest_all_paws_found, quest.pawPrintTotal)
                        } else {
                            stringResource(
                                R.string.home_quest_paws_found,
                                quest.pawPrintsCompleted,
                                quest.pawPrintTotal,
                            )
                        },
                        style = PlayType.Label,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(14.dp))
                QuestActionAndRewardLayout(
                    modifier = Modifier.fillMaxWidth(),
                    action = {
                        if (pendingHomePhrase != null) {
                            HoldToConfirmButton(
                                text = stringResource(R.string.home_phrase_hold_confirm),
                                onConfirm = { onQuestTargetClick(pendingHomePhrase) },
                                modifier = Modifier.widthIn(min = 180.dp),
                            )
                        } else {
                            PlayPrimaryButton(
                                text = buttonText,
                                onClick = { onQuestAction(quest.buttonAction) },
                            )
                        }
                    },
                    reward = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.animal_tamaraw),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                colorFilter = if (rewardEarned) null else grayscaleFilter,
                                modifier = Modifier
                                    .size(38.dp)
                                    .alpha(if (rewardEarned) 1f else 0.5f),
                            )
                            Text(
                                text = rewardText,
                                style = PlayType.LabelS.copy(lineHeight = 17.sp),
                                color = PlayroomColors.Muted,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    },
                )

                if (quest.targets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.home_quest_see_steps),
                        style = PlayType.LabelS,
                        color = VillageTeal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { showStepsDialog = true }
                            .padding(vertical = 2.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(200.dp)
                    .height(216.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 20.dp)
                        .size(180.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFE5A1)),
                )
                Image(
                    painter = painterResource(R.drawable.mw_mascot_guide),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(200.dp),
                )
            }
        }
    }

    if (showStepsDialog) {
        QuestStepsDialog(
            targets = quest.targets,
            onQuestTargetClick = { target ->
                showStepsDialog = false
                onQuestTargetClick(target)
            },
            onDismiss = { showStepsDialog = false },
        )
    }
}

/**
 * Places the quest CTA and reward preview side by side when the reward block
 * fits comfortably next to the CTA without exceeding the CTA height, and
 * stacks the reward block below the CTA otherwise so long CTAs (such as
 * caregiver hold-to-confirm) never squeeze or ellipsize the reward caption.
 *
 * Implements explicit intrinsic height queries so it works safely inside
 * parent rows using [IntrinsicSize.Min].
 */
@Composable
private fun QuestActionAndRewardLayout(
    action: @Composable () -> Unit,
    reward: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalGap: Dp = 14.dp,
    verticalGap: Dp = 10.dp,
    minSideBySideRewardWidth: Dp = 120.dp,
) {
    val density = LocalDensity.current
    val horizontalGapPx = with(density) { horizontalGap.roundToPx() }
    val verticalGapPx = with(density) { verticalGap.roundToPx() }
    val minSideBySideRewardWidthPx = with(density) { minSideBySideRewardWidth.roundToPx() }

    val measurePolicy = remember(horizontalGapPx, verticalGapPx, minSideBySideRewardWidthPx) {
        object : MeasurePolicy {
            private fun fitsOnOneRow(
                maxWidth: Int,
                ctaWidth: Int,
                ctaHeight: Int,
                rewardIntrinsicHeightAt: (Int) -> Int,
            ): Boolean {
                if (maxWidth == Constraints.Infinity) return true
                val remainingWidth = maxWidth - ctaWidth - horizontalGapPx
                if (remainingWidth < minSideBySideRewardWidthPx) return false
                return rewardIntrinsicHeightAt(remainingWidth) <= ctaHeight
            }

            override fun MeasureScope.measure(
                measurables: List<Measurable>,
                constraints: Constraints,
            ): MeasureResult {
                val ctaMeasurable = measurables[0]
                val rewardMeasurable = measurables[1]
                val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
                val ctaPlaceable = ctaMeasurable.measure(childConstraints)
                val maxWidth = constraints.maxWidth
                val horizontal = fitsOnOneRow(
                    maxWidth = maxWidth,
                    ctaWidth = ctaPlaceable.width,
                    ctaHeight = ctaPlaceable.height,
                    rewardIntrinsicHeightAt = { width -> rewardMeasurable.minIntrinsicHeight(width) },
                )
                return if (horizontal) {
                    val rewardMaxWidth = if (maxWidth == Constraints.Infinity) {
                        Constraints.Infinity
                    } else {
                        (maxWidth - ctaPlaceable.width - horizontalGapPx).coerceAtLeast(0)
                    }
                    val rewardPlaceable = rewardMeasurable.measure(
                        childConstraints.copy(maxWidth = rewardMaxWidth),
                    )
                    val layoutWidth = if (maxWidth == Constraints.Infinity) {
                        ctaPlaceable.width + horizontalGapPx + rewardPlaceable.width
                    } else {
                        maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
                    }
                    val layoutHeight = maxOf(ctaPlaceable.height, rewardPlaceable.height)
                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                    layout(layoutWidth, layoutHeight) {
                        ctaPlaceable.placeRelative(
                            x = 0,
                            y = (layoutHeight - ctaPlaceable.height) / 2,
                        )
                        rewardPlaceable.placeRelative(
                            x = ctaPlaceable.width + horizontalGapPx,
                            y = (layoutHeight - rewardPlaceable.height) / 2,
                        )
                    }
                } else {
                    val rewardPlaceable = rewardMeasurable.measure(childConstraints)
                    val layoutWidth = if (maxWidth == Constraints.Infinity) {
                        maxOf(ctaPlaceable.width, rewardPlaceable.width)
                    } else {
                        maxWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
                    }
                    val layoutHeight = (ctaPlaceable.height + verticalGapPx + rewardPlaceable.height)
                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                    layout(layoutWidth, layoutHeight) {
                        ctaPlaceable.placeRelative(x = 0, y = 0)
                        rewardPlaceable.placeRelative(
                            x = 0,
                            y = ctaPlaceable.height + verticalGapPx,
                        )
                    }
                }
            }

            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int,
            ): Int = maxOf(
                measurables[0].minIntrinsicWidth(height),
                measurables[1].minIntrinsicWidth(height),
            )

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>,
                height: Int,
            ): Int = measurables[0].maxIntrinsicWidth(height) +
                horizontalGapPx +
                measurables[1].maxIntrinsicWidth(height)

            override fun IntrinsicMeasureScope.minIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int,
            ): Int {
                val cta = measurables[0]
                val reward = measurables[1]
                val ctaWidth = if (width == Constraints.Infinity) {
                    cta.maxIntrinsicWidth(Constraints.Infinity)
                } else {
                    cta.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(width)
                }
                val ctaHeight = cta.minIntrinsicHeight(ctaWidth)
                val horizontal = fitsOnOneRow(
                    maxWidth = width,
                    ctaWidth = ctaWidth,
                    ctaHeight = ctaHeight,
                    rewardIntrinsicHeightAt = { w -> reward.minIntrinsicHeight(w) },
                )
                return if (horizontal) {
                    val remainingWidth = if (width == Constraints.Infinity) {
                        Constraints.Infinity
                    } else {
                        (width - ctaWidth - horizontalGapPx).coerceAtLeast(0)
                    }
                    maxOf(ctaHeight, reward.minIntrinsicHeight(remainingWidth))
                } else {
                    ctaHeight + verticalGapPx + reward.minIntrinsicHeight(width)
                }
            }

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(
                measurables: List<IntrinsicMeasurable>,
                width: Int,
            ): Int = minIntrinsicHeight(measurables, width)
        }
    }

    Layout(
        content = {
            action()
            reward()
        },
        modifier = modifier,
        measurePolicy = measurePolicy,
    )
}

@Composable
private fun QuestStepsDialog(
    targets: List<QuestTargetUi>,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_quest_steps_title),
                style = PlayType.CardTitle,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                targets.forEach { target ->
                    QuestTargetRow(
                        target = target,
                        onQuestTargetClick = onQuestTargetClick,
                    )
                }
            }
        },
        confirmButton = {
            PlaySecondaryButton(
                text = stringResource(R.string.home_quest_steps_close),
                onClick = onDismiss,
            )
        },
        containerColor = White,
        shape = RoundedCornerShape(28.dp),
    )
}

@Composable
private fun questTaskCopy(quest: QuestUi): String = when (quest.task) {
    QuestTaskCopy.ParentMode -> stringResource(R.string.home_quest_task_parent)
    QuestTaskCopy.CompleteToday -> if (quest.sanctuaryComplete) {
        stringResource(R.string.home_sanctuary_complete)
    } else {
        stringResource(R.string.home_quest_task_complete)
    }
    QuestTaskCopy.IncompleteToday -> stringResource(
        R.string.home_quest_task_incomplete,
        quest.pawPrintTotal,
    )
    QuestTaskCopy.Unavailable -> stringResource(R.string.home_quest_unavailable)
}

@Composable
private fun questButtonCopy(quest: QuestUi): String = when (quest.buttonLabel) {
    QuestButtonLabel.OpenPlayground -> stringResource(R.string.home_quest_open_playground)
    QuestButtonLabel.OpenSanctuary -> stringResource(R.string.home_quest_open_sanctuary)
    QuestButtonLabel.ChooseSubject -> stringResource(R.string.home_choose_subject)
    QuestButtonLabel.StartQuest -> stringResource(R.string.home_quest_start)
    QuestButtonLabel.ContinueQuest -> stringResource(R.string.home_quest_continue)
    QuestButtonLabel.Start -> stringResource(R.string.home_start)
    QuestButtonLabel.Continue -> stringResource(R.string.home_continue)
    QuestButtonLabel.Retry -> stringResource(R.string.home_retry)
}

@Composable
private fun QuestTargetRow(
    target: QuestTargetUi,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
) {
    val targetDone = target.isCompleted
    val displayTitle = target.title
    val targetCd = if (target.type == QuestTargetType.ARENA) {
        if (targetDone) "Quiz target done: $displayTitle" else "Quiz target: $displayTitle"
    } else if (targetDone) {
        "Quest target done: $displayTitle · ${target.durationLabel}"
    } else {
        "Quest target: ${target.displaySubject}: $displayTitle · ${target.durationLabel}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Cream)
            .clickable(
                enabled = !(target.type == QuestTargetType.HOME_PRACTICE && !targetDone),
                role = Role.Button,
                onClick = { onQuestTargetClick(target) },
            )
            .semantics { contentDescription = targetCd }
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (targetDone) SunshineGold else Ink.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (targetDone) {
                Text("✓", style = PlayType.LabelS, color = Molasses)
            } else {
                Text(target.displaySubject.first().toString().uppercase(), style = PlayType.LabelS, color = PlayroomColors.Muted)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(target.displaySubject, style = PlayType.LabelS, color = PlayroomColors.Muted, maxLines = 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    displayTitle,
                    modifier = Modifier.weight(1f),
                    style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                if (target.isReadyOffline && !targetDone) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PlayroomColors.SuccessTint,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Pets,
                                contentDescription = "Available offline",
                                tint = SuccessGreenText,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Offline",
                                color = SuccessGreenText,
                                style = PlayType.LabelXS.copy(fontSize = 11.sp),
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (target.type == QuestTargetType.ARENA) PlayroomColors.GoldChip else PlayroomColors.TealTint,
                ) {
                    Text(
                        if (target.type == QuestTargetType.ARENA) "Quiz" else target.durationLabel,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        color = if (target.type == QuestTargetType.ARENA) PlayroomColors.KeepsakeHeading else VillageTeal,
                        style = PlayType.LabelXS,
                    )
                }
            }
            if (target.type == QuestTargetType.HOME_PRACTICE && !targetDone) {
                Text(
                    stringResource(R.string.home_phrase_hold_hint),
                    style = PlayType.LabelXS,
                    color = VillageTeal,
                )
            }
        }
        if (targetDone) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(SunshineGold.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", style = PlayType.LabelXS, color = Molasses)
            }
        } else {
            Text("›", style = PlayType.Label.copy(fontSize = 18.sp), color = VillageTeal)
        }
    }
}

// ─── Today's Quest (Compact/Medium, design.md §11) ───────────────────

@Composable
internal fun TodayQuestCard(
    quest: QuestUi,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val taskText = questTaskCopy(quest)
    val buttonText = questButtonCopy(quest)
    val pendingHomePhrase = quest.targets.firstOrNull {
        !it.isCompleted && it.type == QuestTargetType.HOME_PRACTICE
    }
    MaxinesQuestCardSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PlayroomHomeTestTags.TodayQuest)
            .clickable(
                enabled = pendingHomePhrase == null,
                role = Role.Button,
                onClickLabel = "Open today's mission",
                onClick = { onQuestAction(quest.buttonAction) },
            )
            .semantics {
                contentDescription = "Today's mission. ${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
                stateDescription = "${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
            },
    ) {
        Column(Modifier.fillMaxWidth()) {
            MaxinesQuestCardHeader(
                title = stringResource(R.string.home_today_quest),
                leadingContent = { PawGlyph(PlayroomColors.LockedSurfaceText, size = 20.dp) },
            )

            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(R.drawable.mw_mascot_guide),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(52.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            taskText,
                            color = PlayInk,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp, lineHeight = 23.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        // Animated paw bar: each newly-earned paw pops (scale) as pawPrintsCompleted grows.
                        // Reduced-motion: snap, no pop. Idle twinkle on complete handled below.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(quest.pawPrintTotal) { i ->
                                    val filled = i < quest.pawPrintsCompleted
                                    val reduceMotionQuest = LocalAnimationsDisabled.current
                                    val pawScale by animateFloatAsState(
                                        targetValue = if (filled) 1f else 0.95f,
                                        animationSpec = if (reduceMotionQuest) snap() else tween(
                                            durationMillis = 240,
                                            easing = FastOutSlowInEasing,
                                        ),
                                        label = "pawScale$i",
                                    )
                                    // Only pop the paw that just filled: stagger hint via index
                                    Box(Modifier.graphicsLayer(scaleX = if (!reduceMotionQuest && filled) pawScale else 1f, scaleY = if (!reduceMotionQuest && filled) pawScale else 1f)) {
                                        PawGlyph(
                                            if (filled) PlayTeal else PlayInk.copy(alpha = 0.18f),
                                            size = 18.dp,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${quest.pawPrintsCompleted} of ${quest.pawPrintTotal}",
                                color = PlayMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp, lineHeight = 18.sp,
                            )
                        }
                    }
                }

                // P1 fix: quest banner no longer infinite pulse; single gentle pop on complete, then still (avoids motion sickness on home).
                val bannerReduce = LocalAnimationsDisabled.current
                val bannerScale by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = if (bannerReduce) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "questBanner",
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer(scaleX = bannerScale, scaleY = bannerScale)
                        .clip(RoundedCornerShape(14.dp))
                        .semantics {
                            contentDescription = if (quest.godModeEnabled) {
                                "Parent mode: Playground and all rewards unlocked"
                            } else if (quest.sanctuaryComplete) {
                                "Reward: five minute play break; Milo's home is complete"
                            } else if (quest.isComplete) {
                                "Reward earned: sanctuary piece and five minute play break"
                            } else if (quest.task == QuestTaskCopy.Unavailable) {
                                "Video mission unavailable until the video catalog is ready"
                            } else {
                                "Quest reward: one sanctuary piece and five minute play break"
                            }
                        },
                    color = if (quest.godModeEnabled || quest.isComplete) PlaySunshine.copy(alpha = 0.28f) else PlayTeal.copy(alpha = 0.08f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // P2 fix: gift pop now keyed to isComplete so it fires once on completion
                        val questCompleteReduce = LocalAnimationsDisabled.current
                        val giftScaleState = remember(quest.isComplete) { androidx.compose.animation.core.Animatable(if (quest.isComplete && !questCompleteReduce) 0.92f else 1f) }
                        LaunchedEffect(quest.isComplete) {
                            if (!questCompleteReduce && quest.isComplete) {
                                giftScaleState.snapTo(0.92f)
                                giftScaleState.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 600f))
                            } else giftScaleState.snapTo(1f)
                        }
                        Box(Modifier.graphicsLayer(scaleX = giftScaleState.value, scaleY = giftScaleState.value)) {
                            Icon(
                                Icons.Default.CardGiftcard,
                                contentDescription = null,
                                tint = if (quest.godModeEnabled || quest.isComplete) PlayInkDark else PlayTeal,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                quest.godModeEnabled -> stringResource(R.string.home_quest_reward_parent)
                                quest.sanctuaryComplete -> stringResource(R.string.home_quest_reward_sanctuary_complete)
                                quest.isComplete -> stringResource(R.string.home_quest_reward_earned)
                                quest.task == QuestTaskCopy.Unavailable -> stringResource(R.string.home_quest_reward_unavailable)
                                else -> stringResource(
                                    R.string.home_quest_reward_pending,
                                    quest.pawPrintTotal,
                                )
                            },
                            color = PlayInk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }

                if (quest.targets.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        quest.targets.forEach { target ->
                            QuestTargetRow(
                                target = target,
                                onQuestTargetClick = onQuestTargetClick,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (pendingHomePhrase != null) {
                    HoldToConfirmButton(
                        text = stringResource(R.string.home_phrase_hold_confirm),
                        onConfirm = { onQuestTargetClick(pendingHomePhrase) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PlayPrimaryButton(
                        onClick = { onQuestAction(quest.buttonAction) },
                        text = buttonText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * T3.9: a grown-up confirms home practice by holding, not by a stray tap.
 *
 * A quick tap never calls [onConfirm]; the pointer must stay down for 1.5 s
 * while the progress bar fills. TalkBack users get an explicit "Confirm"
 * action so the gate does not become a motor-access barrier.
 */
@Composable
private fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 1500,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(65.dp)
            .clip(shape)
            .background(PlayroomColors.TealPressed)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = text
                onClick(label = text) {
                    onConfirm()
                    true
                }
            }
            .pointerInput(text, holdMillis) {
                detectTapGestures(onPress = {
                    val animation = scope.launch {
                        progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        onConfirm()
                    }
                    tryAwaitRelease()
                    animation.cancel()
                    progress.snapTo(0f)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(bottom = 5.dp)
                .clip(shape)
                .background(VillageTeal),
        )
        Text(
            text = text,
            style = PlayType.ButtonS,
            color = White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = 5.dp)
                .padding(horizontal = 20.dp),
        )
        if (progress.value > 0f) {
            LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(6.dp),
                color = SunshineGold,
                trackColor = PlayroomColors.TealPressed,
            )
        }
    }
}
