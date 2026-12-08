package com.maxinesworld.featurelessonplayer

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.AssessmentPackMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L13 (F07) — shot `19`: at 731x411 dp the Arena hub keeps a horizontally
 * scrolling tab strip that clips `"Makaba..."` (the sixth tab, GMRC, is fully
 * off-screen) and stacks full-height portrait cards so only one card header is
 * above the fold. T11 renders six equal compact tabs from 600 dp and a 2-column
 * pack grid there, and leaves the 3-column Wide layout at 1158 dp alone.
 *
 * Window honesty: the 731x411 dp and 1158x725 dp windows are the classes under
 * test. The density is the real Class-A 420 dpi when the host can fit the widest
 * window, otherwise the largest density that still fits 1158 dp inside the host
 * (the API 34 runner is 1600 px wide), so the dp layout is measured instead of
 * a clipped or centred one. The emulator's own safe-drawing insets are consumed
 * and the real 24 dp status bar plus 24 dp gesture bar are padded back
 * explicitly. No fake-density inset space.
 */
@RunWith(AndroidJUnit4::class)
class AssessmentArenaResponsiveHubTest {

    @get:Rule
    val compose = createComposeRule()

    private val hostMetrics =
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext.resources.displayMetrics
    private val realDensity = minOf(
        420f / 160f,
        hostMetrics.widthPixels / 1158f,
        hostMetrics.heightPixels / 725f,
    )
    private val statusBar = 24.dp
    private val gestureBar = 24.dp

    private fun pack(id: String, curriculum: String, name: String, title: String) = AssessmentPackMetadata(
        id = id,
        subjectId = "mathematics",
        curriculum = curriculum,
        curriculumName = name,
        flagEmoji = "",
        title = title,
        description = "Numbers to 10,000, multi-digit operations, fractions, and currency.",
        badgeKey = "badge_math_$curriculum",
        questionCount = 10,
        passingCount = 8,
        file = "assessment-packs/$id.json",
    )

    /** The shot-19 shape: three maths packs for the selected subject. */
    private val state = AssessmentArenaUiState(
        isLoading = false,
        selectedSubjectId = "mathematics",
        packs = listOf(
            pack("math-g3-ph", "ph", "Philippine DepEd", "Grade 3 Math: Philippine DepEd Standard"),
            pack("math-g3-sg", "sg", "Singapore MOE", "Grade 3 Math: Singapore Bar Modeling"),
            pack("math-g3-us", "us", "US Common Core", "Grade 3 Math: Common Core Standard"),
        ),
    )

    private val labels = listOf(
        "Mathematics", "English", "Science", "Filipino", "Makabansa", "GMRC",
    )

    /**
     * The compact two-column strip draws a short label (the full name stays the
     * content description), so a label node is matched on either form.
     */
    private val shortLabels = mapOf("Mathematics" to "Math")

    /**
     * The rendered label node. `shortLabels` maps the full name to the form the
     * compact strip actually draws, so try the short form first.
     */
    private fun labelNode(label: String): SemanticsNodeInteraction {
        val forms = listOfNotNull(shortLabels[label], label).distinct()
        val matcher = forms.map { hasText(it) }.reduce { a, b -> a or b }
        val nodes = compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("\"$label\" must render exactly one label node (tried $forms), got ${nodes.size}", 1, nodes.size)
        return compose.onAllNodes(matcher, useUnmergedTree = true)[0]
    }

    private fun tabNode(label: String): SemanticsNodeInteraction {
        // Legacy tabs merge their label text but have no explicit content description.
        val matcher = hasContentDescription(label) or hasText(label)
        val nodes = compose.onAllNodes(matcher).fetchSemanticsNodes()
        assertEquals("the \"$label\" tab must be present", 1, nodes.size)
        return compose.onAllNodes(matcher)[0]
    }

    private fun setArena(width: Dp, height: Dp) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).single()
            activity.actionBar?.hide()
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        }
        compose.setContent {
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
                screenHeightDp = (height - statusBar - gestureBar).value.toInt()
            }
            CompositionLocalProvider(
                LocalConfiguration provides window,
                LocalDensity provides Density(density = realDensity, fontScale = 1f),
            ) {
                MaxinesWorldTheme {
                    Box(
                        Modifier
                            .requiredSize(width = width, height = height)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = statusBar, bottom = gestureBar),
                    ) {
                        AssessmentArenaScreen(
                            state = state,
                            onBack = {},
                            onSelectSubject = {},
                            onSelectCurriculum = {},
                            onStartQuiz = {},
                            onSelectOption = {},
                            onToggleHint = {},
                            onSubmitAnswer = {},
                            onNextQuestion = {},
                            onRestartQuiz = {},
                            onExitQuiz = {},
                            onDismissCelebration = {},
                            onRetryClaim = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun boundsDp(node: SemanticsNodeInteraction): Rect {
        val n = node.fetchSemanticsNode()
        val p = n.positionInRoot
        return Rect(
            p.x / realDensity,
            p.y / realDensity,
            (p.x + n.size.width) / realDensity,
            (p.y + n.size.height) / realDensity,
        )
    }

    private fun fmt(r: Rect) = "[%.1f,%.1f][%.1f,%.1f] dp".format(r.left, r.top, r.right, r.bottom)

    private fun layoutOf(label: String): TextLayoutResult {
        val node = labelNode(label).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** Each of the six labels renders whole: one line, nothing ellipsized, tab inside the window. */
    private fun assertEveryTabReadable(label: String, windowWidth: Dp) {
        val layout = layoutOf(label)
        val ellipsized = (0 until layout.lineCount).filter { layout.isLineEllipsized(it) }
        val shown = layout.layoutInput.text.text
        assertTrue(
            "$label is ellipsized (L13/F07): \"$shown\" lines ${ellipsized.size} " +
                "size ${layout.size.width / realDensity}x${layout.size.height / realDensity} dp " +
                "tab ${fmt(boundsDp(tabNode(label)))}",
            ellipsized.isEmpty(),
        )
        assertTrue(
            "$label must render its whole label, not a prefix: $shown",
            shown in listOfNotNull(shortLabels[label], label),
        )
        assertEquals("$label must stay on one line (L13/F07)", 1, layout.lineCount)
        val tab = boundsDp(tabNode(label))
        assertTrue(
            "$label tab $tab runs past the ${windowWidth.value.toInt()} dp window (L13/F07)",
            tab.left >= 0f && tab.right <= windowWidth.value + 0.5f,
        )
    }

    /** The scrollable that contains the packs (the tab strip is a horizontal scroll with no pack). */
    private fun packViewport(): Rect {
        val n = compose.onNode(
            hasScrollAction() and hasAnyDescendant(hasText("Grade 3 Math: Philippine DepEd Standard")),
        ).fetchSemanticsNode()
        val p = n.positionInRoot
        return Rect(
            p.x / realDensity,
            p.y / realDensity,
            (p.x + n.size.width) / realDensity,
            (p.y + n.size.height) / realDensity,
        )
    }

    private fun assertFirstPackFullyVisible(label: String) {
        val viewport = packViewport()
        val card = boundsDp(compose.onNode(hasTestTag("arena-pack-math-g3-ph"), useUnmergedTree = true))
        assertTrue("$label: card must have nonzero bounds $card", card.width > 0 && card.height > 0)
        assertTrue(
            "$label: whole first card ${fmt(card)} must fit viewport ${fmt(viewport)}",
            card.top >= viewport.top - 0.5f && card.bottom <= viewport.bottom + 0.5f &&
                card.left >= viewport.left - 0.5f && card.right <= viewport.right + 0.5f,
        )
    }

    /** Opt-in capture hook: the host sets wm size/density and dumps UI bounds while this is idle. */
    @Test
    fun captureHubWhenRequested() {
        val args = androidx.test.platform.app.InstrumentationRegistry.getArguments()
        val width = args.getString("captureWidth")?.toIntOrNull() ?: return
        val height = args.getString("captureHeight")!!.toInt()
        setArena(width.dp, height.dp)
        Thread.sleep(20_000)
    }

    @Test
    fun allSixTabsRenderWithoutEllipsisAt731() {
        setArena(width = 731.dp, height = 411.dp)
        labels.forEach { assertEveryTabReadable(it, windowWidth = 731.dp) }
    }

    @Test
    fun firstPackCardIsFullyVisibleAt731() {
        setArena(width = 731.dp, height = 411.dp)
        assertFirstPackFullyVisible("731x411 dp")
    }

    @Test
    fun packCardsAreTwoColumnsAt731() {
        setArena(width = 731.dp, height = 411.dp)
        val ph = boundsDp(compose.onNode(hasText("Grade 3 Math: Philippine DepEd Standard")))
        val sg = boundsDp(compose.onNode(hasText("Grade 3 Math: Singapore Bar Modeling")))
        assertEquals(
            "first two packs must sit side by side at 731 dp (L13/F07), got ${
                fmt(ph)
            } and ${fmt(sg)}",
            ph.top,
            sg.top,
            1f,
        )
        assertTrue("second pack ${fmt(sg)} must be right of the first ${fmt(ph)}", sg.left >= ph.right)
    }

    @Test
    fun allSixTabsRenderWithoutEllipsisAt1158() {
        setArena(width = 1158.dp, height = 725.dp)
        labels.forEach { assertEveryTabReadable(it, windowWidth = 1158.dp) }
    }

    @Test
    fun wideLayoutKeepsThreeColumnsAt1158() {
        setArena(width = 1158.dp, height = 725.dp)
        val rects = listOf(
            "Philippine DepEd" to boundsDp(compose.onNode(hasText("Grade 3 Math: Philippine DepEd Standard"))),
            "Singapore MOE" to boundsDp(compose.onNode(hasText("Grade 3 Math: Singapore Bar Modeling"))),
            "US Common Core" to boundsDp(compose.onNode(hasText("Grade 3 Math: Common Core Standard"))),
        )
        for (i in 0 until rects.lastIndex) {
            assertEquals(
                "${rects[i].first} ${fmt(rects[i].second)} and ${rects[i + 1].first} ${
                    fmt(rects[i + 1].second)
                } must share a row at 1158 dp",
                rects[i].second.top,
                rects[i + 1].second.top,
                1f,
            )
            assertTrue(
                "${rects[i + 1].first} must be right of ${rects[i].first}",
                rects[i + 1].second.left >= rects[i].second.right,
            )
        }
        // Three cards, so all three CTA buttons are reachable without scrolling.
        assertEquals(3, compose.onAllNodesWithText("Take quiz").fetchSemanticsNodes().size)
    }
}
