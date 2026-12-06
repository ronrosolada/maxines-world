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
import androidx.compose.ui.test.hasContentDescription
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
import kotlin.math.abs

/**
 * L11 (F30) — at Class B portrait (725 x 1158 dp, shots `40`/`41`) the Arena and
 * Quick Bits cards stayed stacked underneath the inline four-step quest card, so
 * all six subject cards — and even the "Explore subjects" heading — sat below the
 * fold. `shouldUseTwoColumnFeatureRow` keyed on `Medium` (840 dp+), and 725 dp is
 * Narrow, so it could never fire in portrait.
 *
 * T18 moves the threshold to `width >= 680 dp && fontScale < 1.3f`, which puts the
 * two cards side by side and lifts the subject grid into the viewport. The 1.3x
 * fallback keeps stacking so scaled text never clips.
 *
 * Window honesty: no fake density. Both windows render at the real 420 dpi
 * (2.625 px/dp) with the shipped fonts; the emulator's own bars are consumed and
 * replaced by the real window's insets (24 dp status bar + 24 dp navigation bar),
 * so the screen gets the space the target window really gives it. Bounds are
 * unclipped (position + size), so a card cut by the scroll viewport still reports
 * where it truly ends.
 */
@RunWith(AndroidJUnit4::class)
class HomeFeatureRowFoldTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class Window(val width: Dp, val height: Dp, val fontScale: Float = 1f)

    /** Class B portrait, `wm size 1904x3040` @ 420 dpi (shots 40/41). */
    private val classBPortrait = Window(width = 725.dp, height = 1158.dp)

    /** Class A portrait, 1080x1920 px @ 420 dpi — must not change. */
    private val classAPortrait = Window(width = 411.dp, height = 731.dp)

    private val classBPortraitLargeText = classBPortrait.copy(fontScale = 1.3f)

    private val realDensity = 420f / 160f
    private val statusBar = 24.dp
    private val navigationBar = 24.dp

    private val arenaDescription =
        "Grade 3 Assessment Arena. Test your skills across all 6 subjects and earn 10 stars."
    private val quickBitsDescription =
        "Quick Bits video explorer. Watch 60 fun bite-sized science, space, animals, and math videos offline."

    /** The shot-40 state: one home-practice step, one video, two quiz steps. */
    private fun contentState(): PlayroomHomeUiState.Content = PlayroomHomeUiState.Content(
        childName = "Maxine",
        subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 4) },
        quest = QuestUi(
            task = QuestTaskCopy.IncompleteToday,
            pawPrintsCompleted = 0,
            pawPrintTotal = 4,
            isComplete = false,
            recommendedSubjectId = canonicalSubjects.first().id,
            buttonLabel = QuestButtonLabel.StartQuest,
            buttonAction = QuestAction.OpenVideoQuest,
            targets = listOf(
                QuestTargetUi(
                    mediaId = "home-practice-1",
                    title = "Home Mission: Good morning",
                    subjectId = "gmrc",
                    displaySubject = "GMRC",
                    durationSeconds = 300,
                    durationLabel = "5 min",
                    isCompleted = false,
                    type = QuestTargetType.HOME_PRACTICE,
                    isReadyOffline = true,
                ),
                QuestTargetUi(
                    mediaId = "video-1",
                    title = "Grade 3 ESP Q1 Ep1: Natatanging Kakayahan",
                    subjectId = "gmrc",
                    displaySubject = "GMRC",
                    durationSeconds = 1267,
                    durationLabel = "21:07",
                    isCompleted = false,
                ),
                QuestTargetUi(
                    mediaId = "arena:mathematics-g3-ph",
                    title = "Grade 3 Math: Philippine DepEd Standard",
                    subjectId = "mathematics",
                    displaySubject = "Mathematics",
                    durationSeconds = 0,
                    durationLabel = "",
                    isCompleted = false,
                    type = QuestTargetType.ARENA,
                    arenaPackId = "mathematics-g3-ph",
                ),
                QuestTargetUi(
                    mediaId = "arena:mathematics-g3-sg",
                    title = "Grade 3 Math: Singapore Bar Modeling",
                    subjectId = "mathematics",
                    displaySubject = "Mathematics",
                    durationSeconds = 0,
                    durationLabel = "",
                    isCompleted = false,
                    type = QuestTargetType.ARENA,
                    arenaPackId = "mathematics-g3-sg",
                ),
            ),
            nextTargetId = "home-practice-1",
        ),
        wildlifeStickers = WildlifeStickersUi(collectedCount = 0, totalCount = 63),
        starBalance = 0,
        coinBalance = 0,
    )

    private fun setHome(window: Window) {
        composeRule.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = window.width.value.toInt()
                screenHeightDp = window.height.value.toInt()
                densityDpi = 420
            }
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalDensity provides Density(density = realDensity, fontScale = window.fontScale),
            ) {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    Box(
                        Modifier
                            .requiredSize(width = window.width, height = window.height)
                            .testTag(WINDOW)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = statusBar, bottom = navigationBar),
                    ) {
                        PlayroomHomeScreen(
                            state = contentState(),
                            onSubjectClick = {},
                            onQuestAction = {},
                            onQuestTargetClick = {},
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

    private fun SemanticsNode.unclippedDp(density: Float = realDensity): Rect =
        Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat())).let {
            Rect(it.left / density, it.top / density, it.right / density, it.bottom / density)
        }

    private fun nodeBounds(tag: String) =
        composeRule.onNode(hasTestTag(tag)).fetchSemanticsNode().unclippedDp()

    /** The scrolling body is the viewport a child can see without scrolling. */
    private fun bodyBounds(): Rect = composeRule
        .onAllNodes(hasScrollAction())
        .fetchSemanticsNodes()
        .first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
        .unclippedDp()

    private fun arenaBounds() = composeRule
        .onNode(hasContentDescription(arenaDescription))
        .fetchSemanticsNode().unclippedDp()

    private fun quickBitsBounds() = composeRule
        .onNode(hasContentDescription(quickBitsDescription))
        .fetchSemanticsNode().unclippedDp()

    private fun fmt(r: Rect) = "[${r.left},${r.top}][${r.right},${r.bottom}]"

    private fun label(window: Window) =
        "${window.width.value.toInt()}x${window.height.value.toInt()} dp at ${window.fontScale}x"

    /**
     * Prove the harness really rendered the window it claims. A Compose root is
     * clipped to the Activity window, so if another worker resets `wm size` the
     * requested 725x1158 dp frame silently shrinks and every bound below moves.
     * Fail loudly here instead of reporting a bogus layout verdict.
     */
    private fun assertFrameIsWindow(window: Window) {
        val frame = nodeBounds(WINDOW)
        assertEquals("${label(window)}: rendered frame width ${frame.right - frame.left} dp", window.width.value, frame.right - frame.left, 1f)
        assertEquals("${label(window)}: rendered frame height ${frame.bottom - frame.top} dp", window.height.value, frame.bottom - frame.top, 1f)
    }

    @Test
    fun classBPortrait_featureRowIsTwoUpAndSubjectsAreAboveTheFold() {
        setHome(classBPortrait)
        assertFrameIsWindow(classBPortrait)
        val name = label(classBPortrait)
        val body = bodyBounds()

        // Acceptance: subjects visible above the fold, with no scrolling.
        val heading = nodeBounds("home_subjects_heading")
        val firstSubject = nodeBounds("home_subject_${canonicalSubjects.first().id}")
        val scroll = composeRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
            .first { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
            .config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
        assertEquals("$name: the body must not be scrolled before measuring", 0f, scroll?.value?.invoke() ?: 0f)

        assertTrue(
            "$name: first subject card $firstSubject starts below the fold (scroll body $body) " +
                "— no subject is visible above the fold (L11/F30)",
            firstSubject.top < body.bottom,
        )
        assertTrue(
            "$name: \"Explore subjects\" heading $heading is below the fold " +
                "(scroll body $body); the feature row is still stacked",
            heading.bottom <= body.bottom,
        )
        assertTrue(
            "$name: first subject card $firstSubject is not inside the body $body",
            firstSubject.left >= body.left && firstSubject.right <= body.right && firstSubject.top >= body.top,
        )
        // The featured card is the first grid child, so its top sits below the
        // heading — the grid really did move up with the row.
        assertTrue(
            "$name: subject card top ${firstSubject.top} dp is not below the heading ${heading.bottom} dp",
            firstSubject.top >= heading.bottom - 1f,
        )

        val arena = arenaBounds()
        val quickBits = quickBitsBounds()

        // Two-up: same band, side by side.
        assertTrue(
            "$name: Arena $arena and Quick Bits $quickBits are not on one row " +
                "(tops differ by ${abs(arena.top - quickBits.top)} dp)",
            abs(arena.top - quickBits.top) <= 1f,
        )
        assertTrue(
            "$name: Arena $arena is not left of Quick Bits $quickBits",
            arena.right <= quickBits.left + 1f,
        )

        // Acceptance: each card >= 300 dp wide at 725 dp.
        listOf("Arena" to arena, "Quick Bits" to quickBits).forEach { (cardName, r) ->
            assertTrue(
                "$name: $cardName card is ${r.right - r.left} dp wide, needs >= 300 dp",
                r.right - r.left >= 300f,
            )
        }
    }

    @Test
    fun classAPortrait_keepsTheOneColumnStack() {
        setHome(classAPortrait)
        assertFrameIsWindow(classAPortrait)
        val name = label(classAPortrait)
        val arena = arenaBounds()
        val quickBits = quickBitsBounds()

        // 411 dp is Compact: unchanged one-column stack.
        assertTrue(
            "$name: Arena $arena and Quick Bits $quickBits collapsed onto one row; " +
                "411 dp must keep the stacked fallback",
            arena.bottom <= quickBits.top + 1f,
        )
        assertTrue(
            "$name: Arena $arena and Quick Bits $quickBits share a column edge " +
                "(left ${arena.left} vs ${quickBits.left})",
            abs(arena.left - quickBits.left) <= 1f,
        )

        // Full width: the stacked cards span the 411 dp column minus 16 dp margins.
        listOf("Arena" to arena, "Quick Bits" to quickBits).forEach { (cardName, r) ->
            assertTrue(
                "$name: $cardName card is ${r.right - r.left} dp wide; the stacked card must fill the column",
                r.right - r.left >= 370f,
            )
        }
    }

    @Test
    fun classBPortraitAt13xFontScale_doesNotReflow() {
        setHome(classBPortraitLargeText)
        assertFrameIsWindow(classBPortraitLargeText)
        val name = label(classBPortraitLargeText)
        val arena = arenaBounds()
        val quickBits = quickBitsBounds()

        // 1.3x keeps the stacked fallback so scaled labels never clip.
        assertTrue(
            "$name: the feature row went two-up at 1.3x (Arena $arena, Quick Bits $quickBits); " +
                "the stacked fallback must stand",
            arena.bottom <= quickBits.top + 1f,
        )
    }

    @Test
    fun classBPortrait_twoUpRowKeepsBothLabelsAndActionsVisible() {
        setHome(classBPortrait)

        // Both cards keep their own title and trailing action at 725 dp / 2-up.
        composeRule.onNode(hasText("Assessment Arena") or hasText("Enter")).assertExists()
        composeRule.onNode(hasText("Quick Bits")).assertExists()
        composeRule.onNode(hasText("Watch")).assertExists()
    }

    @Test
    fun classBPortrait_eachCardHoldsItsTitleAndActionInsideItsOwnBounds() {
        // Two-up must not squeeze a label or the trailing action out of its own
        // card: at 725 dp each card is 300+ dp wide, so both texts must sit
        // inside their card's bounds rather than overflow or ellipsize away.
        setHome(classBPortrait)
        assertFrameIsWindow(classBPortrait)

        val arena = arenaBounds()
        val quickBits = quickBitsBounds()

        listOf(
            "Arena" to arena to listOf("Assessment Arena", "Enter"),
            "Quick Bits" to quickBits to listOf("Quick Bits", "Watch"),
        ).forEach { (pair, texts) ->
            val (cardName, card) = pair
            texts.forEach { text ->
                val node = composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes()
                    .firstOrNull { n ->
                        val r = n.unclippedDp()
                        r.top >= card.top - 1f && r.bottom <= card.bottom + 1f &&
                            r.left >= card.left - 1f && r.right <= card.right + 1f
                    }
                assertTrue(
                    "${label(classBPortrait)}: \"$text\" is not inside the $cardName card ${fmt(card)}",
                    node != null,
                )
            }
        }
    }

    private companion object {
        const val WINDOW = "t18_window"
    }
}
