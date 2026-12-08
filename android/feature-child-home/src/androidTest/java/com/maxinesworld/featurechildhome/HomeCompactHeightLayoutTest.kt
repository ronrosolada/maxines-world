package com.maxinesworld.featurechildhome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * F01 / L03 — on a 731x411 dp landscape phone the pinned header plus the pinned
 * bottom nav leave the scroll body roughly 325 px tall (of 1080 px), so the quest
 * card and its CTA fall below the fold. T03 recovers the viewport with the nav
 * rail and an inline header.
 *
 * All figures here are dp; the capture set in the plan is in physical pixels at
 * 420 dpi (2.625 px/dp), so "body >= 800 px" is "body >= 305 dp" and the
 * 411 dp window is 1080 px.
 */
class HomeCompactHeightLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun contentState(): PlayroomHomeUiState.Content = PlayroomHomeUiState.Content(
        childName = "Maxine",
        subjects = canonicalSubjects,
        quest = QuestUi(
            task = QuestTaskCopy.IncompleteToday,
            pawPrintsCompleted = 0,
            pawPrintTotal = 4,
            isComplete = false,
            recommendedSubjectId = canonicalSubjects.first().id,
            buttonLabel = QuestButtonLabel.StartQuest,
            buttonAction = QuestAction.OpenVideoQuest,
            targets = (1..4).map { step ->
                QuestTargetUi(
                    mediaId = "target-$step",
                    title = "Learning adventure $step",
                    subjectId = "mathematics",
                    displaySubject = "Mathematics",
                    durationSeconds = 180,
                    durationLabel = "3 min",
                    isCompleted = false,
                    isReadyOffline = true,
                )
            },
            nextTargetId = "target-1",
        ),
        wildlifeStickers = WildlifeStickersUi(collectedCount = 0, totalCount = 0),
        starBalance = 12,
        coinBalance = 4,
        sanctuary = SanctuaryUi(
            nextPiece = SanctuaryPieceUi(
                id = "sunny-meadow",
                name = "Sunny Meadow",
                description = "A bright place for Milo's friends.",
                iconKey = "meadow",
            ),
        ),
    )

    private fun setHome(
        width: Dp,
        height: Dp,
        state: PlayroomHomeUiState = contentState(),
        onQuestTargetClick: (QuestTargetUi) -> Unit = {},
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                // 1 px per dp so every assertion below reads in dp directly.
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(width = width, height = height)) {
                        PlayroomHomeScreen(
                            state = state,
                            onSubjectClick = {},
                            onQuestAction = {},
                            onQuestTargetClick = onQuestTargetClick,
                            onHomeClick = {},
                            onCollectionClick = {},
                            onParentsClick = {},
                            onTreatShopClick = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun bodyBounds() = composeRule
        .onNode(hasScrollAction() and !hasAnyDescendant(hasTestTag(PlayroomHomeTestTags.SelectedNavigation)))
        .getUnclippedBoundsInRoot()

    @Test
    fun shortLandscapeBodyKeepsMostOfTheViewport() {
        setHome(width = 731.dp, height = 411.dp)

        val body = bodyBounds()
        val contractFloor = 411f * 0.55f // 226 dp = 594 px
        val planFloor = 800f / 2.625f // plan acceptance: 800 px of a 1080 px window

        assertTrue(
            "scroll body is ${(body.bottom - body.top).value} dp of a 411 dp window (needs >= $contractFloor dp; " +
                "source F01/L03)",
            (body.bottom - body.top).value >= contractFloor,
        )
        assertTrue(
            "scroll body is ${(body.bottom - body.top).value} dp; the plan's 800 px of 1080 px is $planFloor dp",
            (body.bottom - body.top).value >= planFloor,
        )
    }

    @Test
    fun shortLandscapeUsesNavRailWithoutPinnedHeaderOrBottomBar() {
        setHome(width = 731.dp, height = 411.dp)

        // The rail is the wide-window container; the bottom bar must be absent.
        // (Both containers legitimately carry the Sanctuary destination, so
        // destination presence alone cannot identify the rail.)
        composeRule.onNodeWithTag(PlayroomHomeTestTags.SelectedNavigation).assertIsDisplayed()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.NavRail).assertIsDisplayed()
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.BottomNav).assertCountEquals(0)
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.Sanctuary).assertCountEquals(1)

        // Rail + inline header: the body spans the window minus the rail
        // column's 14 dp vertical padding. A pinned header or bottom bar would
        // subtract ~90-160 dp.
        val body = bodyBounds()
        assertTrue(
            "body top ${body.top.value} / bottom ${body.bottom.value} in a 411 dp window",
            body.top.value <= 15f && body.bottom.value >= 411f - 15f,
        )
    }

    @Test
    fun shortLandscapeShowsTheWholeQuestCardIncludingItsCta() {
        setHome(width = 731.dp, height = 411.dp)

        assertMissionAboveFold("Start quest")
        composeRule.onNodeWithText("See steps").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Today’s quest steps").assertIsDisplayed()
    }

    @Test
    fun shortLandscapeOfflineMissionRetainsFullSizeCaregiverControl() {
        val state = contentState()
        val quest = state.quest.copy(targets = state.quest.targets.mapIndexed { i, target ->
            if (i == 3) target.copy(type = QuestTargetType.HOME_PRACTICE) else target
        })
        setHome(731.dp, 411.dp, state.copy(offline = true, quest = quest))

        composeRule.onNodeWithText("You’re offline. Saved lessons still work").assertIsDisplayed()
        assertMissionAboveFold("Grown-up: hold to confirm")
    }

    private fun assertMissionAboveFold(ctaLabel: String) {
        // No scroll or click before measuring: partially displayed nodes alone do not prove fit.
        val card = composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest)
        val cta = composeRule.onNode((hasText(ctaLabel) or hasContentDescription(ctaLabel)) and hasClickAction())
        val body = bodyBounds()
        assertInside(card.getUnclippedBoundsInRoot(), body, "Initial mission card")
        card.assertIsDisplayed()
        cta.assertIsDisplayed()
        val action = cta.getUnclippedBoundsInRoot()
        assertInside(action, card.getUnclippedBoundsInRoot(), "Mission CTA")
        assertTrue("CTA shrank: $action", action.bottom - action.top >= 65.dp)
    }

    @Test
    fun shortLandscapeLoadingStateFitsWithoutClipping() {
        setHome(width = 731.dp, height = 411.dp, state = PlayroomHomeUiState.Loading)

        val skeleton = composeRule.onNodeWithTag(PlayroomHomeTestTags.LoadingCard)
        skeleton.assertIsDisplayed()
        assertInside(skeleton.getUnclippedBoundsInRoot(), bodyBounds(), "Initial loading card")
        composeRule.onNodeWithText("Loading your adventures…").assertIsDisplayed()
        composeRule.onNodeWithText("Getting your adventures ready.").assertIsDisplayed()
    }

    // R8: the mandatory 2x2 matrix — offline banner on/off x video-only/mixed
    // target list. Every cell must keep the whole initial mission card, its CTA
    // and a >=65 dp caregiver control inside the first fold, and the caregiver
    // hold must advance exactly one paw without moving the card.
    private fun assertCompactMissionCell(offline: Boolean, mixed: Boolean) {
        val base = contentState()
        val quest = if (mixed) {
            base.quest.copy(targets = base.quest.targets.mapIndexed { i, target ->
                if (i == 3) target.copy(type = QuestTargetType.HOME_PRACTICE) else target
            })
        } else {
            base.quest
        }
        var confirmations = 0
        setHome(
            width = 731.dp,
            height = 411.dp,
            state = base.copy(offline = offline, quest = quest),
            onQuestTargetClick = { confirmations++ },
        )
        val offlineChip = "You’re offline. Saved lessons still work"
        if (offline) {
            composeRule.onNodeWithText(offlineChip).assertIsDisplayed()
        } else {
            composeRule.onAllNodesWithText(offlineChip).assertCountEquals(0)
        }
        assertMissionAboveFold(if (mixed) "Grown-up: hold to confirm" else "Start quest")
        if (mixed) {
            val cardBefore = composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest)
                .getUnclippedBoundsInRoot()
            val hold = composeRule.onNodeWithText("Grown-up: hold to confirm")
            val holdBounds = hold.getUnclippedBoundsInRoot()
            assertTrue(
                "caregiver control is ${holdBounds.bottom - holdBounds.top} dp tall, needs >= 65 dp",
                holdBounds.bottom - holdBounds.top >= 65.dp,
            )
            // Hold long enough to confirm exactly once (main clock controls the
            // 1500 ms safety interval, not wall time).
            composeRule.mainClock.autoAdvance = false
            hold.performTouchInput { down(center) }
            composeRule.mainClock.advanceTimeBy(1_700)
            hold.performTouchInput { up() }
            composeRule.mainClock.advanceTimeBy(100)
            composeRule.mainClock.autoAdvance = true
            composeRule.waitForIdle()
            assertEquals(1, confirmations)
            // Release/cancel before the interval stays at zero further confirms.
            hold.performTouchInput {
                down(center)
                advanceEventTime(400)
                up()
            }
            composeRule.waitForIdle()
            assertEquals("a cancelled hold must not confirm again", 1, confirmations)
            val cardAfter = composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest)
                .getUnclippedBoundsInRoot()
            assertEquals("hold must not move the card", cardBefore, cardAfter)
        }
    }

    @Test
    fun compactOnlineVideoOnlyMissionFitsTheFirstFold() = assertCompactMissionCell(offline = false, mixed = false)

    @Test
    fun compactOnlineMixedMissionFitsTheFirstFold() = assertCompactMissionCell(offline = false, mixed = true)

    @Test
    fun compactOfflineVideoOnlyMissionFitsTheFirstFold() = assertCompactMissionCell(offline = true, mixed = false)

    @Test
    fun compactOfflineMixedMissionFitsTheFirstFold() = assertCompactMissionCell(offline = true, mixed = true)

    @Test
    fun compactOfflineRepresentativeHomePhraseFitsTheFirstFold() {
        // Ron's representative structural fixture: a resolver-shaped
        // home-phrase target with the Filipino greeting title. The caregiver
        // column must carry the whole phrase and its hold control in the fold.
        val base = contentState()
        val quest = base.quest.copy(targets = base.quest.targets.mapIndexed { i, target ->
            if (i == 3) target.copy(
                type = QuestTargetType.HOME_PRACTICE,
                title = "Misyong Pantahanan: Magandang umaga po",
                subjectId = "filipino",
                displaySubject = "Filipino",
            ) else target
        })
        var confirmations = 0
        setHome(
            width = 731.dp,
            height = 411.dp,
            state = base.copy(offline = true, quest = quest),
            onQuestTargetClick = { confirmations++ },
        )
        composeRule.onNodeWithText("You’re offline. Saved lessons still work").assertIsDisplayed()
        assertMissionAboveFold("Grown-up: hold to confirm")
        composeRule.onNodeWithText("Misyong Pantahanan: Magandang umaga po").assertIsDisplayed()
        val hold = composeRule.onNodeWithText("Grown-up: hold to confirm").assertIsDisplayed()
        assertTrue(
            "representative caregiver control is not full size",
            hold.getUnclippedBoundsInRoot().bottom - hold.getUnclippedBoundsInRoot().top >= 65.dp,
        )
        composeRule.mainClock.autoAdvance = false
        hold.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1_700)
        hold.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(1, confirmations)
    }

    private fun assertInside(inner: DpRect, outer: DpRect, label: String) {
        assertTrue(
            "$label $inner is not completely inside $outer",
            inner.left >= outer.left && inner.top >= outer.top &&
                inner.right <= outer.right && inner.bottom <= outer.bottom &&
                inner.right > inner.left && inner.bottom > inner.top,
        )
    }

    @Test
    fun narrowShortWindowKeepsBottomNavAndScrollsTheHeaderInline() {
        setHome(width = 500.dp, height = 460.dp)

        // No rail below 600 dp, and the bottom nav still owns navigation. Both
        // containers carry the Sanctuary destination, so identify the container
        // itself instead of inferring it from a destination's presence.
        composeRule.onNodeWithTag(PlayroomHomeTestTags.BottomNav).assertIsDisplayed()
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.NavRail).assertCountEquals(0)
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Parents).assertIsDisplayed()

        val body = bodyBounds()
        assertTrue(
            "scroll body is ${(body.bottom - body.top).value} dp of a 460 dp window (needs >= 253 dp)",
            (body.bottom - body.top).value >= 460f * 0.55f,
        )

        // The header now scrolls with the body, so it starts at the body top
        // instead of sitting above it.
        val greeting = composeRule.onNodeWithText("Hi, Maxine!").getUnclippedBoundsInRoot()
        assertTrue(
            "header top ${greeting.top.value} dp is above the scroll body top ${body.top.value} dp; " +
                "the header is still pinned",
            greeting.top.value >= body.top.value - 1f && greeting.bottom.value <= body.bottom.value,
        )
    }

    @Test
    fun shortLandscapeSanctuaryPreviewIsReachableInsideTheRecoveredViewport() {
        setHome(width = 731.dp, height = 411.dp)

        val board = composeRule.onNodeWithContentDescription("Sanctuary board.", substring = true)
        board.performScrollTo().assertIsDisplayed()
        val bounds = board.getUnclippedBoundsInRoot()
        assertInside(bounds, bodyBounds(), "Complete sanctuary board after scrolling")
        // T17: Home previews next + 2 upcoming plots (no padlock wall), 3 across at >= 600 dp.
        assertTrue(
            "Expected no locked cells after T17",
            composeRule.onAllNodes(hasContentDescription("locked place.", substring = true))
                .fetchSemanticsNodes().isEmpty(),
        )
        val teasers = composeRule.onAllNodes(hasContentDescription("Coming soon:", substring = true))
            .fetchSemanticsNodes().size
        assertTrue("Expected 2 upcoming teasers (plus the next reward), found $teasers", teasers == 2)
        val next = composeRule.onNodeWithContentDescription(
            "Next reward: ${com.maxinesworld.featurerewards.SanctuaryCatalog.pieces.first().name}.",
            substring = true,
        )
        next.assertIsDisplayed()
        val cellBounds = listOf(next.getUnclippedBoundsInRoot()) +
            (0 until teasers).map { i ->
                composeRule.onAllNodes(hasContentDescription("Coming soon:", substring = true))[i]
                    .assertIsDisplayed().getUnclippedBoundsInRoot()
            }
        cellBounds.forEachIndexed { i, b -> assertInside(b, bounds, "Preview cell $i") }
        val rows = cellBounds.groupBy { it.top }.values.map { row -> row.map { it.left }.distinct().size }
        assertTrue("Expected one row of three distinct columns, found $rows", rows == listOf(3))
    }

    @Test
    fun portraitWindowKeepsPinnedHeaderAndBottomNav() {
        setHome(width = 725.dp, height = 1158.dp)

        // Portrait is Narrow (725 dp) and tall, so T03 must not touch it: the
        // nav stays a bottom bar and the header stays pinned above the body.
        // Assert the bottom-bar container, never the absence of a destination
        // the rail and the bottom bar both legitimately own.
        composeRule.onNodeWithTag(PlayroomHomeTestTags.BottomNav).assertIsDisplayed()
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.NavRail).assertCountEquals(0)
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Parents).assertIsDisplayed()

        val body = bodyBounds()
        assertTrue(
            "portrait scroll body is ${(body.bottom - body.top).value} dp of 1158 dp",
            (body.bottom - body.top).value > 700f,
        )
        val greeting = composeRule.onNodeWithText("Hi, Maxine!").getUnclippedBoundsInRoot()
        assertTrue(
            "portrait header top ${greeting.top.value} dp is below the body top ${body.top.value} dp; " +
                "the header was unpinned in a tall window",
            greeting.top.value < body.top.value,
        )
    }

    @Test
    fun tallLandscapeRailKeepsTheSideBySideHeader() {
        setHome(width = 1158.dp, height = 725.dp)

        // 725 dp tall is not compact height, so T03 must only add the rail here:
        // pills stay on the greeting row instead of stacking under it.
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Sanctuary).assertIsDisplayed()
        val greeting = composeRule.onNodeWithText(", Maxine", substring = true)
            .getUnclippedBoundsInRoot()
        val stars = composeRule.onNodeWithText("12 stars", substring = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "pills (left ${stars.left.value} dp) are not on the greeting row " +
                "(greeting right ${greeting.right.value} dp, bottom ${greeting.bottom.value} dp)",
            stars.left.value >= greeting.right.value - 1f &&
                stars.top.value < greeting.bottom.value,
        )
    }

    @Test
    fun shortPostInsetLandscapeRailFitsAllFourDestinationsWithinBounds() {
        setHome(width = 731.dp, height = 360.dp)

        val viewport = DpRect(left = 0.dp, top = 0.dp, right = 731.dp, bottom = 360.dp)
        listOf(
            PlayroomHomeTestTags.SelectedNavigation,
            PlayroomHomeTestTags.Collection,
            PlayroomHomeTestTags.Sanctuary,
            PlayroomHomeTestTags.Parents,
        ).forEach { tag ->
            val item = composeRule.onNodeWithTag(tag)
            item.assertIsDisplayed()
            assertInside(item.getUnclippedBoundsInRoot(), viewport, "Rail item $tag")
        }
    }
}
