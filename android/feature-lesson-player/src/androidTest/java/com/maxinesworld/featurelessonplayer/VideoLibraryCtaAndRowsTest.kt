package com.maxinesworld.featurelessonplayer

import android.content.res.Configuration
import android.graphics.Rect
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.MediaAsset
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 1158x725 dp edge-to-edge host, with explicit 24 dp top/bottom system insets.
 * The density stays at the device value when the host can fit the full width;
 * on a narrower host (the API 34 runner is 1600 px) it is scaled down just
 * enough to keep all 1158 dp on screen, so the dp layout is measured rather
 * than a clipped version of it.
 */
@RunWith(AndroidJUnit4::class)
class VideoLibraryCtaAndRowsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var fixtureDensity = 1f

    private fun show(saved: Boolean = false, downloading: Boolean = false, locked: Boolean = false) {
        compose.activity.runOnUiThread {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false)
        }
        val host = compose.activity.resources.displayMetrics
        compose.setContent {
            val density = LocalDensity.current
            val fit = minOf(density.density, host.widthPixels / 1158f, host.heightPixels / 725f)
            fixtureDensity = fit
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = 1158
                screenHeightDp = 725
            }
            CompositionLocalProvider(
                LocalConfiguration provides window,
                LocalDensity provides Density(fit, density.fontScale),
            ) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(1158.dp, 725.dp)
                        .consumeWindowInsets(WindowInsets.safeDrawing)
                        .padding(top = 24.dp, bottom = 24.dp)) {
                        val items = (1..100).map { ep ->
                            VideoLibraryItemUi(
                                asset = MediaAsset(mediaId = "fil-ep-$ep",
                                    title = "Filipino Q1 Ep$ep: Pagsasabi ng Tungkol sa Sarili at Sariling Karanasan",
                                    file = "ep$ep.mp4", sha256 = "", sizeBytes = 10000000L,
                                    durationSeconds = 1350, width = 1280, height = 720,
                                    subjectId = "filipino", quarter = 1, episodeNumber = ep),
                                localPath = if (saved) "/offline/ep$ep.mp4" else null,
                                isPassed = locked, isLocked = locked || ep > 1,
                                isDownloading = downloading && ep == 1)
                        }
                        VideoLibraryContent(
                            state = VideoLibraryUiState(isLoading = false, filterSubjectId = "filipino",
                                upcomingItems = if (locked) emptyList() else items,
                                completedItems = if (locked) items.take(1) else emptyList()),
                            subjectArtRes = null, mascotRes = null, starBalance = 240,
                            onDownload = { downloads++ }, onDownloadAll = {}, onPlay = { plays++ },
                            onStopPlaying = {}, onVideoCompleted = {}, onOpenAssessment = {},
                            onSelectAssessmentOption = {}, onCheckAssessmentAnswer = {},
                            onNextAssessmentQuestion = {}, onCloseAssessment = {}, onRestartAssessment = {},
                            onRetryAssessmentClaim = {}, onStickerRevealShown = {}, onOpenFieldGuide = {},
                            onRetry = {}, onBack = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        val root = compose.onRoot().fetchSemanticsNode()
        val d = fixtureDensity
        assertTrue("fixture must fit the real host", root.size.width / d >= 1157 && root.size.height / d >= 724)
    }

    private var downloads = 0
    private var plays = 0
    private fun primary() = compose.onNodeWithTag(UP_NEXT_PRIMARY_TAG)

    @Test fun notDownloadedEpisodeHasOneEnabledPrimaryAction() {
        show()
        compose.onAllNodesWithTag(UP_NEXT_PRIMARY_TAG).assertCountEquals(1)
        primary().assertIsEnabled().assertTextEquals("Download to watch").performClick()
        compose.onNodeWithTag(UP_NEXT_SECONDARY_TAG).assertIsNotEnabled().assertTextEquals("Watch after download")
        assertEquals(1, downloads)
        assertEquals(0, plays)
    }

    @Test fun downloadedEpisodeKeepsWatchPrimary() {
        show(saved = true)
        primary().assertIsEnabled().assertTextEquals("Watch lesson").performClick()
        assertEquals(1, plays)
        assertEquals(0, downloads)
        compose.onNodeWithTag(UP_NEXT_SECONDARY_TAG).assertDoesNotExist()
    }

    @Test fun downloadingKeepsProgressAndDisablesAction() {
        show(downloading = true)
        primary().assertIsNotEnabled().assertTextEquals("Watch lesson")
        compose.onNode(hasText("Downloading…") and hasAnyAncestor(hasTestTag(UP_NEXT_CARD_TAG))).assertExists()
    }

    @Test fun lockedKeepsDisabledWatchAndSecondaryDownload() {
        show(locked = true)
        primary().assertIsNotEnabled().assertTextEquals("Watch lesson")
        compose.onNodeWithTag(UP_NEXT_SECONDARY_TAG).assertIsEnabled().assertTextEquals("Download")
    }

    @Test fun shortWindowCapsThumbnailAndShowsThreeWholeRows() {
        show()
        val thumb = compose.onNodeWithTag(UP_NEXT_THUMB_TAG).getUnclippedBoundsInRoot()
        val viewport = compose.onNode(hasScrollAction() and hasAnyDescendant(hasTestTag(lessonRowTag("fil-ep-1"))))
            .getUnclippedBoundsInRoot()
        for (ep in 1..3) {
            val row = compose.onNodeWithTag(lessonRowTag("fil-ep-$ep")).getUnclippedBoundsInRoot()
            Log.i("T14", "row $ep=$row viewport=$viewport")
            assertTrue("whole row $ep must be inside $viewport, got $row",
                row.top >= viewport.top && row.bottom <= viewport.bottom && row.left >= viewport.left && row.right <= viewport.right)
        }
        assertTrue("short-window thumbnail must be <=240dp, got ${(thumb.right - thumb.left)}", (thumb.right - thumb.left) <= 240.dp)
    }

    /** Dump the active runner's real accessibility screen bounds without stealing UiAutomation. */
    @Test fun captureLessonsWhenRequested() {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("capture") != "true") return
        show()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val output = StringBuilder("<hierarchy>\n")
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            output.append("<node text=\"").append(android.text.TextUtils.htmlEncode(node.text?.toString() ?: ""))
                .append("\" bounds=\"").append(rect.toShortString()).append("\"/>\n")
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }
        }
        var root: android.view.accessibility.AccessibilityNodeInfo? = null
        repeat(50) {
            if (root == null) {
                root = automation.rootInActiveWindow
                if (root == null) Thread.sleep(100)
            }
        }
        checkNotNull(root) { "Accessibility hierarchy must be available for measured evidence" }
        visit(root!!)
        output.append("</hierarchy>")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.filesDir, "t14-bounds.xml").writeText(output.toString())
        automation.takeScreenshot()?.let { bitmap ->
            java.io.File(context.filesDir, "t14.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        Log.i("T14", output.toString())
    }
}
