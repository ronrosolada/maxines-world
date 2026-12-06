package com.maxinesworld.featurechildhome

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TodayQuestCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun questTargetOfflineReadinessDefaultsToFalseAndPreservesExplicitTrue() {
        assertFalse(videoTarget().isReadyOffline)
        assertTrue(videoTarget(isReadyOffline = true).isReadyOffline)
    }

    @Test
    fun readyIncompleteVideoShowsOfflineBadgeAndQuestTargetSemantics() {
        setCard(targets = listOf(videoTarget(isReadyOffline = true)))

        composeRule.onNodeWithText("Offline", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription(
            "Quest target: Science: Living Things · 02:00",
        ).assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun videoWithoutOfflineReadinessDoesNotShowOfflineBadge() {
        setCard(targets = listOf(videoTarget(isReadyOffline = false)))

        composeRule.onNodeWithText("Offline", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun completedReadyVideoHidesOfflineBadgeAndAnnouncesDoneState() {
        setCard(targets = listOf(videoTarget(isCompleted = true, isReadyOffline = true)))

        composeRule.onNodeWithText("Offline", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Quest target done: Living Things · 02:00",
        ).assertIsDisplayed()
    }

    @Test
    fun arenaTargetUsesQuizSemanticsAndShowsOfflineBadgeWhenReady() {
        setCard(targets = listOf(arenaTarget(isReadyOffline = true)))

        composeRule.onNodeWithText("Offline", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Quiz").assertExists()
        composeRule.onNodeWithContentDescription(
            "Quiz target: Grade 3 Science Challenge",
        ).assertIsDisplayed()
    }

    @Test
    fun completedArenaUsesQuizDoneSemanticsAndHidesOfflineBadge() {
        setCard(targets = listOf(arenaTarget(isCompleted = true, isReadyOffline = true)))

        composeRule.onNodeWithText("Offline", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Quiz target done: Grade 3 Science Challenge",
        ).assertIsDisplayed()
    }

    @Test
    fun targetClickReturnsTheExactSelectedTargetWithoutInvokingQuestAction() {
        val first = videoTarget(mediaId = "science-one", title = "Living Things")
        val second = videoTarget(mediaId = "science-two", title = "Habitats")
        val clickedTargets = mutableListOf<QuestTargetUi>()
        val actions = mutableListOf<QuestAction>()
        setCard(
            targets = listOf(first, second),
            onQuestAction = { actions += it },
            onQuestTargetClick = { clickedTargets += it },
        )

        composeRule.onNodeWithContentDescription(
            "Quest target: Science: Habitats · 02:00",
        ).performClick()

        composeRule.runOnIdle {
            assertEquals(1, clickedTargets.size)
            assertSame(second, clickedTargets.single())
            assertTrue(actions.isEmpty())
        }
    }

    @Test
    fun wholeCardClickDispatchesConfiguredCompletionActionOnce() {
        val actions = mutableListOf<QuestAction>()
        setCard(
            quest = quest(
                isComplete = true,
                completed = 3,
                buttonLabel = QuestButtonLabel.OpenSanctuary,
                buttonAction = QuestAction.ViewReward,
            ),
            onQuestAction = { actions += it },
        )

        composeRule.onNodeWithContentDescription(
            "Today's mission. 3 of 3 complete",
        ).assertHasClickAction().performClick()

        composeRule.runOnIdle { assertEquals(listOf(QuestAction.ViewReward), actions) }
        composeRule.onNodeWithText("Reward earned: a sanctuary piece + 5-minute play break").assertIsDisplayed()
    }

    @Test
    fun visibleCallToActionDispatchesConfiguredActionOnce() {
        val actions = mutableListOf<QuestAction>()
        setCard(
            quest = quest(buttonLabel = QuestButtonLabel.Retry, buttonAction = QuestAction.RetryMission),
            onQuestAction = { actions += it },
        )

        composeRule.onNodeWithContentDescription("Today's mission. 1 of 3 complete")
            .assertHasClickAction()
            .performClick()

        composeRule.runOnIdle { assertEquals(listOf(QuestAction.RetryMission), actions) }
    }

    @Test
    fun mixedQuestKeepsChildPrimaryAndCardEnabledBeforeCaregiverHold() {
        val child = videoTarget()
        val clicked = mutableListOf<QuestTargetUi>()
        setCard(targets = listOf(homePhraseTarget(), child), onQuestTargetClick = { clicked += it })

        composeRule.onNodeWithContentDescription("Today's mission. 1 of 3 complete")
            .assertIsEnabled().performClick()
        composeRule.onNodeWithText("Continue").assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(listOf(child, child), clicked) }
        composeRule.onNodeWithText("Grown-up: hold to confirm").assertIsDisplayed()
        composeRule.onNodeWithText(homePhraseTarget().title).assertIsDisplayed()
    }

    @Test
    fun seeStepsHasAReal48dpLayoutTarget() {
        setCard(targets = listOf(homePhraseTarget(), videoTarget()))
        composeRule.onNodeWithText("See steps").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun homePhraseRequiresAHoldAndAShortTapNeverConfirms() {
        val target = homePhraseTarget()
        val confirmed = mutableListOf<QuestTargetUi>()
        setCard(targets = listOf(target), onQuestTargetClick = { confirmed += it })

        val button = composeRule.onNodeWithText("Grown-up: hold to confirm")
        button.assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Today's mission. 1 of 3 complete")
            .assertIsNotEnabled()

        button.performTouchInput {
            down(center)
            advanceEventTime(400)
            up()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertTrue(confirmed.isEmpty()) }
    }

    @Test
    fun homePhraseHoldConfirmsExactlyOnce() {
        val target = homePhraseTarget()
        val confirmed = mutableListOf<QuestTargetUi>()
        setCard(targets = listOf(target), onQuestTargetClick = { confirmed += it })

        composeRule.mainClock.autoAdvance = false
        val button = composeRule.onNodeWithText("Grown-up: hold to confirm")
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1_700)
        button.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(100)

        composeRule.runOnIdle {
            assertEquals(1, confirmed.size)
            assertSame(target, confirmed.single())
        }
    }

    @Test
    fun mixedQuestHoldCancelEdgeTapsAndAccessibleConfirmPreserveCaregiverGate() {
        val reduceMotion = androidx.compose.runtime.mutableStateOf(false)
        val target = homePhraseTarget()
        val confirmed = mutableListOf<QuestTargetUi>()
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled provides reduceMotion.value,
            ) {
                TodayQuestCard(quest(targets = listOf(target, videoTarget())), {}, {
                    if (it.type == QuestTargetType.HOME_PRACTICE) confirmed += it
                })
            }
        }
        listOf(false, true).forEach { reduced ->
            composeRule.runOnIdle { reduceMotion.value = reduced }
            val button = composeRule.onNodeWithContentDescription("Grown-up: hold to confirm", useUnmergedTree = true)
            button.performTouchInput {
                down(center)
                advanceEventTime(500)
                cancel()
            }
            button.performTouchInput { click(androidx.compose.ui.geometry.Offset(1f, 1f)) }
            button.performTouchInput { click(androidx.compose.ui.geometry.Offset(width - 1f, height - 1f)) }
            composeRule.runOnIdle { assertEquals(if (reduced) 1 else 0, confirmed.size) }
            // The semantic OnClick remains the explicit screen-reader confirmation.
            button.assertHasClickAction().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
            composeRule.runOnIdle { assertEquals(if (reduced) 2 else 1, confirmed.size) }
        }
    }

    @Test
    fun parentPreviewRetainsItsRewardAnnouncementAndAction() {
        setCard(quest = quest().copy(task = QuestTaskCopy.ParentMode, godModeEnabled = true))
        composeRule.onNodeWithContentDescription(
            "Parent mode: Playground and all rewards unlocked", useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun unavailableRetainsRetryAndItsRewardAnnouncement() {
        setCard(quest = quest(buttonLabel = QuestButtonLabel.Retry,
            buttonAction = QuestAction.RetryMission).copy(task = QuestTaskCopy.Unavailable))
        composeRule.onNodeWithContentDescription(
            "Video mission unavailable until the video catalog is ready", useUnmergedTree = true,
        ).assertExists()
        composeRule.onNodeWithText("Try again").assertHasClickAction()
    }

    private fun setCard(
        quest: QuestUi = quest(),
        targets: List<QuestTargetUi> = quest.targets,
        onQuestAction: (QuestAction) -> Unit = {},
        onQuestTargetClick: (QuestTargetUi) -> Unit = {},
    ) {
        composeRule.setContent {
            TodayQuestCard(
                quest = quest.copy(targets = targets),
                onQuestAction = onQuestAction,
                onQuestTargetClick = onQuestTargetClick,
            )
        }
        // Target rows now live in See steps; retain all original row assertions.
        if (targets.isNotEmpty() && targets.none { it.type == QuestTargetType.HOME_PRACTICE }) {
            composeRule.onNodeWithText("See steps").performClick()
        }
    }

    private fun quest(
        isComplete: Boolean = false,
        completed: Int = 1,
        buttonLabel: QuestButtonLabel = QuestButtonLabel.Continue,
        buttonAction: QuestAction = QuestAction.Continue,
        targets: List<QuestTargetUi> = emptyList(),
    ) = QuestUi(
        task = if (isComplete) QuestTaskCopy.CompleteToday else QuestTaskCopy.IncompleteToday,
        pawPrintsCompleted = completed,
        pawPrintTotal = 3,
        isComplete = isComplete,
        buttonLabel = buttonLabel,
        buttonAction = buttonAction,
        targets = targets,
    )

    private fun videoTarget(
        mediaId: String = "science-video",
        title: String = "Living Things",
        isCompleted: Boolean = false,
        isReadyOffline: Boolean = false,
    ) = QuestTargetUi(
        mediaId = mediaId,
        title = title,
        subjectId = "science",
        displaySubject = "Science",
        durationSeconds = 120,
        durationLabel = "02:00",
        isCompleted = isCompleted,
        isReadyOffline = isReadyOffline,
    )

    private fun homePhraseTarget(
        isCompleted: Boolean = false,
    ) = QuestTargetUi(
        mediaId = "home-phrase:halo",
        title = "Say “Magandang umaga” to a grown-up",
        subjectId = "home",
        displaySubject = "Home",
        durationSeconds = 0,
        durationLabel = "",
        isCompleted = isCompleted,
        type = QuestTargetType.HOME_PRACTICE,
    )

    private fun arenaTarget(
        isCompleted: Boolean = false,
        isReadyOffline: Boolean = false,
    ) = QuestTargetUi(
        mediaId = "arena:science-g3",
        title = "Grade 3 Science Challenge",
        subjectId = "science",
        displaySubject = "Science",
        durationSeconds = 0,
        durationLabel = "",
        isCompleted = isCompleted,
        type = QuestTargetType.ARENA,
        arenaPackId = "science-g3",
        isReadyOffline = isReadyOffline,
    )
}
