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
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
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
 * L12 (F31) — shot `03`: in the stacked (non-wide) Lessons view the
 * SubjectSummaryCard filled the 411 dp viewport and no lesson was above the
 * fold. T12 puts `up-next` first, then a compact, collapsible `summary`, then
 * `all-lessons-stacked`.
 *
 * Window honesty: the test uses the real Class-A/B density (420 dpi = 2.625
 * px/dp), overrides the window width in LocalConfiguration (PlayTopBar keys on
 * it), consumes the emulator's own safe-drawing insets and supplies the real
 * phone bars instead: 24 dp status bar on top, 24 dp gesture bar at the bottom.
 * Nothing is bought back from a fake density.
 */
@RunWith(AndroidJUnit4::class)
class VideoLibraryStackedOrderTest {

    @get:Rule
    val compose = createComposeRule()

    private val realDensity = 420f / 160f
    private val statusBar = 24.dp
    private val gestureBar = 24.dp

    private fun item(ep: Int, title: String, secs: Int, passed: Boolean = false, locked: Boolean = false, saved: Boolean = true) =
        VideoLibraryItemUi(
            asset = MediaAsset(
                mediaId = "eng-ep-$ep",
                title = "English Q1 Ep$ep: $title",
                file = "ep$ep.mp4",
                sha256 = "",
                sizeBytes = 10_000_000L,
                durationSeconds = secs,
                width = 1280,
                height = 720,
                subjectId = "english",
                quarter = 1,
                episodeNumber = ep,
                assessment = MediaAssessment(questionCount = 5, passingCorrectCount = 4),
            ),
            localPath = if (saved) "/tmp/ep$ep.mp4" else null,
            isPassed = passed,
            isLocked = locked,
        )

    /** The shot-03 fixture: 3 passed, Up Next saved, 2 not yet saved. */
    private val state = VideoLibraryUiState(
        isLoading = false,
        filterSubjectId = "english",
        completedItems = listOf(
            item(1, "Picture Talk", 360, passed = true),
            item(2, "Noting Details", 480, passed = true),
            item(3, "Character and Ending", 420, passed = true),
        ),
        upcomingItems = listOf(
            item(4, "Closer Look at Endings", 360),
            item(5, "Lesson in a Diary", 465, saved = false),
            item(6, "Writing Your Own Simple Diary", 540, locked = true, saved = false),
        ),
    )

    private fun setLessons(width: Dp, height: Dp) {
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

    private fun boundsDp(node: SemanticsNodeInteraction): Rect {
        // Unclipped: a node pushed below the fold reports where it really is,
        // not the empty rect left after the list clips it.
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

    private val thumbnail = hasContentDescription("Play Closer Look at Endings")
    private val watchLesson = hasText("Watch lesson")
    private val summaryProgress = hasText("3 of 6 lessons done")

    private fun assertUpNextAboveFold(label: String) {
        val list = boundsDp(compose.onNode(hasScrollAction()))
        listOf("thumbnail" to thumbnail, "\"Watch lesson\"" to watchLesson).forEach { (name, matcher) ->
            val found = compose.onAllNodes(matcher).fetchSemanticsNodes()
            assertTrue(
                "$label: Up Next $name is not composed before any scroll (list viewport ${fmt(list)})",
                found.isNotEmpty(),
            )
            val b = boundsDp(compose.onNode(matcher))
            assertTrue(
                "$label: Up Next $name ${fmt(b)} is not fully inside the list viewport ${fmt(list)}",
                b.top >= list.top - 0.5f && b.bottom <= list.bottom + 0.5f &&
                    b.left >= list.left - 0.5f && b.right <= list.right + 0.5f,
            )
        }
    }

    @Test
    fun upNextIsAboveTheFoldAt411Portrait() {
        setLessons(width = 411.dp, height = 731.dp)
        assertUpNextAboveFold("411x731 dp")
    }

    @Test
    fun upNextIsAboveTheFoldAt725Portrait() {
        setLessons(width = 725.dp, height = 1158.dp)
        assertUpNextAboveFold("725x1158 dp")
    }

    @Test
    fun upNextComesBeforeTheSummaryInTheStackedList() {
        // 725 dp portrait is tall enough that both cards are laid out without a
        // scroll, so their order is directly comparable.
        setLessons(width = 725.dp, height = 1158.dp)
        val watch = boundsDp(compose.onNode(watchLesson))
        val summary = boundsDp(compose.onNode(summaryProgress))
        assertTrue(
            "\"Watch lesson\" ${fmt(watch)} must sit above the summary progress ${fmt(summary)}",
            watch.bottom <= summary.top,
        )
    }

    @Test
    fun summaryIsReachableByScrollAndExpandsAt411() {
        setLessons(width = 411.dp, height = 731.dp)
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(summaryProgress)
        assertEquals(1, compose.onAllNodes(summaryProgress).fetchSemanticsNodes().size)
        // The memory-check tip lives in the collapsed part on compact widths.
        val tipBefore = compose.onAllNodesWithText("After each video", substring = true).fetchSemanticsNodes().size
        assertEquals("tip is collapsed by default below 600 dp", 0, tipBefore)
        list.performScrollToNode(hasText("Show more"))
        compose.onNode(hasText("Show more")).performClick()
        compose.waitForIdle()
        list.performScrollToNode(hasText("After each video", substring = true))
        assertEquals(
            1,
            compose.onAllNodesWithText("After each video", substring = true).fetchSemanticsNodes().size,
        )
    }

    @Test
    fun splitPaneStillPutsSummaryBesideUpNextAt1158() {
        setLessons(width = 1158.dp, height = 725.dp)
        val summary = boundsDp(compose.onNode(summaryProgress))
        val watch = boundsDp(compose.onNode(watchLesson))
        assertTrue(
            "split pane: summary ${fmt(summary)} must stay left of Up Next ${fmt(watch)}",
            summary.right <= watch.left,
        )
        // Split pane is not collapsible: tip shown, no toggle.
        assertEquals(1, compose.onAllNodesWithText("After each video", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Show more").fetchSemanticsNodes().size)
    }
}
