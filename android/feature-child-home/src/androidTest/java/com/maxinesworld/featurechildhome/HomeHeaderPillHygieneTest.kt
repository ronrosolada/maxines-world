package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real host density/insets: no synthetic Density or inset consumption. */
class HomeHeaderPillHygieneTest {
    @get:Rule val rule = createComposeRule()
    private val wide = mutableStateOf(false)
    private val coins = mutableStateOf(0)

    private fun header() {
        rule.setContent {
            MaxinesWorldTheme {
                Column(Modifier.testTag("header")) {
                    if (wide.value) WidePlayroomHeader("Maxine", false, true, emptySet(), 7, coins.value, emptyList())
                    else PlayroomHeader("Maxine", false, false, true, emptySet(), 7, coins.value)
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun streakSemantics_hasSingleSentenceSeparator() {
        header()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = context.getString(R.string.home_streak_no_learning_days)
        val explanation = context.getString(R.string.home_ranger_days_explanation)
        val expected = "${label.trimEnd('.').trimEnd()}. $explanation"
        for (isWide in listOf(false, true)) {
            rule.runOnIdle { wide.value = isWide }
            rule.onNodeWithTag(PlayroomHomeTestTags.Streak)
                .assertContentDescriptionEquals(expected)
        }
    }

    @Test fun bothHeaders_haveIdenticalChipSet_atZeroAndPositiveCoins() {
        header()
        for (balance in listOf(0, 5)) for (isWide in listOf(false, true)) {
            rule.runOnIdle { coins.value = balance; wide.value = isWide }
            rule.onNodeWithContentDescription("7 stars").assertExists()
            val tokens = rule.onAllNodes(hasContentDescription("sanctuary tokens", substring = true))
            tokens.assertCountEquals(if (balance == 0) 0 else 1)
            capture("chips-${if (isWide) "wide" else "portrait"}-$balance")
        }
    }

    @Test fun portraitStreakAndBalances_haveEqualHeight() {
        coins.value = 5
        header()
        val streak = rule.onNodeWithTag(PlayroomHomeTestTags.Streak).fetchSemanticsNode().boundsInRoot
        for (label in listOf("7 stars", "5 sanctuary tokens")) {
            val bounds = rule.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
            assertEquals("$label height must match streak: $streak vs $bounds", streak.height, bounds.height, 1f)
        }
        capture("equal-heights")
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "t22").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val lines = mutableListOf<String>()
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
            val bounds = Rect(); node.getBoundsInScreen(bounds)
            lines += "${node.text} | ${node.contentDescription} | $bounds"
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }
        }
        instrumentation.uiAutomation.rootInActiveWindow?.let { visit(it) }
        File(dir, "$name-bounds.txt").writeText(lines.joinToString("\n"))
    }
}
