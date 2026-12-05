package com.maxinesworld.featurelessonplayer

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.bottomLip
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.Review
import com.maxinesworld.coredesignsystem.theme.ReviewText
import com.maxinesworld.coredesignsystem.theme.SuccessGreen
import com.maxinesworld.coredesignsystem.theme.SuccessGreenText
import com.maxinesworld.coredesignsystem.theme.SunshineGold
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import com.maxinesworld.coredesignsystem.theme.White

/** Single answer choice rendered inside [PlayQuizLayout]. */
data class PlayQuizOption(
    val id: String,
    val text: String,
    val isCorrect: Boolean,
)

/** Visual tone for Milo's speech bubble header in [PlayQuizLayout]. */
enum class PlayQuizBubbleTone {
    Neutral,
    Hint,
    Correct,
    Wrong,
}

/**
 * Reusable Quiet Playroom quiz layout (DESIGN.md §7.2 & §7.3).
 *
 * Used by both the 5-question lesson memory check (§5.3) and the 10-question
 * Assessment Arena (§7.2). Callers own all ViewModel state, scoring, TTS, and
 * sound effects; this composable renders the question or finished-results view.
 */
@Composable
fun PlayQuizLayout(
    eyebrow: String,
    questionIndex: Int,
    totalQuestions: Int,
    prompt: String,
    options: List<PlayQuizOption>,
    selectedOptionId: String?,
    isSubmitted: Boolean,
    correctCount: Int,
    miloHeader: String,
    miloBody: String,
    miloTone: PlayQuizBubbleTone,
    onSelectOption: (String) -> Unit,
    onCheckAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onLeaveRequest: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes mascotRes: Int? = null,
    questionTitle: String? = null,
    scoreText: String? = null,
    checkAnswerLabel: String? = null,
    nextQuestionLabel: String? = null,
    finishQuizLabel: String? = null,
    correctTagLabel: String? = null,
    wrongTagLabel: String? = null,
    leaveContentDescription: String? = null,
    listenLabel: String? = null,
    onListen: (() -> Unit)? = null,
    hintLabel: String? = null,
    hideHintLabel: String? = null,
    isHintVisible: Boolean = false,
    onToggleHint: (() -> Unit)? = null,
    readExplanationLabel: String? = null,
    onReadExplanation: (() -> Unit)? = null,
) {
    val safeTotal = totalQuestions.coerceAtLeast(1)
    val safeIndex = questionIndex.coerceIn(0, safeTotal - 1)
    val resolvedTitle = questionTitle ?: stringResource(R.string.quiz_title, safeIndex + 1, safeTotal)
    val resolvedScore = scoreText ?: stringResource(R.string.quiz_score, correctCount)
    val resolvedCheck = checkAnswerLabel ?: stringResource(R.string.quiz_check_answer)
    val resolvedNext = nextQuestionLabel ?: stringResource(R.string.quiz_next_question)
    val resolvedFinish = finishQuizLabel ?: stringResource(R.string.quiz_finish_quiz)
    val resolvedCorrectTag = correctTagLabel ?: stringResource(R.string.quiz_option_correct)
    val resolvedWrongTag = wrongTagLabel ?: stringResource(R.string.quiz_option_wrong)
    val resolvedLeaveDesc = leaveContentDescription ?: stringResource(R.string.quiz_leave_description)
    val resolvedListen = listenLabel ?: stringResource(R.string.quiz_listen)
    val resolvedHint = hintLabel ?: stringResource(R.string.quiz_hint)
    val resolvedHideHint = hideHintLabel ?: stringResource(R.string.quiz_hide_hint)
    val resolvedReadExplanation = readExplanationLabel ?: stringResource(R.string.quiz_read_explanation)
    val isLastQuestion = safeIndex >= safeTotal - 1

    val (cleanPrompt, liftedSentence) = remember(prompt) { splitPromptAndSentence(prompt) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(playroomBackdropBrush())
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val availableWidth = maxWidth
        val isWide = availableWidth >= 1100.dp && fontScale < 1.3f
        val isCompact = availableWidth < 600.dp
        val horizontalPad = if (isCompact) 16.dp else 32.dp
        val topPad = if (isCompact) 16.dp else 24.dp
        val bottomPad = if (isCompact) 16.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPad, end = horizontalPad, top = topPad, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PlayQuizTopBar(
                title = resolvedTitle,
                eyebrow = eyebrow,
                currentIndex = safeIndex,
                totalSegments = safeTotal,
                isFinished = false,
                isCompact = isCompact,
                onLeave = onLeaveRequest,
                leaveContentDescription = resolvedLeaveDesc,
                rightSlot = if (onListen != null) {
                    {
                        PlayQuizListenButton(
                            label = resolvedListen,
                            onClick = onListen,
                        )
                    }
                } else {
                    null
                },
            )

            if (isWide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    PlayQuizQuestionCard(
                        prompt = cleanPrompt,
                        sentence = liftedSentence,
                        options = options,
                        selectedOptionId = selectedOptionId,
                        isSubmitted = isSubmitted,
                        correctTag = resolvedCorrectTag,
                        wrongTag = resolvedWrongTag,
                        twoColumnOptions = true,
                        scoreText = resolvedScore,
                        primaryLabel = when {
                            !isSubmitted -> resolvedCheck
                            isLastQuestion -> resolvedFinish
                            else -> resolvedNext
                        },
                        primaryEnabled = isSubmitted || selectedOptionId != null,
                        onPrimaryClick = if (isSubmitted) onNextQuestion else onCheckAnswer,
                        onSelectOption = onSelectOption,
                        hintLabel = if (isHintVisible) resolvedHideHint else resolvedHint,
                        onToggleHint = onToggleHint,
                        inlineMilo = null,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    PlayQuizMiloPanel(
                        header = miloHeader,
                        body = miloBody,
                        tone = miloTone,
                        mascotRes = mascotRes,
                        readExplanationLabel = resolvedReadExplanation,
                        onReadExplanation = if (isSubmitted) onReadExplanation else null,
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight(),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    PlayQuizQuestionCard(
                        prompt = cleanPrompt,
                        sentence = liftedSentence,
                        options = options,
                        selectedOptionId = selectedOptionId,
                        isSubmitted = isSubmitted,
                        correctTag = resolvedCorrectTag,
                        wrongTag = resolvedWrongTag,
                        twoColumnOptions = availableWidth >= 600.dp,
                        scoreText = resolvedScore,
                        primaryLabel = when {
                            !isSubmitted -> resolvedCheck
                            isLastQuestion -> resolvedFinish
                            else -> resolvedNext
                        },
                        primaryEnabled = isSubmitted || selectedOptionId != null,
                        onPrimaryClick = if (isSubmitted) onNextQuestion else onCheckAnswer,
                        onSelectOption = onSelectOption,
                        hintLabel = if (isHintVisible) resolvedHideHint else resolvedHint,
                        onToggleHint = onToggleHint,
                        inlineMilo = {
                            PlayQuizCompactMiloStrip(
                                header = miloHeader,
                                body = miloBody,
                                tone = miloTone,
                                mascotRes = mascotRes,
                                readExplanationLabel = resolvedReadExplanation,
                                onReadExplanation = if (isSubmitted) onReadExplanation else null,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Reusable Quiet Playroom finished-quiz results screen (DESIGN.md §7.3 & §5.3).
 */
@Composable
fun PlayQuizResultsLayout(
    eyebrow: String,
    totalSegments: Int,
    title: String,
    scoreLine: String,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    topTitle: String? = null,
    starBalance: Int? = null,
    @DrawableRes mascotRes: Int? = null,
    rewardChips: List<String> = emptyList(),
    bodyNote: String? = null,
    secondaryButtonText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    isSaving: Boolean = false,
    savingText: String? = null,
    saveErrorText: String? = null,
    retrySaveText: String? = null,
    onRetrySave: (() -> Unit)? = null,
) {
    val resolvedTopTitle = topTitle ?: stringResource(R.string.quiz_complete_title)
    val resolvedSaving = savingText ?: stringResource(R.string.quiz_saving_stars)
    val resolvedRetrySave = retrySaveText ?: stringResource(R.string.quiz_save_failed_action)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(playroomBackdropBrush())
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val fontScale = LocalDensity.current.fontScale
        val availableWidth = maxWidth
        val isWide = availableWidth >= 1100.dp && fontScale < 1.3f
        val isCompact = availableWidth < 600.dp
        val horizontalPad = if (isCompact) 16.dp else 32.dp
        val topPad = if (isCompact) 16.dp else 24.dp
        val bottomPad = if (isCompact) 16.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPad, end = horizontalPad, top = topPad, bottom = bottomPad),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PlayQuizTopBar(
                title = resolvedTopTitle,
                eyebrow = eyebrow,
                currentIndex = totalSegments,
                totalSegments = totalSegments.coerceAtLeast(1),
                isFinished = true,
                isCompact = isCompact,
                onLeave = null,
                leaveContentDescription = "",
                rightSlot = if (starBalance != null) {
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                HeroCard(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        horizontal = if (isCompact) 20.dp else 40.dp,
                        vertical = if (isCompact) 24.dp else 36.dp,
                    ),
                ) {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ResultsTextColumn(
                                title = title,
                                scoreLine = scoreLine,
                                rewardChips = rewardChips,
                                bodyNote = bodyNote,
                                isSaving = isSaving,
                                savingText = resolvedSaving,
                                saveErrorText = saveErrorText,
                                retrySaveText = resolvedRetrySave,
                                onRetrySave = onRetrySave,
                                primaryButtonText = primaryButtonText,
                                onPrimaryClick = onPrimaryClick,
                                secondaryButtonText = secondaryButtonText,
                                onSecondaryClick = onSecondaryClick,
                                modifier = Modifier.weight(1f),
                            )
                            ResultsMascotBadge(mascotRes = mascotRes)
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (mascotRes != null) {
                                ResultsMascotBadge(mascotRes = mascotRes, compact = true)
                            }
                            ResultsTextColumn(
                                title = title,
                                scoreLine = scoreLine,
                                rewardChips = rewardChips,
                                bodyNote = bodyNote,
                                isSaving = isSaving,
                                savingText = resolvedSaving,
                                saveErrorText = saveErrorText,
                                retrySaveText = resolvedRetrySave,
                                onRetrySave = onRetrySave,
                                primaryButtonText = primaryButtonText,
                                onPrimaryClick = onPrimaryClick,
                                secondaryButtonText = secondaryButtonText,
                                onSecondaryClick = onSecondaryClick,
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
 * Restyled "Leave Quiz?" confirmation dialog (DESIGN.md §7.2).
 * Safe action ("Stay & keep playing") is the primary teal button.
 */
@Composable
fun PlayLeaveQuizDialog(
    onStay: () -> Unit,
    onLeave: () -> Unit,
    title: String? = null,
    body: String? = null,
    stayText: String? = null,
    leaveText: String? = null,
) {
    val resolvedTitle = title ?: stringResource(R.string.quiz_leave_dialog_title)
    val resolvedBody = body ?: stringResource(R.string.quiz_leave_dialog_body)
    val resolvedStay = stayText ?: stringResource(R.string.quiz_leave_dialog_stay)
    val resolvedLeave = leaveText ?: stringResource(R.string.quiz_leave_dialog_leave)

    Dialog(
        onDismissRequest = onStay,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        HeroCard(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = resolvedTitle,
                    style = PlayType.CardTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                    color = Ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = resolvedBody,
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                )
                Spacer(Modifier.height(4.dp))
                PlayPrimaryButton(
                    text = resolvedStay,
                    onClick = onStay,
                    modifier = Modifier.fillMaxWidth(),
                )
                PlaySecondaryButton(
                    text = resolvedLeave,
                    onClick = onLeave,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun PlayQuizTopBar(
    title: String,
    eyebrow: String,
    currentIndex: Int,
    totalSegments: Int,
    isFinished: Boolean,
    isCompact: Boolean,
    onLeave: (() -> Unit)?,
    leaveContentDescription: String,
    rightSlot: (@Composable () -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onLeave != null) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Cream)
                    .clickable(role = Role.Button, onClick = onLeave)
                    .semantics { contentDescription = leaveContentDescription },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = if (isCompact) {
                        PlayType.CardTitle
                    } else {
                        PlayType.Display.copy(fontSize = 30.sp, lineHeight = 36.sp)
                    },
                    color = Ink,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = eyebrow.uppercase(),
                    style = PlayType.Eyebrow,
                    color = PlayroomColors.BrandLabel,
                )
            }

            Row(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = title
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(totalSegments) { index ->
                    val segShape = RoundedCornerShape(6.dp)
                    val isDone = isFinished || index < currentIndex
                    val isCurrent = !isFinished && index == currentIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(segShape)
                            .background(
                                when {
                                    isDone -> VillageTeal
                                    isCurrent -> White
                                    else -> Cream.copy(alpha = 0.7f)
                                },
                            )
                            .then(
                                if (isCurrent) {
                                    Modifier.border(2.dp, VillageTeal, segShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clearAndSetSemantics {},
                    )
                }
            }
        }

        rightSlot?.invoke()
    }
}

@Composable
private fun PlayQuizListenButton(
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 56.dp)
            .bottomLip(18.dp, 3.dp, Color(0x215C2E00))
            .clip(RoundedCornerShape(18.dp))
            .background(Cream)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = null,
            tint = Ink,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = PlayType.Label,
            color = Ink,
        )
    }
}

@Composable
private fun PlayQuizQuestionCard(
    prompt: String,
    sentence: String?,
    options: List<PlayQuizOption>,
    selectedOptionId: String?,
    isSubmitted: Boolean,
    correctTag: String,
    wrongTag: String,
    twoColumnOptions: Boolean,
    scoreText: String,
    primaryLabel: String,
    primaryEnabled: Boolean,
    onPrimaryClick: () -> Unit,
    onSelectOption: (String) -> Unit,
    hintLabel: String,
    onToggleHint: (() -> Unit)?,
    inlineMilo: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    HeroCard(
        modifier = modifier,
        contentPadding = PaddingValues(28.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (prompt.isNotBlank()) {
                Text(
                    text = prompt,
                    style = PlayType.QuizQuestion,
                    color = Ink,
                )
            }

            if (!sentence.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Cream)
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                ) {
                    Text(
                        text = sentence,
                        style = PlayType.QuizSentence,
                        color = Ink,
                    )
                }
            }

            if (twoColumnOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    options.chunked(2).forEachIndexed { rowIndex, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            rowItems.forEachIndexed { colIndex, option ->
                                val idx = rowIndex * 2 + colIndex
                                PlayQuizOptionButton(
                                    letter = optionLabel(idx),
                                    option = option,
                                    isSelected = selectedOptionId == option.id,
                                    isSubmitted = isSubmitted,
                                    correctTag = correctTag,
                                    wrongTag = wrongTag,
                                    onClick = { onSelectOption(option.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    options.forEachIndexed { idx, option ->
                        PlayQuizOptionButton(
                            letter = optionLabel(idx),
                            option = option,
                            isSelected = selectedOptionId == option.id,
                            isSubmitted = isSubmitted,
                            correctTag = correctTag,
                            wrongTag = wrongTag,
                            onClick = { onSelectOption(option.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (inlineMilo != null) {
                inlineMilo()
            } else {
                Spacer(Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onToggleHint != null) {
                    PlaySecondaryButton(
                        text = hintLabel,
                        onClick = onToggleHint,
                        leading = {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = VillageTeal,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(20.dp),
                            )
                        },
                    )
                }
                Text(
                    text = scoreText,
                    style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = PlayroomColors.Muted,
                    modifier = Modifier.weight(1f),
                )
                PlayPrimaryButton(
                    text = primaryLabel,
                    onClick = onPrimaryClick,
                    enabled = primaryEnabled,
                )
            }
        }
    }
}

@Composable
private fun PlayQuizOptionButton(
    letter: String,
    option: PlayQuizOption,
    isSelected: Boolean,
    isSubmitted: Boolean,
    correctTag: String,
    wrongTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isCorrectShown = isSubmitted && option.isCorrect
    val isWrongChosen = isSubmitted && isSelected && !option.isCorrect

    val targetFill = when {
        isCorrectShown -> PlayroomColors.SuccessTint
        isWrongChosen -> PlayroomColors.ReviewTint
        !isSubmitted && isSelected -> PlayroomColors.TealTint
        else -> White
    }
    val targetBorder = when {
        isCorrectShown -> SuccessGreen
        isWrongChosen -> Review
        !isSubmitted && isSelected -> VillageTeal
        else -> PlayroomColors.Track
    }
    val circleFill = when {
        isCorrectShown -> SuccessGreenText
        isWrongChosen -> ReviewText
        !isSubmitted && isSelected -> VillageTeal
        else -> PlayroomColors.StickerLockedStart
    }
    val circleTextColor = if (isCorrectShown || isWrongChosen || (!isSubmitted && isSelected)) {
        White
    } else {
        Ink
    }

    val colorSpec = if (animationsDisabled) snap<Color>() else tween(160)
    val fill by animateColorAsState(targetFill, colorSpec, label = "optionFill")
    val border by animateColorAsState(targetBorder, colorSpec, label = "optionBorder")
    val optionScale by animateFloatAsState(
        targetValue = if (isPressed && !isSubmitted && !animationsDisabled) 0.97f else 1f,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "QuizOptionPress",
    )

    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .heightIn(min = 84.dp)
            .graphicsLayer {
                scaleX = optionScale
                scaleY = optionScale
            }
            .clip(shape)
            .background(fill)
            .border(3.dp, border, shape)
            .clickable(
                enabled = !isSubmitted,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .semantics { selected = isSelected }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(circleFill),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = letter,
                style = PlayType.Label.copy(fontSize = 18.sp, lineHeight = 24.sp),
                color = circleTextColor,
            )
        }
        Text(
            text = option.text,
            style = PlayType.Label.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = Ink,
            modifier = Modifier.weight(1f),
        )
        when {
            isCorrectShown -> Text(
                text = correctTag,
                style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = SuccessGreenText,
            )
            isWrongChosen -> Text(
                text = wrongTag,
                style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = ReviewText,
            )
        }
    }
}

@Composable
private fun PlayQuizMiloPanel(
    header: String,
    body: String,
    tone: PlayQuizBubbleTone,
    @DrawableRes mascotRes: Int?,
    readExplanationLabel: String,
    onReadExplanation: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val headerColor = when (tone) {
        PlayQuizBubbleTone.Neutral, PlayQuizBubbleTone.Hint -> VillageTeal
        PlayQuizBubbleTone.Correct -> SuccessGreenText
        PlayQuizBubbleTone.Wrong -> ReviewText
    }
    Column(
        modifier = modifier
            .shadow(
                elevation = 6.dp,
                shape = RoundedCornerShape(28.dp),
                ambientColor = Color(0x245C2E00),
                spotColor = Color(0x245C2E00),
            )
            .clip(RoundedCornerShape(28.dp))
            .background(Cream)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = Color(0x245C2E00),
                        spotColor = Color(0x245C2E00),
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(White)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = header,
                    style = PlayType.LabelS.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = headerColor,
                )
                Text(
                    text = body,
                    style = PlayType.Body.copy(fontSize = 17.sp, lineHeight = 25.sp),
                    color = Ink,
                )
                if (onReadExplanation != null) {
                    TextButton(
                        onClick = onReadExplanation,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) {
                        Text(
                            text = readExplanationLabel,
                            style = PlayType.LabelS,
                            color = VillageTeal,
                        )
                    }
                }
            }
            Canvas(
                modifier = Modifier
                    .padding(start = 46.dp)
                    .size(width = 28.dp, height = 16.dp),
            ) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width / 2f, size.height)
                    close()
                }
                drawPath(path = path, color = White)
            }
        }

        Spacer(Modifier.weight(1f))

        if (mascotRes != null) {
            Image(
                painter = painterResource(mascotRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(230.dp),
            )
        }
    }
}

@Composable
private fun PlayQuizCompactMiloStrip(
    header: String,
    body: String,
    tone: PlayQuizBubbleTone,
    @DrawableRes mascotRes: Int?,
    readExplanationLabel: String,
    onReadExplanation: (() -> Unit)?,
) {
    val headerColor = when (tone) {
        PlayQuizBubbleTone.Neutral, PlayQuizBubbleTone.Hint -> VillageTeal
        PlayQuizBubbleTone.Correct -> SuccessGreenText
        PlayQuizBubbleTone.Wrong -> ReviewText
    }
    CreamCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mascotRes != null) {
                Image(
                    painter = painterResource(mascotRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(72.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = header,
                    style = PlayType.LabelS.copy(fontSize = 15.sp),
                    color = headerColor,
                )
                Text(
                    text = body,
                    style = PlayType.Body,
                    color = Ink,
                )
                if (onReadExplanation != null) {
                    TextButton(
                        onClick = onReadExplanation,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) {
                        Text(
                            text = readExplanationLabel,
                            style = PlayType.LabelS,
                            color = VillageTeal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsTextColumn(
    title: String,
    scoreLine: String,
    rewardChips: List<String>,
    bodyNote: String?,
    isSaving: Boolean,
    savingText: String,
    saveErrorText: String?,
    retrySaveText: String,
    onRetrySave: (() -> Unit)?,
    primaryButtonText: String,
    onPrimaryClick: () -> Unit,
    secondaryButtonText: String?,
    onSecondaryClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SunshineGold),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = ResultsTrophyVector,
                contentDescription = null,
                modifier = Modifier.size(42.dp),
            )
        }

        Text(
            text = title,
            style = PlayType.Display.copy(fontSize = 40.sp, lineHeight = 46.sp),
            color = Ink,
            modifier = Modifier.semantics { heading() },
        )

        Text(
            text = scoreLine,
            style = PlayType.BodyL.copy(fontSize = 20.sp, lineHeight = 28.sp),
            color = PlayroomColors.Muted,
        )

        if (rewardChips.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rewardChips.forEach { chip ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PlayroomColors.GoldChip)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = chip,
                            style = PlayType.Label,
                            color = PlayroomColors.KeepsakeHeading,
                        )
                    }
                }
            }
        }

        if (!bodyNote.isNullOrBlank()) {
            Text(
                text = bodyNote,
                style = PlayType.Body,
                color = PlayroomColors.Muted,
            )
        }

        Spacer(Modifier.height(6.dp))

        when {
            isSaving -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Cream)
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 3.dp,
                        color = VillageTeal,
                        trackColor = PlayroomColors.Track,
                    )
                    Text(
                        text = savingText,
                        style = PlayType.Label.copy(fontSize = 17.sp, lineHeight = 22.sp),
                        color = Ink,
                    )
                }
            }

            !saveErrorText.isNullOrBlank() && onRetrySave != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(PlayroomColors.ReviewTint)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = saveErrorText,
                        style = PlayType.Label,
                        color = ReviewText,
                    )
                    PlayPrimaryButton(
                        text = retrySaveText,
                        onClick = onRetrySave,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            else -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayPrimaryButton(
                        text = primaryButtonText,
                        onClick = onPrimaryClick,
                    )
                    if (secondaryButtonText != null && onSecondaryClick != null) {
                        PlaySecondaryButton(
                            text = secondaryButtonText,
                            onClick = onSecondaryClick,
                        )
                    }
                }
            }
        }
    }
}

private val TrophyCupFill = Color(0xFFFFE5A1)

private val ResultsTrophyVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ResultsTrophy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(TrophyCupFill),
            stroke = SolidColor(PlayroomColors.KeepsakeHeading),
            strokeLineWidth = 2f,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(8f, 4f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(5f)
            arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -8f, dy1 = 0f)
            close()
        }
        path(
            stroke = SolidColor(PlayroomColors.KeepsakeHeading),
            strokeLineWidth = 2f,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(8f, 6f)
            horizontalLineTo(5f)
            arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = false, dx1 = 3f, dy1 = 4f)
            moveTo(16f, 6f)
            horizontalLineToRelative(3f)
            arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, dx1 = -3f, dy1 = 4f)
            moveTo(12f, 13f)
            verticalLineToRelative(4f)
            moveTo(9f, 20f)
            horizontalLineToRelative(6f)
            moveTo(10f, 17f)
            horizontalLineToRelative(4f)
        }
    }.build()
}

@Composable
private fun ResultsMascotBadge(
    @DrawableRes mascotRes: Int?,
    compact: Boolean = false,
) {
    val boxSize = if (compact) 160.dp else 240.dp
    val circleSize = if (compact) 140.dp else 210.dp
    Box(
        modifier = Modifier.size(boxSize),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = if (compact) 8.dp else 14.dp)
                .size(circleSize)
                .clip(CircleShape)
                .background(PlayroomColors.StickerWonEnd),
        )
        if (mascotRes != null) {
            Image(
                painter = painterResource(mascotRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(boxSize),
            )
        }
    }
}

/**
 * Shared Playroom gold-to-coral backdrop gradient (DESIGN.md §2.1).
 */
internal fun playroomBackdropBrush(): Brush = Brush.verticalGradient(
    0f to PlayroomColors.GoldTop,
    0.4f to PlayroomColors.GoldMid,
    1f to Coral,
)

/**
 * Splits a quiz prompt that contains a quoted sentence into (instruction, sentence).
 * Removes any "Read the sentence:" lead-in from the instruction (DESIGN.md §7.2).
 */
internal fun splitPromptAndSentence(prompt: String): Pair<String, String?> {
    val trimmed = prompt.trim()
    val quoteRegex = Regex("""(?:"([^"\n]{8,})"|'([^'\n]{8,})')""")
    val match = quoteRegex.find(trimmed) ?: return trimmed to null
    val sentence = (match.groupValues[1].ifEmpty { match.groupValues[2] }).trim()
    if (sentence.isBlank()) return trimmed to null

    val before = trimmed.substring(0, match.range.first)
        .replace(Regex("""(?i)read the sentence\s*:?\s*$"""), "")
        .trim()
    val after = trimmed.substring(match.range.last + 1).trim()
    val cleanedPrompt = listOf(before, after).filter { it.isNotBlank() }.joinToString(" ").trim()
    return cleanedPrompt to sentence
}

@Preview(name = "PlayQuizLayout - Question (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun PlayQuizLayoutQuestionPreview() {
    MaxinesWorldTheme {
        PlayQuizLayout(
            eyebrow = "MEMORY CHECK · ENGLISH",
            questionIndex = 2,
            totalQuestions = 5,
            prompt = "Choose the correct verb form to complete the sentence. Read the sentence: \"Maxine and Milo ___ to the library yesterday.\"",
            options = listOf(
                PlayQuizOption("a", "walk", false),
                PlayQuizOption("b", "walked", true),
                PlayQuizOption("c", "walks", false),
                PlayQuizOption("d", "walking", false),
            ),
            selectedOptionId = "b",
            isSubmitted = false,
            correctCount = 2,
            miloHeader = "Milo says",
            miloBody = "What do you remember from the video?",
            miloTone = PlayQuizBubbleTone.Neutral,
            onSelectOption = {},
            onCheckAnswer = {},
            onNextQuestion = {},
            onLeaveRequest = {},
            mascotRes = R.drawable.character_milo,
            onListen = {},
            onToggleHint = {},
        )
    }
}

@Preview(name = "PlayQuizLayout - Results (1200x800)", widthDp = 1200, heightDp = 800)
@Composable
private fun PlayQuizLayoutResultsPreview() {
    MaxinesWorldTheme {
        PlayQuizResultsLayout(
            eyebrow = "MEMORY CHECK · ENGLISH",
            totalSegments = 5,
            title = "Great job, Maxine!",
            scoreLine = "You scored 5 out of 5 correct.",
            primaryButtonText = "Done",
            onPrimaryClick = {},
            secondaryButtonText = "Try again",
            onSecondaryClick = {},
            starBalance = 245,
            mascotRes = R.drawable.character_milo,
            rewardChips = listOf("+5 stars"),
        )
    }
}
