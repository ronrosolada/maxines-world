package com.maxinesworld.featurechildhome

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.SanctuaryScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * F27 / L07 — at a 411 dp wide window the sanctuary top bar squeezed the
 * language toggle unreadable and pushed Treat Shop and Ranger Journal out of
 * the window. Compact width (< 600 dp) now uses two rows; >= 600 dp keeps one.
 */
class SanctuaryTopBarCompactTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun str(id: Int) = composeRule.activity.getString(id)

    private fun setScreen(widthDp: Int, heightDp: Int, fontScale: Float) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(widthDp.dp, heightDp.dp).testTag(WINDOW)) {
                        LivingSanctuaryScreen(scene = SanctuaryScene(emptyList()), onBack = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun bounds(node: SemanticsNodeInteraction): DpRect = node.getUnclippedBoundsInRoot()

    private fun control(description: String) =
        composeRule.onNode(hasContentDescription(description) and hasClickAction())

    private fun language(label: String) = composeRule.onNode(hasText(label) and hasClickAction())

    private fun assertTopBarFits(widthDp: Int, heightDp: Int, fontScale: Float) {
        setScreen(widthDp, heightDp, fontScale)
        val window = bounds(composeRule.onNodeWithTag(WINDOW))
        val controls = linkedMapOf(
            "back" to bounds(control(str(R.string.sanctuary_exit_description))),
            "english" to bounds(language(str(R.string.sanctuary_language_english))),
            "filipino" to bounds(language(str(R.string.sanctuary_language_filipino))),
            "treat shop" to bounds(control(str(R.string.sanctuary_treat_shop))),
            "journal" to bounds(control(str(R.string.sanctuary_journal_description))),
        )
        controls.forEach { (name, b) ->
            assertTrue("$name $b is narrower or shorter than 48 dp", b.right - b.left >= 48.dp && b.bottom - b.top >= 48.dp)
            assertTrue(
                "$name $b is outside the ${widthDp}x$heightDp window $window",
                b.left >= window.left && b.right <= window.right && b.top >= window.top && b.bottom <= window.bottom,
            )
        }
        val entries = controls.entries.toList()
        for (i in entries.indices) for (j in i + 1 until entries.size) {
            val a = entries[i].value
            val b = entries[j].value
            val overlap = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
            assertFalse("${entries[i].key} $a overlaps ${entries[j].key} $b", overlap)
        }
        listOf(
            R.string.sanctuary_language_english to "english",
            R.string.sanctuary_language_filipino to "filipino",
        ).forEach { (id, key) ->
            val label = str(id)
            val textNode = composeRule.onNode(hasText(label) and !hasClickAction(), useUnmergedTree = true)
            val results = mutableListOf<TextLayoutResult>()
            textNode.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertEquals(1, results.size)
            val layout = results[0]
            assertTrue(
                "language label '$label' wraps or drops characters at ${widthDp}dp x$fontScale",
                layout.lineCount == 1 && layout.getLineEnd(0, visibleEnd = true) == label.length &&
                    !layout.isLineEllipsized(0) && !layout.didOverflowHeight,
            )
            val text = bounds(textNode)
            val segment = controls.getValue(key)
            assertTrue(
                "language label '$label' $text is clipped by its segment $segment at ${widthDp}dp x$fontScale",
                text.left >= segment.left && text.right <= segment.right &&
                    text.top >= segment.top && text.bottom <= segment.bottom,
            )
        }
    }

    @Test
    fun compact411AllTopBarControlsFit() = assertTopBarFits(411, 731, 1f)

    @Test
    fun compact411AllTopBarControlsFitAtLargeFont() = assertTopBarFits(411, 731, 1.3f)

    @Test
    fun treatShopTargetOnTheExistingSanctuaryScreenInvokesItsCallbackOnce() {
        // Ron C: the wide rail opens the existing Sanctuary destination; the
        // Treat Shop target there must stay visible, TalkBack-labelled and
        // invoke its callback exactly once (component/route test, no graph edit).
        var opens = 0
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 1f)) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(731.dp, 411.dp)) {
                        LivingSanctuaryScreen(
                            scene = SanctuaryScene(emptyList()),
                            onBack = {},
                            onTreatShopClick = { opens++ },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        control(str(R.string.sanctuary_treat_shop))
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun treatShopTargetOnTheWideSanctuaryScreenInvokesItsCallbackOnce() {
        // §4 Workshop/normal-wide: the rail opens this existing destination at
        // 1524x1016 dp. The Treat Shop target must stay visible, carry an
        // accessible name and invoke its callback exactly once. A compact-only
        // pass does not cover the normal-wide path.
        var opens = 0
        val label = str(R.string.sanctuary_treat_shop)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1f)) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(1524.dp, 1016.dp)) {
                        LivingSanctuaryScreen(
                            scene = SanctuaryScene(emptyList()),
                            onBack = {},
                            onTreatShopClick = { opens++ },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasClickAction() and (hasContentDescription(label) or hasText(label)))
            .assertIsDisplayed()
            .assert(SemanticsMatcher("Treat Shop target exposes its accessible name") { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true ||
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
            })
            .performClick()
        composeRule.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun compactWidthPutsLanguageToggleOnSecondRow() {
        setScreen(411, 731, 1f)
        val back = bounds(control(str(R.string.sanctuary_exit_description)))
        val english = bounds(language(str(R.string.sanctuary_language_english)))
        assertTrue("language $english should sit below back $back", english.top >= back.bottom)
    }

    @Test
    fun wideWindowKeepsSingleRow() {
        setScreen(731, 411, 1f)
        val back = bounds(control(str(R.string.sanctuary_exit_description)))
        val english = bounds(language(str(R.string.sanctuary_language_english)))
        assertTrue("language $english should share the back row $back", english.top < back.bottom && back.top < english.bottom)
    }

    private companion object {
        const val WINDOW = "sanctuary-topbar-test-window"
    }
}
