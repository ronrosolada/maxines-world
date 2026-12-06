package com.maxinesworld.app

import android.graphics.Insets
import android.view.WindowInsets as AndroidWindowInsets
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.maxinesworld.app.di.StartupCheckEntryPoint
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import com.maxinesworld.featureparent.ParentGateScreen
import com.maxinesworld.featureparent.ParentGateViewModel
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import dagger.hilt.android.EntryPointAccessors
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * F16/F17 — both screens lay their content out against the raw window edge, so a
 * child on a device with a system taskbar (Class C, 99 px band) or a tall status
 * bar can be drawn underneath system UI.
 *
 * The proof: render each screen in a Class-A-landscape viewport (731 x 411 dp)
 * with a taskbar-height bottom inset dispatched, then require the scrollable
 * content area to end above that inset. Today the scroll area extends to the
 * box edge, i.e. into the taskbar band.
 */
class SafeDrawingInsetsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val entryPoint by lazy {
        EntryPointAccessors.fromApplication(
            ApplicationProvider.getApplicationContext(),
            StartupCheckEntryPoint::class.java,
        )
    }

    /** 411 dp at 420 dpi = 1079 px; the taskbar band is the 99 px the audit measured. */
    private val classALandscapeHeightPx = 1079
    private val taskbarBandPx = 99

    private fun dispatchBottomInset(px: Int) {
        composeRule.runOnIdle {
            val insets = AndroidWindowInsets.Builder()
                .setInsets(AndroidWindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, px))
                .setVisible(AndroidWindowInsets.Type.navigationBars(), true)
                .build()
            composeRule.activity.window.decorView.dispatchApplyWindowInsets(insets)
        }
        composeRule.waitForIdle()
    }

    private fun assertContentClearsTaskbar(label: String) {
        dispatchBottomInset(taskbarBandPx)
        val scroll = composeRule.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        val limit = classALandscapeHeightPx - taskbarBandPx
        assertTrue(
            "$label scrollable content ends at ${scroll.bottom}px but the taskbar band " +
                "starts at ${limit}px (source: F16/F17)",
            scroll.bottom <= limit,
        )
    }

    @Test
    fun parentGateKeepsContentOutOfTheTaskbar() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(731.dp, 411.dp)) {
                        ParentGateScreen(
                            onAuthenticated = {},
                            onBack = {},
                            viewModel = ParentGateViewModel(ParentAuthManager(ctx), ParentSession()),
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("Parent Access").assertExists()
        assertContentClearsTaskbar("Parent Gate")
    }

    @Test
    fun collectionKeepsGridOutOfTheTaskbar() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                MaxinesWorldTheme {
                    Box(Modifier.requiredSize(731.dp, 411.dp)) {
                        WildlifeFieldGuideScreen(
                            childId = "child_maxine",
                            badgeAwarder = entryPoint.badgeAwarder(),
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("Wildlife Field Guide").assertExists()
        assertContentClearsTaskbar("Wildlife Field Guide")
    }
}
