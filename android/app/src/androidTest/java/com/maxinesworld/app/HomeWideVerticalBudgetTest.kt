package com.maxinesworld.app

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurechildhome.PlayroomHomeScreen
import com.maxinesworld.featurechildhome.PlayroomHomeUiState
import com.maxinesworld.featurechildhome.QuestAction
import com.maxinesworld.featurechildhome.QuestButtonLabel
import com.maxinesworld.featurechildhome.QuestTargetType
import com.maxinesworld.featurechildhome.QuestTargetUi
import com.maxinesworld.featurechildhome.QuestTaskCopy
import com.maxinesworld.featurechildhome.QuestUi
import com.maxinesworld.featurechildhome.WildlifeStickersUi
import com.maxinesworld.featurechildhome.canonicalSubjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * L08 (F05, F11, V11): wide Home at Class-C landscape. At 1280 x 720 dp the six
 * subject cards' progress rows ("Not started") sat under the taskbar (shot 23);
 * at 1158 x 725 dp they must stay clear as well (shot 30).
 *
 * The harness reproduces the real windows instead of a 1x density. Each window
 * is rendered at its own density with the shipped fonts. The emulator's own bars
 * are consumed and replaced by the real window's insets:
 *  - status bar 24 dp (`dumpsys window` on emulator-5556: [0,0][1920,36] @ 240 dpi,
 *    [0,0][3040,63] @ 420 dpi);
 *  - the pinned large-screen taskbar from the audit captures, 60 dp: shot 23 is
 *    1920x1080 px @ 240 dpi with the dock from y = 990 px (90 px = 60 dp); shot 30
 *    is the Y700 (3040x1904 px @ 420 dpi) downscaled to 1920x1200, dock from
 *    y = 1101 px (99 px x 1.583 = 157 px = 60 dp). The emulator's transient
 *    gesture taskbar (32 dp) and its 3-button bar (56 dp) are both shorter, so
 *    60 dp is the binding case.
 * So taskbarTop = 660 dp at 1280 x 720 and 665.3 dp at 1158 x 725.
 * Bounds are unclipped (position + size), so a card cut off by the scroll
 * viewport still reports where it really ends.
 */
@RunWith(AndroidJUnit4::class)
class HomeWideVerticalBudgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class Window(val widthPx: Int, val heightPx: Int, val dpi: Int) {
        val density: Float get() = dpi / 160f
        val width: Dp get() = (widthPx / density).dp
        val height: Dp get() = (heightPx / density).dp
    }

    private val classCReference = Window(widthPx = 1920, heightPx = 1080, dpi = 240) // 1280 x 720 dp
    private val classCDevice = Window(widthPx = 3040, heightPx = 1904, dpi = 420) // 1158 x 725 dp

    private val statusBar = 24.dp
    private val taskbar = 60.dp

    /** The shot-23 state: a home-practice step, so the quest shows the caregiver hold control. */
    private fun contentState(): PlayroomHomeUiState.Content = PlayroomHomeUiState.Content(
        childName = "Maxine",
        subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 12) },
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
                    type = if (step == 1) QuestTargetType.HOME_PRACTICE else QuestTargetType.VIDEO,
                )
            },
            nextTargetId = "target-1",
        ),
        wildlifeStickers = WildlifeStickersUi(collectedCount = 0, totalCount = 63),
        starBalance = 0,
    )

    private fun setHome(
        window: Window,
        state: PlayroomHomeUiState = contentState(),
        onTarget: (QuestTargetUi) -> Unit = {},
    ) {
        composeRule.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = window.width.value.toInt()
                screenHeightDp = window.height.value.toInt()
                densityDpi = window.dpi
            }
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalDensity provides Density(density = window.density, fontScale = 1f),
            ) {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    Box(
                        Modifier
                            .requiredSize(width = window.width, height = window.height)
                            .testTag(WINDOW)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = statusBar, bottom = taskbar),
                    ) {
                        PlayroomHomeScreen(
                            state = state,
                            onSubjectClick = {},
                            onQuestAction = {},
                            onQuestTargetClick = onTarget,
                            onHomeClick = {},
                            onCollectionClick = {},
                            onParentsClick = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun SemanticsNode.unclippedDp(density: Float): Rect =
        Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat())).let {
            Rect(it.left / density, it.top / density, it.right / density, it.bottom / density)
        }

    private fun assertSixCardsClearTheTaskbar(
        window: Window,
        state: PlayroomHomeUiState.Content = contentState(),
    ) {
        setHome(window, state)
        val d = window.density
        val frame = composeRule.onNode(hasTestTag(WINDOW)).fetchSemanticsNode().unclippedDp(d)
        assertEquals("exact test frame width", window.width.value, frame.width, 0.5f)
        assertEquals("exact test frame height", window.height.value, frame.height, 0.5f)
        val taskbarTop = frame.bottom - taskbar.value
        val label = "${window.width.value.toInt()}x${window.height.value.toInt()} dp"

        val cards = canonicalSubjects.map { subject ->
            subject.id to composeRule.onNode(hasTestTag("home_subject_${subject.id}"))
                .fetchSemanticsNode().unclippedDp(d)
        }
        android.util.Log.i("HomeWideBudget", "$label: frame=$frame taskbarTop=$taskbarTop cards=$cards")
        cards.forEach { (id, card) ->
            assertTrue(
                "$label: $id card bottom ${card.bottom} dp is not above taskbarTop $taskbarTop dp " +
                    "(window top ${frame.top}, card $card)",
                card.bottom < taskbarTop,
            )
        }

        // The progress caption itself ("Not started") ends above the taskbar.
        val captions = composeRule.onAllNodes(hasText("Not started"), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("$label: one Not started caption per card", 6, captions.size)
        captions.forEach { caption ->
            val b = caption.unclippedDp(d)
            assertTrue("$label: Not started caption $b ends at/under taskbarTop $taskbarTop", b.bottom < taskbarTop)
        }

        // Zero scroll and an intact header: the body has not scrolled and the
        // weekday eyebrow sits fully below the status bar.
        val body = composeRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
            .first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
        val scroll = body.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
        assertEquals("$label: body must not be scrolled", 0f, scroll?.value?.invoke() ?: 0f)
        val weekday = LocalDate.now().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
            .uppercase(Locale.getDefault())
        val sunday = composeRule.onNode(hasText(weekday), useUnmergedTree = true)
            .fetchSemanticsNode().unclippedDp(d)
        assertTrue(
            "$label: weekday eyebrow $sunday is not fully below the status bar (top ${frame.top + statusBar.value})",
            sunday.top >= frame.top + statusBar.value - 0.5f,
        )
    }

    @Test
    fun classCReference1280x720_allSixCardsClearTheTaskbar() = assertSixCardsClearTheTaskbar(classCReference)

    @Test
    fun classCDevice1158x725_allSixCardsClearTheTaskbar() = assertSixCardsClearTheTaskbar(classCDevice)

    private fun productionState(caregiver: Boolean): PlayroomHomeUiState.Content {
        val state = contentState()
        return state.copy(quest = state.quest.copy(targets = state.quest.targets.mapIndexed { index, target ->
            target.copy(
                title = if (index == 0 && caregiver) "Practise at home: Tell a grown-up three kind things you can do today"
                    else "Mathematics: Comparing numbers up to 1,000",
                type = if (index == 0 && caregiver) QuestTargetType.HOME_PRACTICE else QuestTargetType.VIDEO,
            )
        }))
    }

    @Test fun reference_productionMixedPending() =
        assertSixCardsClearTheTaskbar(classCReference, productionState(true))

    @Test fun device_productionMixedPending() =
        assertSixCardsClearTheTaskbar(classCDevice, productionState(true))

    @Test fun reference_noCaregiver() =
        assertSixCardsClearTheTaskbar(classCReference, productionState(false))

    @Test fun device_noCaregiver() =
        assertSixCardsClearTheTaskbar(classCDevice, productionState(false))

    private fun assertWideControls(window: Window) {
        val state = productionState(true)
        val clicked = mutableListOf<QuestTargetUi>()
        setHome(window, state) { clicked += it }
        composeRule.onNode(hasText("Start quest")).assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(listOf(state.quest.targets[1]), clicked) }
        val steps = composeRule.onNode(hasText("See steps"))
        steps.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNode(hasText("Close")).performClick()
        val hold = composeRule.onNode(hasText("Grown-up: hold to confirm"))
        hold.assertIsDisplayed().assertHeightIsAtLeast(65.dp)
        hold.performTouchInput {
            down(center)
            advanceEventTime(400)
            up()
        }
        composeRule.runOnIdle { assertEquals(1, clicked.size) }
        composeRule.mainClock.autoAdvance = false
        hold.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(1700)
        hold.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.runOnIdle { assertEquals(listOf(state.quest.targets[1], state.quest.targets[0]), clicked) }
    }

    @Test fun reference_wideControlsRemainReachable() = assertWideControls(classCReference)
    @Test fun device_wideControlsRemainReachable() = assertWideControls(classCDevice)

    private companion object {
        const val WINDOW = "t10_window"
    }
}
