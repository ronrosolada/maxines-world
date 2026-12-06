package com.maxinesworld.app

import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurechildhome.*
import org.junit.Rule
import org.junit.Test

/**
 * Real-window T28 Home fixture; the host supplies wm geometry, not fake density/insets.
 * Checks pending/earned semantics and dimensions and saves a Compose window image.
 * Optional capture=true parks the window for host evidence collection.
 */
class QuestPrizeHomeCaptureTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun homeCapture() {
        val args = InstrumentationRegistry.getArguments()
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled provides (args.getString("reduced") == "true"),
            ) {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                PlayroomHomeScreen(
                    state = PlayroomHomeUiState.Content(
                        childName = "Maxine",
                        subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 4) },
                        quest = QuestUi(
                            task = QuestTaskCopy.IncompleteToday,
                            isComplete = InstrumentationRegistry.getArguments().getString("earned") == "true",
                            pawPrintsCompleted = 0, pawPrintTotal = 4,
                            recommendedSubjectId = "gmrc",
                            buttonLabel = QuestButtonLabel.StartQuest,
                            targets = listOf(
                                QuestTargetUi("home-practice-1", "Home Mission: Good morning", "gmrc", "GMRC", 300, "5 min", false, type = QuestTargetType.HOME_PRACTICE),
                                QuestTargetUi("video-1", "Natatanging Kakayahan", "gmrc", "GMRC", 1267, "21:07", false),
                                QuestTargetUi("arena:math", "Grade 3 Math", "mathematics", "Mathematics", 0, "", false, type = QuestTargetType.ARENA, arenaPackId = "math"),
                                QuestTargetUi("arena:science", "Grade 3 Science", "science", "Science", 0, "", false, type = QuestTargetType.ARENA, arenaPackId = "science"),
                            ),
                        ),
                        wildlifeStickers = WildlifeStickersUi(2, 12),
                    ),
                    onSubjectClick = {}, onQuestAction = {}, onQuestTargetClick = {},
                    onHomeClick = {}, onCollectionClick = {}, onParentsClick = {},
                )
            }
        }
        }
        compose.waitForIdle()
        val pending = args.getString("earned") != "true"
        val badge = compose.onNodeWithContentDescription(
            if (pending) "Tamaraw sticker: not yet earned" else "Tamaraw sticker: earned", useUnmergedTree = true,
        )
        badge.assertIsDisplayed()
        badge.assertWidthIsEqualTo(if (pending) 48.dp else 38.dp)
        badge.assertHeightIsEqualTo(if (pending) 48.dp else 38.dp)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = java.io.File(context.getExternalFilesDir(null), "t28").apply { mkdirs() }
        java.io.File(dir, "bounds.txt").writeText(badge.fetchSemanticsNode().boundsInRoot.toString())
        // Semantics can settle before SurfaceFlinger presents the first frame.
        Thread.sleep(3_000)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.clearCache()
        automation.waitForIdle(500, 5_000)
        fun nodeXml(node: android.view.accessibility.AccessibilityNodeInfo): String {
            val bounds = android.graphics.Rect().also { node.getBoundsInScreen(it) }
            val description = android.text.TextUtils.htmlEncode(node.contentDescription?.toString() ?: "")
            return "<node content-desc=\"$description\" bounds=\"${bounds.toShortString()}\">" +
                (0 until node.childCount).joinToString("") { index -> node.getChild(index)?.let { nodeXml(it) } ?: "" } + "</node>"
        }
        automation.rootInActiveWindow?.let { java.io.File(dir, "accessibility.xml").writeText(nodeXml(it)) }
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        java.io.File(dir, "home.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        java.io.File(context.getExternalFilesDir(null), "t28-ready").writeText("ready")
        Thread.sleep(20_000)
    }
}
