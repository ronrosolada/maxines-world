package com.maxinesworld.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.UiAutomation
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
        var lastActivePackage: String? = null
        var lastActiveId: Int? = null
        fun isHomeWindow(root: AccessibilityNodeInfo?): Boolean {
            val hostWindowId = compose.runOnUiThread {
                host.window.decorView.createAccessibilityNodeInfo().windowId
            }
            lastWindow = "active=${ownerKind(root, expectedPackage)}/${root?.windowId}, host=$expectedPackage/$hostWindowId"
            return root != null && root.packageName?.toString() == expectedPackage && root.windowId == hostWindowId
        }
        val serviceInfo = automation.serviceInfo
        val originalFlags = serviceInfo.flags
        var warningDismissed = false
        var warningMatched = false
        try {
            serviceInfo.flags = originalFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            automation.serviceInfo = serviceInfo
            compose.waitUntil(timeoutMillis = 10_000) {
                val root = automation.rootInActiveWindow
                lastActivePackage = root?.packageName?.toString()
                lastActiveId = root?.windowId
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
                        warningMatched = true
                        warningDismissed = warning.findAccessibilityNodeInfosByViewId("android:id/button1")
                            .singleOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                    }
                    false
                }
            }
        } catch (timeout: ComposeTimeoutException) {
            val diagnostic = runCatching {
                serviceInfo.flags = serviceInfo.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                automation.serviceInfo = serviceInfo
                describeBlocker(automation, lastActivePackage, lastActiveId, expectedPackage)
            }
                .getOrElse { "snapshot=unavailable" }
            throw AssertionError(
                "Home host never owned the active accessibility window ($lastWindow); " +
                    "warningMatched=$warningMatched warningClickAccepted=$warningDismissed; $diagnostic",
                timeout,
            )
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

    private fun ownerKind(root: AccessibilityNodeInfo?, expectedPackage: String): String =
        when (root?.packageName?.toString()) {
            null -> "none"
            "android" -> "android"
            expectedPackage -> expectedPackage
            else -> "other"
        }

    private fun describeBlocker(
        automation: UiAutomation,
        lastActivePackage: String?,
        lastActiveId: Int?,
        expectedPackage: String,
    ): String {
        val root = automation.rootInActiveWindow ?: return "snapshotRoot=none"
        val identity = "${ownerKind(root, expectedPackage)}/${root.windowId}"
        // Do not attribute a new window to the original timeout if focus changed during retrieval.
        if (root.windowId != lastActiveId || root.packageName?.toString() != lastActivePackage) {
            return "snapshot=$identity changedSinceLastPoll=true"
        }
        val window = automation.windows.firstOrNull { it.id == root.windowId }
        if (root.packageName?.toString() != "android") return "snapshot=$identity type=${window?.type}"

        // Never emit raw labels, text, or resource names, even from a platform-owned window.
        val allowedIds = setOf(
            "android:id/content", "android:id/parentPanel", "android:id/topPanel", "android:id/title_template",
            "android:id/alertTitle", "android:id/message", "android:id/button1", "android:id/button2",
            "android:id/customPanel", "android:id/custom", "android:id/aerr_wait", "android:id/aerr_close",
            "android:id/aerr_report",
        )
        val ids = linkedSetOf<String>()
        val messages = linkedSetOf<String>()
        var remaining = 48
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (remaining <= 0) return
            remaining--
            node.viewIdResourceName?.takeIf { it in allowedIds }?.let { id ->
                ids.add(id)
                if (id == "android:id/message" || id == "android:id/alertTitle") {
                    messages.add("$id=${systemMessageKind(node.text)}")
                }
            }
            if (depth == 6) return
            for (i in 0 until minOf(node.childCount, 8)) {
                if (remaining <= 0) break
                node.getChild(i)?.let { visit(it, depth + 1) }
            }
        }
        visit(root, 0)
        return "snapshot=$identity type=${window?.type} " +
            "title=${systemMessageKind(window?.title)} platformIds=$ids textKinds=$messages"
    }

    private fun systemMessageKind(text: CharSequence?): String = when {
        text.isNullOrBlank() -> "absent"
        text.contains("built for an older version of Android", ignoreCase = true) -> "legacy-target"
        text.toString().equals("System UI isn't responding", ignoreCase = true) ||
            text.toString().equals("Application Not Responding: com.android.systemui", ignoreCase = true) -> "system-ui-anr-text"
        text.contains("isn't responding", ignoreCase = true) ||
            text.startsWith("Application Not Responding:", ignoreCase = true) -> "not-responding-text"
        text.contains("keeps stopping", ignoreCase = true) -> "keeps-stopping-text"
        else -> "redacted"
    }
}
