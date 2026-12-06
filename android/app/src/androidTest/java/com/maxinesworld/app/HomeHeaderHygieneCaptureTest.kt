package com.maxinesworld.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurechildhome.*
import org.junit.Rule
import org.junit.Test

/** Full Home at the real wm size/density, with shipped fonts and system insets. */
class HomeHeaderHygieneCaptureTest {
    @get:Rule val compose = createComposeRule()
    @Test fun homeCapture() {
        compose.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                PlayroomHomeScreen(
                    state = PlayroomHomeUiState.Content(
                        childName = "Maxine",
                        subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 4) },
                        quest = QuestUi(
                            task = QuestTaskCopy.IncompleteToday,
                            pawPrintsCompleted = 0, pawPrintTotal = 4,
                            recommendedSubjectId = "gmrc", buttonLabel = QuestButtonLabel.StartQuest,
                        ),
                        wildlifeStickers = WildlifeStickersUi(2, 12),
                    ),
                    onSubjectClick = {}, onQuestAction = {}, onQuestTargetClick = {},
                    onHomeClick = {}, onCollectionClick = {}, onParentsClick = {},
                )
            }
        }
        compose.waitForIdle()
        // Allow RenderThread to present the frame after a real window resize.
        Thread.sleep(1500)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Android may show its legacy-target warning for the test host. Dismiss
        // only that system dialog, never navigate the app under test.
        fun dismissWarning(node: android.view.accessibility.AccessibilityNodeInfo) {
            if (node.text?.toString() == "OK" && node.packageName?.toString() == "android") {
                node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { dismissWarning(it) }
        }
        instrumentation.uiAutomation.rootInActiveWindow?.let { dismissWarning(it) }
        Thread.sleep(500)
        val dir = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "t22-home").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            java.io.File(dir, "home.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val lines = mutableListOf<String>()
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
            val bounds = android.graphics.Rect(); node.getBoundsInScreen(bounds)
            lines += "${node.text} | ${node.contentDescription} | $bounds"
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }
        }
        instrumentation.uiAutomation.rootInActiveWindow?.let { visit(it) }
        java.io.File(dir, "bounds.txt").writeText(lines.joinToString("\n"))
        org.junit.Assert.assertTrue("Home header must be in the active window", lines.any { it.contains("No learning days yet. Finish") })
    }
}
