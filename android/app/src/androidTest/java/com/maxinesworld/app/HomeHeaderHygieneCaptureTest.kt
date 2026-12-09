package com.maxinesworld.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurechildhome.*
import org.junit.Rule
import org.junit.Test

/** Full Home at the real wm size/density, with shipped fonts and system insets. */
class HomeHeaderHygieneCaptureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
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
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        // Android may show its legacy-target warning for the test host. Dismiss
        // only that system dialog, never navigate the app under test.
        fun dismissWarning(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
            if (node.text?.toString() == "OK" && node.packageName?.toString() == "android") {
                return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            }
            return (0 until node.childCount).any { i ->
                node.getChild(i)?.let(::dismissWarning) == true
            }
        }
        val host = compose.activity
        var warningDismissed = false
        compose.waitUntil(timeoutMillis = 10_000) {
            val focused = compose.runOnUiThread { host.hasWindowFocus() }
            if (!focused && !warningDismissed) {
                warningDismissed = automation.rootInActiveWindow?.let(::dismissWarning) == true
            }
            focused
        }
        compose.waitForIdle()
        // Compose idle does not imply that the accessibility window switch has
        // propagated to UiAutomation (especially after dismissing a system window).
        automation.waitForIdle(500, 10_000)
        val dir = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "t22-home").apply { mkdirs() }
        automation.takeScreenshot().let { bitmap ->
            java.io.File(dir, "home.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val lines = mutableListOf<String>()
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
            val bounds = android.graphics.Rect(); node.getBoundsInScreen(bounds)
            lines += "${node.text} | ${node.contentDescription} | $bounds"
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }
        }
        automation.rootInActiveWindow?.let { visit(it) }
        java.io.File(dir, "bounds.txt").writeText(lines.joinToString("\n"))
        org.junit.Assert.assertTrue("Home header must be in the active window", lines.any { it.contains("No learning days yet. Finish") })
    }
}
