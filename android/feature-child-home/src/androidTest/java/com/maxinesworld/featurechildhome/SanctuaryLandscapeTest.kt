package com.maxinesworld.featurechildhome

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.maxinesworld.featurerewards.HabitatAnchor
import com.maxinesworld.featurerewards.SanctuaryResident
import com.maxinesworld.featurerewards.SanctuaryScene
import com.maxinesworld.featurerewards.SanctuarySpeciesCatalog
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** T3.11: the treat bar must never cover a resident on a short/landscape screen. */
class SanctuaryLandscapeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun residentsStayDisplayedAndTappableOnALandscapeScreen() {
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }

        val species = SanctuarySpeciesCatalog.species.take(4)
        val scene = SanctuaryScene(
            species.mapIndexed { index, animal ->
                SanctuaryResident(
                    species = animal,
                    habitatId = animal.primaryHabitatId,
                    anchor = HabitatAnchor(
                        x = 0.18f + 0.22f * index,
                        y = 0.55f,
                        scale = 1f,
                        zIndex = index.toFloat(),
                        layerDepth = 0.5f,
                    ),
                )
            },
        )

        composeRule.setContent {
            LivingSanctuaryScreen(scene = scene, onBack = {})
        }
        composeRule.waitForIdle()

        val careBarTop = composeRule
            .onNodeWithTag("sanctuary-care-bar")
            .getUnclippedBoundsInRoot()
            .top

        species.forEach { animal ->
            composeRule
                .onNode(hasContentDescription(animal.nameEnglish) and hasClickAction())
                .assertIsDisplayed()
                .assertHasClickAction()
        }
        species.forEach { animal ->
            val bounds = composeRule
                .onNodeWithTag("resident_${animal.badgeId}", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            org.junit.Assert.assertTrue(
                "${animal.badgeId} bottom ${bounds.bottom} overlaps the treat bar at $careBarTop",
                bounds.bottom <= careBarTop,
            )
        }
    }

    /**
     * Leave the device in portrait so later classes do not inherit the rotated
     * display. On the API 34 runner a `wm size` override did not survive this
     * rotation, which made the following compact tests run at 640x320 px.
     */
    @After
    fun resetOrientation() {
        composeRule.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
    }
}
