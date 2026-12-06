package com.maxinesworld.featureparent

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * L04 (F02, V10) — in landscape the Parent Gate stacks icon, title, dots, a 4-row
 * keypad and Delete in one column, so `7 8 9 0` and Delete fall below the fold
 * (audit capture `l-08-parent-gate.xml`). T04 splits the card into two columns
 * when the window is wide or short.
 *
 * Every assertion runs without scrolling and reads in dp (1 px per dp).
 */
@RunWith(AndroidJUnit4::class)
class ParentGateLandscapeLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val authManager = ParentAuthManager(context)

    @Before
    fun setUp() = runBlocking {
        authManager.clearAll()
        authManager.setPin("123456", "Ron")
    }

    @After
    fun tearDown() = runBlocking { authManager.clearAll() }

    private fun setGate(width: Dp, height: Dp) {
        val viewModel = ParentGateViewModel(authManager, ParentSession())
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1f)) {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(width = width, height = height)) {
                        ParentGateScreen(onAuthenticated = {}, onBack = {}, viewModel = viewModel)
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun digit(d: Int) = composeRule.onNodeWithContentDescription("Digit $d")
    private fun delete() = composeRule.onNodeWithText("Delete")

    private fun assertInViewport(node: SemanticsNodeInteraction, width: Dp, height: Dp, label: String) {
        node.assertIsDisplayed()
        val b = node.getUnclippedBoundsInRoot()
        val viewport = DpRect(0.dp, 0.dp, width, height)
        assertTrue(
            "$label $b is not inside the ${width.value}x${height.value} dp viewport without scrolling (L04)",
            b.left >= viewport.left && b.top >= viewport.top &&
                b.right <= viewport.right && b.bottom <= viewport.bottom,
        )
    }

    private fun assertKeypadReachable(width: Dp, height: Dp) {
        setGate(width, height)
        (0..9).forEach { d ->
            val node = digit(d)
            assertInViewport(node, width, height, "Digit $d")
            val b = node.getUnclippedBoundsInRoot()
            assertTrue("Digit $d is ${b.right - b.left} wide; needs >= 48 dp", b.right - b.left >= 48.dp)
            assertTrue("Digit $d is ${b.bottom - b.top} tall; needs >= 48 dp", b.bottom - b.top >= 48.dp)
        }
        assertInViewport(delete(), width, height, "Delete")
    }

    @Test
    fun shortLandscapeShowsEveryDigitAndDeleteWithoutScrolling() = assertKeypadReachable(731.dp, 411.dp)

    @Test
    fun tallLandscapeShowsEveryDigitAndDeleteWithoutScrolling() = assertKeypadReachable(1158.dp, 725.dp)

    private fun assertTwoColumns(width: Dp, height: Dp) {
        setGate(width, height)
        val title = composeRule.onNodeWithText("Enter Parent PIN").getUnclippedBoundsInRoot()
        val one = digit(1).getUnclippedBoundsInRoot()
        assertTrue(
            "keypad (left ${one.left}) is not in a column right of the title (right ${title.right})",
            one.left >= title.right,
        )
    }

    @Test
    fun shortLandscapeSplitsTheCardIntoTwoColumns() = assertTwoColumns(731.dp, 411.dp)

    @Test
    fun tallLandscapeSplitsTheCardIntoTwoColumns() = assertTwoColumns(1158.dp, 725.dp)

    @Test
    fun portraitKeepsTheVerticalCard() {
        setGate(725.dp, 1158.dp)
        val title = composeRule.onNodeWithText("Enter Parent PIN").getUnclippedBoundsInRoot()
        val one = digit(1).getUnclippedBoundsInRoot()
        val zero = digit(0).getUnclippedBoundsInRoot()
        val del = delete().getUnclippedBoundsInRoot()
        assertTrue("portrait keypad must sit below the title", one.top >= title.bottom)
        assertTrue("portrait Delete must sit below the keypad", del.top >= zero.bottom)
        (0..9).forEach { assertInViewport(digit(it), 725.dp, 1158.dp, "Digit $it") }
    }

    private fun assertLockoutBannerVisible(width: Dp, height: Dp) {
        runBlocking { repeat(5) { authManager.recordFailedAttempt() } }
        setGate(width, height)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTextSubstring("Please take a short pause").isNotEmpty()
        }
        assertInViewport(
            composeRule.onNodeWithText("Please take a short pause", substring = true),
            width, height, "Lockout banner title",
        )
        assertInViewport(
            composeRule.onNodeWithText("Kusang magbubukas", substring = true),
            width, height, "Lockout banner last line",
        )
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextSubstring(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes()

    @Test
    fun shortLandscapeLockoutBannerIsVisibleWithoutScrolling() = assertLockoutBannerVisible(731.dp, 411.dp)

    @Test
    fun tallLandscapeLockoutBannerIsVisibleWithoutScrolling() = assertLockoutBannerVisible(1158.dp, 725.dp)

    @Test
    fun shortLandscapeErrorBannerIsVisibleWithoutScrolling() {
        setGate(731.dp, 411.dp)
        repeat(6) { digit(9).performClick() }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTextSubstring("Incorrect PIN").isNotEmpty()
        }
        assertInViewport(
            composeRule.onNodeWithText("Incorrect PIN", substring = true),
            731.dp, 411.dp, "Error banner",
        )
    }
}
