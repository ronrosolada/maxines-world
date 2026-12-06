package com.maxinesworld.app

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L16 (F28, V7) — at Class-A portrait (411 dp) the 34 sp `PlayTopBar` title broke
 * "Assessment Arena" mid-word as "Assessmen / t Arena". T07 adds a 26 sp compact
 * title below 600 dp, with maxLines = 2 + ellipsis as a floor.
 *
 * Every case uses the shipped Baloo 2 font, the Class-A density (420 dpi = 2.625)
 * and the real right-hand slot of the screen it stands for.
 */
@RunWith(AndroidJUnit4::class)
class PlayTopBarCompactTitleTest {

    @get:Rule
    val compose = createComposeRule()

    private val classADensity = 420f / 160f

    private fun setBar(
        title: String,
        width: Dp,
        horizontalPad: Dp = 0.dp,
        fontScale: Float = 1f,
        right: (@Composable () -> Unit)?,
    ) {
        compose.setContent {
            // PlayTopBar keys on the window width (LocalConfiguration), so the
            // emulator's own 1524 dp window is replaced by the class under test.
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
            }
            CompositionLocalProvider(
                LocalConfiguration provides window,
                LocalDensity provides Density(density = classADensity, fontScale = fontScale),
            ) {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    Box(
                        Modifier
                            .requiredWidth(width)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(horizontal = horizontalPad),
                    ) {
                        PlayTopBar(
                            title = title,
                            eyebrow = "Eyebrow",
                            onBack = {},
                            right = right,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The bar has exactly one heading: the title (possibly shortened on a word boundary). */
    @Suppress("UNUSED_PARAMETER")
    private fun titleLayout(title: String): TextLayoutResult {
        val node = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** Lines (as rendered) of the title, so a failure message shows the break. */
    private fun lines(layout: TextLayoutResult): List<String> {
        val text = layout.layoutInput.text.text
        val rows = (0 until layout.lineCount).map { line ->
            text.substring(layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true))
        }
        val budgetDp = layout.layoutInput.constraints.maxWidth / classADensity
        val widths = (0 until layout.lineCount).map { "%.0f".format(layout.getLineRight(it) / classADensity) }
        return rows + "line widths $widths dp" + "title budget ${"%.0f".format(budgetDp)} dp"
    }

    private fun assertSingleLine(title: String) {
        val layout = titleLayout(title)
        assertEquals(
            "\"$title\" must render on one line at 411 dp, got ${lines(layout)} " +
                "at ${layout.layoutInput.style.fontSize} (L16)",
            1,
            layout.lineCount,
        )
    }

    /** Every soft wrap must land on a space: no "Assessmen / t Arena". */
    private fun assertNoMidWordBreak(title: String) {
        val layout = titleLayout(title)
        val text = layout.layoutInput.text.text
        for (line in 0 until layout.lineCount - 1) {
            if (layout.isLineEllipsized(line)) continue
            val end = layout.getLineEnd(line)
            val breaksOnSpace = end in 1..text.length &&
                (text[end - 1] == ' ' || end < text.length && text[end] == ' ')
            assertTrue(
                "\"$title\" breaks mid-word: ${lines(layout)} (L16)",
                breaksOnSpace,
            )
        }
    }

    /**
     * A title that does not fit two lines may only be cut after a whole word:
     * "Makabansa · Bayan at…", never "Bayan at Kult…".
     */
    private fun assertFitsOrEllipsizesOnAWord(title: String) {
        val layout = titleLayout(title)
        val shown = layout.layoutInput.text.text
        assertTrue("at most two lines, got ${lines(layout)}", layout.lineCount <= 2)
        assertTrue("\"$title\" overflows: ${lines(layout)} (L16)", !layout.hasVisualOverflow)
        if (shown != title) {
            val kept = shown.removeSuffix("\u2026")
            assertTrue(
                "\"$title\" shortened mid-word to \"$shown\" (L16)",
                shown.endsWith("\u2026") && title.startsWith(kept) && title[kept.length] == ' ',
            )
            compose.onNode(hasContentDescription(title)).assertExists()
        }
    }

    private val arenaRight: @Composable () -> Unit = { StarsPill(starBalance = 120, label = "120 stars") }
    private val collectionRight: @Composable () -> Unit = {
        StatusChip(text = "12 / 40", kind = StatusChipKind.Reward)
    }

    /**
     * At 26 sp "Assessment Arena" is ~219 dp wide and the Arena's stars pill leaves
     * the title ~193 dp at 411 dp, so one line is not reachable with the planned
     * token. The bar on its own fits it on one line; with the pill it must wrap
     * cleanly as "Assessment / Arena" (F28 verify), never "Assessmen / t Arena".
     */
    @Test
    fun assessmentArenaTitleIsOneLineAt411dp() {
        setBar("Assessment Arena", width = 411.dp, right = null)
        assertSingleLine("Assessment Arena")
        assertEquals(26.sp, titleLayout("Assessment Arena").layoutInput.style.fontSize)
    }

    @Test
    fun assessmentArenaWithStarsPillWrapsBetweenWordsAt411dp() {
        setBar("Assessment Arena", width = 411.dp, right = arenaRight)
        val layout = titleLayout("Assessment Arena")
        assertEquals(26.sp, layout.layoutInput.style.fontSize)
        assertTrue("at most two lines, got ${lines(layout)}", layout.lineCount <= 2)
        assertNoMidWordBreak("Assessment Arena")
    }

    @Test
    fun wildlifeFieldGuideTitleIsOneLineAt411dp() {
        setBar("Wildlife Field Guide", width = 411.dp, right = collectionRight)
        assertSingleLine("Wildlife Field Guide")
    }

    /** The Arena hub pads 16 dp each side below 600 dp. */
    @Test
    fun arenaTitleNeverBreaksMidWordInsideTheScreenPadding() {
        setBar("Assessment Arena", width = 411.dp, horizontalPad = 16.dp, right = arenaRight)
        assertNoMidWordBreak("Assessment Arena")
    }

    /** The field guide pads 32 dp each side at every width. */
    @Test
    fun collectionTitleNeverBreaksMidWordInsideTheScreenPadding() {
        setBar("Wildlife Field Guide", width = 411.dp, horizontalPad = 32.dp, right = collectionRight)
        assertNoMidWordBreak("Wildlife Field Guide")
    }

    /** Lessons with a subject filter: the longest shipped Lessons title. */
    @Test
    fun lessonsSubjectTitleNeverBreaksMidWord() {
        val title = "Makabansa · Bayan at Kultura"
        setBar(title, width = 411.dp, horizontalPad = 16.dp, right = arenaRight)
        assertNoMidWordBreak(title)
        assertFitsOrEllipsizesOnAWord(title)
    }

    /** Filipino copy fits or wraps/ellipsizes on a word boundary. */
    @Test
    fun filipinoJournalTitleNeverBreaksMidWord() {
        setBar("Talaan ng Ranger", width = 411.dp, horizontalPad = 16.dp, right = arenaRight)
        assertNoMidWordBreak("Talaan ng Ranger")
        assertFitsOrEllipsizesOnAWord("Talaan ng Ranger")
    }

    /**
     * Compact applies on width only: 1.3x font keeps the 26 sp token (no extra
     * shrink) and the 2-line floor holds. "Assessment" alone is wider than the
     * title slot at 1.3x, so word boundaries there are out of T07's scope.
     */
    @Test
    fun largeFontScaleKeepsCompactTokenAndTwoLineFloor() {
        setBar("Assessment Arena", width = 411.dp, horizontalPad = 16.dp, fontScale = 1.3f, right = arenaRight)
        val layout = titleLayout("Assessment Arena")
        assertEquals(26.sp, layout.layoutInput.style.fontSize)
        assertTrue("at most two lines, got ${lines(layout)}", layout.lineCount <= 2)
    }

    @Test
    fun wideWindowKeepsThe34spScreenTitle() {
        setBar("Assessment Arena", width = 731.dp, horizontalPad = 16.dp, right = arenaRight)
        val layout = titleLayout("Assessment Arena")
        assertEquals(34.sp, layout.layoutInput.style.fontSize)
        assertEquals(1, layout.lineCount)
    }
}
