package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import java.io.File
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
                            onQuestTargetClick = {},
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

    private fun bodyBounds() = composeRule.onNode(hasScrollAction()).getUnclippedBoundsInRoot()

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

        // The selected-navigation tag exists only on the rail item; the bottom
        // bar has no selected item and no Sanctuary destination.
        composeRule.onNodeWithTag(PlayroomHomeTestTags.SelectedNavigation).assertIsDisplayed()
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

        // No rail below 600 dp (the rail is the only Sanctuary destination), and
        // the bottom nav still owns navigation.
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.Sanctuary).assertCountEquals(0)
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
        val cells = (composeRule.onAllNodes(hasContentDescription("locked place.", substring = true))
            .fetchSemanticsNodes().size)
        assertTrue("Expected 11 locked cells (plus the next reward), found $cells", cells == 11)
        val pieces = com.maxinesworld.featurerewards.SanctuaryCatalog.pieces.take(12)
        val rows = pieces.mapIndexed { i, piece ->
            val label = if (i == 0) "Next reward: ${piece.name}." else "${piece.name}, locked place."
            val cell = composeRule.onNodeWithContentDescription(label, substring = true)
            cell.assertIsDisplayed()
            cell.getUnclippedBoundsInRoot().also { assertInside(it, bounds, piece.name) }
        }.groupBy { it.top }.values.map { row -> row.map { it.left }.distinct().size }
        capture("t03-landscape-board", 731.dp, 411.dp)
        assertTrue("Expected three rows of four distinct columns, found $rows", rows == listOf(4, 4, 4))
    }

    @Test
    fun portraitWindowKeepsPinnedHeaderAndBottomNav() {
        setHome(width = 725.dp, height = 1158.dp)

        // Portrait is Narrow (725 dp) and tall, so T03 must not touch it: the
        // nav stays a bottom bar and the header stays pinned above the body.
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.Sanctuary).assertCountEquals(0)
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
    fun landscapeContentCapture() {
        setHome(width = 731.dp, height = 411.dp)
        capture("t03-landscape-content", 731.dp, 411.dp)
    }

    @Test
    fun landscapeLoadingCapture() {
        setHome(width = 731.dp, height = 411.dp, state = PlayroomHomeUiState.Loading)
        capture("t03-landscape-loading", 731.dp, 411.dp)
    }

    @Test
    fun portraitContentCapture() {
        setHome(width = 725.dp, height = 1158.dp)
        capture("t03-portrait-content", 725.dp, 1158.dp)
    }

    @Test
    fun phonePortraitCapture() {
        setHome(width = 411.dp, height = 731.dp)
        capture("t03-phone-portrait", 411.dp, 731.dp)
    }

    private fun capture(name: String, width: Dp, height: Dp) {
        val image = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertTrue(
            "$name is ${image.width}x${image.height} px, expected ${width.value}x${height.value}",
            image.width == width.value.toInt() && image.height == height.value.toInt(),
        )
        val dir = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getExternalFilesDir(null)
            ?: File("/sdcard")
        val out = File(dir, "$name.png")
        out.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("T03_SCREENSHOT=${out.absolutePath}")
    }
}
