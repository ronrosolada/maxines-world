package com.maxinesworld.featurechildhome

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.MaxinesSpacing
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.maxinesworld.coredesignsystem.theme.*
import com.maxinesworld.featurerewards.SanctuaryCatalog
import kotlin.math.roundToInt


// Static in both motion modes: the dashed frame, not colour alone, marks a pending prize.
@Composable
internal fun QuestPrizeSticker(earned: Boolean) {
    val description = if (earned) "Tamaraw sticker: earned" else "Tamaraw sticker: not yet earned"
    val ringColor = PlayroomColors.StickerLockedBorder
    Box(
        modifier = Modifier
            .testTag("quest-prize-sticker")
            .semantics { contentDescription = description }
            .then(if (earned) Modifier.size(38.dp) else Modifier
                .size(48.dp)
                .background(PlayroomColors.StickerWonStart, CircleShape)
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawCircle(
                        color = ringColor,
                        radius = size.minDimension / 2f - stroke / 2f,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = stroke,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                            ),
                        ),
                    )
                }),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.animal_tamaraw),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = if (earned) null else ColorFilter.tint(PlayroomColors.StickerLockedText),
            modifier = Modifier.size(38.dp).alpha(if (earned) 1f else 0.75f),
        )
    }
}

// ─── Wide 1a Today's Quest (DESIGN.md §4.2) ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WideTodayQuestCard(
    quest: QuestUi,
    onQuestAction: (QuestAction) -> Unit,
    onQuestTargetClick: (QuestTargetUi) -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
    preservePortraitRewardCopy: Boolean = false,
    availableContentWidth: Dp = 0.dp,
) {
    var showStepsDialog by rememberSaveable { mutableStateOf(false) }
    val childTarget = quest.targets.firstOrNull { !it.isCompleted && it.type != QuestTargetType.HOME_PRACTICE }
    val activeTarget = childTarget ?: quest.targets.firstOrNull { !it.isCompleted } ?: quest.targets.firstOrNull()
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
    // Only normal-wide Home uses the spare horizontal space for caregiver work.
    // Portrait, short windows and large-font callers retain their stacked contract.
    val normalWide = !compactHeight && !preservePortraitRewardCopy &&
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1100 &&
        LocalDensity.current.fontScale <= 1.3f
    // R8: a 411 dp landscape window reflows the caregiver control beside the
    // mission copy only when the measured content width leaves a >= 300 dp text
    // column (the explicit "measure available text width" guard). Narrower
    // compact windows keep the stacked contract.
    val wideRewardText = when {
        quest.godModeEnabled -> "Parent mode: Playground and all rewards are unlocked."
        quest.task == QuestTaskCopy.Unavailable -> stringResource(R.string.home_quest_reward_unavailable)
        quest.sanctuaryComplete -> stringResource(R.string.home_quest_reward_sanctuary_complete)
        quest.isComplete -> stringResource(R.string.home_quest_reward_earned)
        else -> stringResource(R.string.home_quest_reward_pending, quest.pawPrintTotal)
    }
    val wideRewardDescription = when {
        quest.godModeEnabled -> "Parent mode: Playground and all rewards are unlocked. No quest completion is required."
        quest.task == QuestTaskCopy.Unavailable -> "Video mission unavailable until the video catalog is ready"
        quest.sanctuaryComplete -> "Reward: five minute play break; your sanctuary is complete"
        quest.isComplete -> "Reward earned: sanctuary piece and five minute play break"
        else -> "Quest reward: one sanctuary piece and five minute play break"
    }
    val rewardText = if (normalWide) wideRewardText else when {
        quest.godModeEnabled -> stringResource(R.string.home_quest_reward_parent)
        quest.sanctuaryComplete -> stringResource(R.string.home_quest_reward_sanctuary_complete)
        quest.isComplete && preservePortraitRewardCopy -> stringResource(R.string.home_quest_reward_earned)
        quest.isComplete -> stringResource(R.string.home_quest_reward_sticker_earned, "Tamaraw")
        quest.task == QuestTaskCopy.Unavailable -> stringResource(R.string.home_quest_reward_unavailable)
        compactHeight || preservePortraitRewardCopy -> stringResource(R.string.home_quest_reward_pending, quest.pawPrintTotal)
        else -> stringResource(R.string.home_quest_reward_sticker_pending, "Tamaraw")
    }
    val rewardSemantics = when {
        normalWide -> wideRewardDescription
        preservePortraitRewardCopy -> when {
            quest.godModeEnabled -> "Parent mode: Playground and all rewards unlocked"
            quest.sanctuaryComplete -> "Reward: five minute play break; your sanctuary is complete"
            quest.isComplete -> "Reward earned: sanctuary piece and five minute play break"
            quest.task == QuestTaskCopy.Unavailable -> "Video mission unavailable until the video catalog is ready"
            else -> "Quest reward: one sanctuary piece and five minute play break"
        }
        else -> null
    }
    val rewardEarned = quest.isComplete || quest.godModeEnabled
    val reduceMotion = LocalAnimationsDisabled.current

    val primaryAction: () -> Unit = {
        if (pendingHomePhrase != null && childTarget != null) onQuestTargetClick(childTarget)
        else onQuestAction(quest.buttonAction)
    }
    val stepsLink: @Composable (Modifier) -> Unit = { linkModifier ->
        Box(
            modifier = linkModifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { showStepsDialog = true }
                .heightIn(min = 48.dp)
                .then(if (compactHeight) Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                    else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.home_quest_see_steps),
                style = PlayType.LabelS,
                color = VillageTeal,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }

    HeroCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(PlayroomHomeTestTags.TodayQuest)
            .clickable(
                enabled = pendingHomePhrase == null || childTarget != null,
                role = Role.Button,
                onClickLabel = "Open today's mission",
                onClick = primaryAction,
            )
            .semantics {
                contentDescription = "Today's mission. ${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
                stateDescription = "${quest.pawPrintsCompleted} of ${quest.pawPrintTotal} complete"
            },
        contentPadding = if (compactHeight) PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        else PaddingValues(horizontal = 24.dp, vertical = 10.dp),
    ) {
        val titleStyle = if (compactHeight) PlayType.CardTitle else if (questTitle.length > 24) {
            PlayType.CardTitleL.copy(fontSize = 26.sp, lineHeight = 31.sp)
        } else {
            PlayType.Display.copy(fontSize = 32.sp, lineHeight = 36.sp)
        }

        // Only normal-wide Home (or a measured compact window) uses the spare
        // horizontal space for caregiver work. Portrait, short windows and
        // large-font callers retain their stacked contract.
        val horizontalCaregiver = pendingHomePhrase != null &&
            (normalWide || (compactHeight && availableContentWidth >= 600.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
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

                Spacer(Modifier.height(if (compactHeight) 8.dp else 12.dp))
                val progress: @Composable (Modifier) -> Unit = { progressModifier ->
                    Row(
                        modifier = progressModifier,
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
                }
                if ((compactHeight || normalWide) && quest.targets.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(MaxinesSpacing.Medium),
                    ) {
                        progress(Modifier.align(Alignment.CenterVertically))
                        stepsLink(Modifier.align(Alignment.CenterVertically))
                    }
                } else {
                    progress(Modifier)
                }

                Spacer(Modifier.height(if (compactHeight) 10.dp else 14.dp))
                val actionBlock: @Composable (Modifier) -> Unit = { actionModifier ->
                    QuestActionAndRewardLayout(
                        modifier = actionModifier,
                        action = {
                            if (childTarget != null || pendingHomePhrase == null) {
                                PlayPrimaryButton(
                                    text = buttonText,
                                    onClick = primaryAction,
                                )
                            } else {
                                Spacer(Modifier.size(0.dp))
                            }
                        },
                        reward = {
                            Row(
                                modifier = if (rewardSemantics != null) Modifier.semantics {
                                    contentDescription = rewardSemantics
                                } else Modifier,
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Ron A: normal wide never illustrates a sticker prize.
                                if (!normalWide) QuestPrizeSticker(earned = rewardEarned)
                                Text(
                                    text = rewardText,
                                    style = PlayType.LabelS.copy(lineHeight = 17.sp),
                                    color = PlayroomColors.Muted,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        },
                    )
                }
                if (horizontalCaregiver && pendingHomePhrase != null) {
                    // Measured compact reflow: the caregiver column sits beside
                    // the action/reward block only, so the title, task copy,
                    // progress and steps affordance keep the full card width.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            actionBlock(Modifier.fillMaxWidth())
                        }
                        Column(
                            modifier = Modifier.width(200.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = pendingHomePhrase.title,
                                style = PlayType.LabelS,
                                color = PlayroomColors.Muted,
                            )
                            HoldToConfirmButton(
                                text = stringResource(R.string.home_phrase_hold_confirm),
                                onConfirm = { onQuestTargetClick(pendingHomePhrase) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    actionBlock(Modifier.fillMaxWidth())
                }

                if (pendingHomePhrase != null && !horizontalCaregiver) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = pendingHomePhrase.title,
                        style = PlayType.LabelS,
                        color = PlayroomColors.Muted,
                    )
                    HoldToConfirmButton(
                        text = stringResource(R.string.home_phrase_hold_confirm),
                        onConfirm = { onQuestTargetClick(pendingHomePhrase) },
                        modifier = Modifier.widthIn(min = 180.dp),
                    )
                }

                if (!compactHeight && !normalWide && quest.targets.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    stepsLink(Modifier)
                }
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
            Text(target.displaySubject, style = PlayType.LabelS, color = PlayroomColors.Muted)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    displayTitle,
                    modifier = Modifier.weight(1f),
                    style = PlayType.Label.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = Ink,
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
    // Target rows and their semantics remain available in the See steps dialog.
    WideTodayQuestCard(
        quest = quest,
        onQuestAction = onQuestAction,
        onQuestTargetClick = onQuestTargetClick,
        modifier = modifier,
        preservePortraitRewardCopy = true,
    )
}

/**
 * T3.9: a grown-up confirms home practice by holding, not by a stray tap.
 *
 * A quick tap never calls [onConfirm]; the pointer must stay down for 1.5 s
 * while the button face fills. TalkBack users get an explicit "Confirm"
 * action so the gate does not become a motor-access barrier.
 */
@Composable
internal fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 1500,
) {
    val progress = remember { Animatable(0f) }
    val animationsDisabled = LocalAnimationsDisabled.current
    val currentConfirm by rememberUpdatedState(onConfirm)
    val scope = rememberCoroutineScope()
    var confirmed by remember { mutableStateOf(false) }
    val popScale by animateFloatAsState(
        targetValue = if (confirmed && !animationsDisabled) 1.04f else 1f,
        animationSpec = if (animationsDisabled) snap() else tween(DelightMotion.CheckPopMs / 2),
        label = "holdConfirmPop",
    )
    val confirm = {
        currentConfirm()
        scope.launch {
            confirmed = true
            delay((DelightMotion.CheckPopMs / 2).toLong())
            confirmed = false
        }
        Unit
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .heightIn(min = 65.dp)
            .graphicsLayer { scaleX = popScale; scaleY = popScale }
            .clip(shape)
            .background(PlayroomColors.TealPressed)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = text
                onClick(label = "Confirm") {
                    confirm()
                    true
                }
            }
            .pointerInput(text, holdMillis, animationsDisabled) {
                detectTapGestures(onPress = {
                    val animation = scope.launch {
                        if (animationsDisabled) {
                            // Motion is optional; the safety interval never is.
                            delay(holdMillis.toLong())
                            progress.animateTo(1f, snap())
                        } else {
                            progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        }
                        confirm()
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
        // The fill is clipped to the same raised face, beneath the readable label.
        Box(Modifier.matchParentSize().padding(bottom = 5.dp).clip(shape)) {
            Box(
                Modifier.align(Alignment.CenterStart)
                    .fillMaxWidth(progress.value)
                    .fillMaxHeight()
                    .background(SunshineGold.copy(alpha = 0.35f))
                    .testTag("holdFaceFill"),
            )
        }
        Text(
            text = text,
            style = PlayType.ButtonS,
            color = White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(bottom = 5.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}
