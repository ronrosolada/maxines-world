package com.maxinesworld.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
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
        val host = compose.activity
        val expectedPackage = host.packageName
        var lastWindow = "not sampled"
        fun isHomeWindow(root: AccessibilityNodeInfo?): Boolean {
            val hostWindowId = compose.runOnUiThread {
                host.window.decorView.createAccessibilityNodeInfo().windowId
            }
            lastWindow = "active=${root?.packageName}/${root?.windowId}, host=$expectedPackage/$hostWindowId"
            return root != null && root.packageName?.toString() == expectedPackage && root.windowId == hostWindowId
        }
        val serviceInfo = automation.serviceInfo
        val originalFlags = serviceInfo.flags
        var warningDismissed = false
        try {
            serviceInfo.flags = originalFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            automation.serviceInfo = serviceInfo
            compose.waitUntil(timeoutMillis = 10_000) {
                val root = automation.rootInActiveWindow
                if (isHomeWindow(root)) {
                    true
                } else {
                    // Match the specific Android legacy-target warning, not any system OK button.
                    val warning = root
                    if (!warningDismissed && warning?.packageName?.toString() == "android" &&
                        warning.findAccessibilityNodeInfosByViewId("android:id/message").any {
                            it.text?.contains("built for an older version of Android", ignoreCase = true) == true
                        }
                    ) {
                        warningDismissed = warning.findAccessibilityNodeInfosByViewId("android:id/button1")
                            .singleOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                    false
                }
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Home host never owned the active accessibility window ($lastWindow)", timeout)
        } finally {
            serviceInfo.flags = originalFlags
            automation.serviceInfo = serviceInfo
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
        val homeWindow = automation.rootInActiveWindow
        check(isHomeWindow(homeWindow)) { "Home lost the active accessibility window before capture ($lastWindow)" }
        visit(checkNotNull(homeWindow))
        java.io.File(dir, "bounds.txt").writeText(lines.joinToString("\n"))
        org.junit.Assert.assertTrue("Home header must be in the active window", lines.any { it.contains("No learning days yet. Finish") })
    }
}
