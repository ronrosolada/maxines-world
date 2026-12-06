package com.maxinesworld.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StarsPillRewardPopTest {
    @get:Rule val rule = createComposeRule()

    @Test fun increasesPopOnceButInitialDecreasesAndRecompositionDoNot() {
        val balance = mutableStateOf(10)
        val label = mutableStateOf("10 stars")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(Modifier.padding(40.dp)) {
                StarsPill(balance.value, Modifier.testTag("stars"), label.value)
            }
        }
        rule.mainClock.advanceTimeBy(32)
        val rest = width()
        rule.mainClock.advanceTimeBy(64)
        assertEquals("No entry animation", rest, width(), 0.1f)
        rule.runOnIdle { balance.value = 11 }
        rule.mainClock.advanceTimeBy(32)
        assertTrue("An increase must shrink then spring back", width() < rest - 1f)
        rule.mainClock.advanceTimeBy(2000)
        assertEquals(rest, width(), 0.1f)
        rule.runOnIdle { label.value = "11 stars" }
        rule.mainClock.advanceTimeBy(32)
        assertEquals("Unrelated recomposition must not replay", rest, width(), 0.1f)
        rule.runOnIdle { balance.value = 9 }
        rule.mainClock.advanceTimeBy(32)
        assertEquals("Spending must not pop", rest, width(), 0.1f)
        rule.runOnIdle { balance.value = 10 }
        rule.mainClock.advanceTimeBy(32)
        assertTrue("A subsequent increase must pop again", width() < rest - 1f)
    }

    @Test fun disablingMotionSuppressesAndCancelsPopWithoutReplaying() {
        val balance = mutableStateOf(10)
        val disabled = mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAnimationsDisabled provides disabled.value) {
                Box(Modifier.padding(40.dp)) {
                    StarsPill(balance.value, Modifier.testTag("stars"), "Stars")
                }
            }
        }
        rule.mainClock.advanceTimeBy(32)
        val rest = width()
        rule.runOnIdle { balance.value = 11 }
        rule.mainClock.advanceTimeBy(32)
        assertEquals(rest, width(), 0.1f)
        rule.runOnIdle { disabled.value = false }
        rule.mainClock.advanceTimeBy(32)
        assertEquals("Enabling motion must not replay a suppressed reward", rest, width(), 0.1f)
        rule.runOnIdle { balance.value = 12 }
        rule.mainClock.advanceTimeBy(32)
        assertTrue(width() < rest - 1f)
        rule.runOnIdle { disabled.value = true }
        rule.mainClock.advanceTimeBy(32)
        assertEquals("Disabling motion cancels an active pop", rest, width(), 0.1f)
    }

    // Measure the descendant: a tag supplied by the caller sits outside graphicsLayer.
    private fun width() = rule.onNode(
        androidx.compose.ui.test.hasText("stars", substring = true, ignoreCase = true),
        useUnmergedTree = true,
    ).fetchSemanticsNode().boundsInRoot.width
}
