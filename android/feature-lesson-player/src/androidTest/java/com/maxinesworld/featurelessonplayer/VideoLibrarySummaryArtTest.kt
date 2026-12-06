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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.MediaAssessment
import com.maxinesworld.coremodel.MediaAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L24 (F06, V4) — shot `33`: in the split-pane Lessons view the 136 dp subject
 * art plus the 28 sp title pushed the memory-check tip past the summary card's
 * bottom border, and the same illustration was repeated in the Up Next stage.
 * T13 swaps the split-pane art for the 64 dp emblem header and tightens the
 * spacing on short windows.
 *
 * Window honesty: real density (420 dpi = 2.625 px/dp), the window width/height
 * set in LocalConfiguration, the emulator's own safe-drawing insets consumed and
 * the real bars of shot 33 supplied as padding: 63 px status (24 dp) and 84 px
 * navigation (32 dp) at 3040x1904 px / 420 dpi.
 */
@RunWith(AndroidJUnit4::class)
class VideoLibrarySummaryArtTest {

    @get:Rule
    val compose = createComposeRule()

    private val realDensity = 420f / 160f
    private val statusBar = 24.dp
    private val gestureBar = 32.dp

    /**
     * Shot 33's dump (ui-audit/xml/t12-33-1158x725-splitpane.xml) has 57 px = 21.7 dp
     * label lines where fontScale 1 lays out 18.7 dp: a 1.15 text scale, still
     * below the 1.3 split-pane cut-off.
     */
    private val SHOT_33_FONT_SCALE = 1.15f

    private fun item(ep: Int, title: String, secs: Int, passed: Boolean = false, locked: Boolean = false, saved: Boolean = true) =
        VideoLibraryItemUi(
            asset = MediaAsset(
                mediaId = "fil-ep-$ep",
                title = "Filipino Q1 Ep$ep: $title",
                file = "ep$ep.mp4",
                sha256 = "",
                sizeBytes = 10_000_000L,
                durationSeconds = secs,
                width = 1280,
                height = 720,
                subjectId = "filipino",
                quarter = 1,
                episodeNumber = ep,
                assessment = MediaAssessment(questionCount = 5, passingCorrectCount = 4),
            ),
            localPath = if (saved) "/tmp/ep$ep.mp4" else null,
            isPassed = passed,
            isLocked = locked,
        )

    /** Shot-33 fixture: Filipino Q1, 100 lessons, nothing saved yet, so "Save all (100)" shows. */
    private val state = VideoLibraryUiState(
        isLoading = false,
        filterSubjectId = "filipino",
        upcomingItems = (1..100).map { ep ->
            item(ep, "Aralin $ep", 1350, locked = ep > 1, saved = false)
        },
    )

    private fun setLessons(width: Dp, height: Dp, fontScale: Float = 1f) {
        compose.setContent {
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
                screenHeightDp = (height - statusBar - gestureBar).value.toInt()
            }
            CompositionLocalProvider(
                LocalConfiguration provides window,
                LocalDensity provides Density(density = realDensity, fontScale = fontScale),
            ) {
                MaxinesWorldTheme {
                    Box(
                        Modifier
                            .requiredSize(width = width, height = height)
                            .consumeWindowInsets(WindowInsets.safeDrawing)
                            .padding(top = statusBar, bottom = gestureBar),
                    ) {
                        VideoLibraryContent(
                            state = state,
                            subjectArtRes = null,
                            mascotRes = null,
                            starBalance = 240,
                            onDownload = {},
                            onDownloadAll = {},
                            onPlay = {},
                            onStopPlaying = {},
                            onVideoCompleted = {},
                            onOpenAssessment = {},
                            onSelectAssessmentOption = {},
                            onCheckAssessmentAnswer = {},
                            onNextAssessmentQuestion = {},
                            onCloseAssessment = {},
                            onRestartAssessment = {},
                            onRetryAssessmentClaim = {},
                            onStickerRevealShown = {},
                            onOpenFieldGuide = {},
                            onRetry = {},
                            onBack = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Unclipped bounds: a node scrolled out of its container reports where it really is. */
    private fun dp(n: SemanticsNode): Rect {
        val p = n.positionInRoot
        return Rect(p.x / realDensity, p.y / realDensity, (p.x + n.size.width) / realDensity, (p.y + n.size.height) / realDensity)
    }

    private fun fmt(r: Rect) = "[%.1f,%.1f][%.1f,%.1f] dp".format(r.left, r.top, r.right, r.bottom)

    private fun inside(inner: Rect, outer: Rect) =
        inner.top >= outer.top - 0.5f && inner.bottom <= outer.bottom + 0.5f &&
            inner.left >= outer.left - 0.5f && inner.right <= outer.right + 0.5f

    private val summaryProgress = hasText("0 of 100 lessons done")
    private val tip = hasText("After each video", substring = true)

    /** The tip must sit inside [container] with no scroll performed. */
    private fun assertTipVisibleIn(label: String, container: Rect) {
        val tips = compose.onAllNodes(tip).fetchSemanticsNodes()
        assertEquals("$label: exactly one tip composed", 1, tips.size)
        val t = dp(tips.single())
        println("T13-MEASURE $label tip=${fmt(t)} container=${fmt(container)}")
        assertTrue(
            "$label: memory-check tip ${fmt(t)} is clipped by its container ${fmt(container)}",
            inside(t, container),
        )
    }

    @Test
    fun tipFullyVisibleInSplitPaneAt1158x725() {
        setLessons(width = 1158.dp, height = 725.dp, fontScale = SHOT_33_FONT_SCALE)
        // The summary column is the scroll container that holds the progress text.
        val card = compose.onNode(hasScrollAction() and hasAnyDescendant(summaryProgress)).fetchSemanticsNode()
        assertTipVisibleIn("1158x725 split pane", dp(card))
    }

    @Test
    fun splitPaneUsesCompactEmblemNotLargeArt() {
        setLessons(width = 1158.dp, height = 725.dp)
        val art = compose.onAllNodes(hasTestTag(SUMMARY_ART_TAG)).fetchSemanticsNodes()
        assertEquals("1158x725 split pane: one summary art container", 1, art.size)
        val b = dp(art.single())
        assertTrue(
            "1158x725 split pane: summary art ${fmt(b)} must be the 64 dp emblem, not a large illustration",
            b.height <= 64.5f && b.width <= 64.5f,
        )
    }

    @Test
    fun tipFullyVisibleAt725PortraitAfterShowMore() {
        setLessons(width = 725.dp, height = 1158.dp)
        compose.onNode(hasText("Show more")).performClick()
        compose.waitForIdle()
        val list = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        assertTipVisibleIn("725x1158 portrait", dp(list))
    }
}
