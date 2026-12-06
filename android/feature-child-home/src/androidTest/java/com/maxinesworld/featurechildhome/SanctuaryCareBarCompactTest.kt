package com.maxinesworld.featurechildhome

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.HabitatAnchor
import com.maxinesworld.featurerewards.SanctuaryResident
import com.maxinesworld.featurerewards.SanctuaryScene
import com.maxinesworld.featurerewards.SanctuarySpeciesCatalog
import com.maxinesworld.featurerewards.SanctuaryTreat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * F32 / L21 — at 411 dp the treat row scrolled sideways and clipped River Minnow
 * mid-circle, hiding Fresh Leaves. F12 / L20 / V15 — with no residents the full
 * CareBar and a floating banner covered over half the scene and offered treats
 * with nothing to feed.
 */
class SanctuaryCareBarCompactTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var questOpened = 0

    private fun str(id: Int) = composeRule.activity.getString(id)

    private fun residents(): SanctuaryScene {
        val species = SanctuarySpeciesCatalog.species.take(4)
        return SanctuaryScene(
            species.mapIndexed { index, animal ->
                SanctuaryResident(
                    species = animal,
                    habitatId = animal.primaryHabitatId,
                    anchor = HabitatAnchor(
                        x = 0.18f + 0.22f * index,
                        y = 0.55f,
                        scale = 0.3f,
                        zIndex = index.toFloat(),
                        layerDepth = 0.5f,
                    ),
                )
            },
        )
    }

    private fun setScreen(scene: SanctuaryScene, widthDp: Int, heightDp: Int) {
        composeRule.setContent {
            MaxinesWorldTheme {
                Box(Modifier.requiredSize(widthDp.dp, heightDp.dp).testTag(WINDOW)) {
                    LivingSanctuaryScreen(scene = scene, onBack = {}, onOpenQuest = { questOpened++ })
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun bounds(node: SemanticsNodeInteraction): DpRect = node.getUnclippedBoundsInRoot()

    private fun treat(label: String) = composeRule.onNode(hasText(label) and hasClickAction())

    private fun inside(inner: DpRect, outer: DpRect) =
        inner.left >= outer.left && inner.right <= outer.right &&
            inner.top >= outer.top && inner.bottom <= outer.bottom

    private fun assertAllTreatsInsideCareBar(widthDp: Int, heightDp: Int) {
        setScreen(residents(), widthDp, heightDp)
        val careBar = bounds(composeRule.onNodeWithTag(CARE_BAR))
        val window = bounds(composeRule.onNodeWithTag(WINDOW))
        assertTrue("care bar $careBar is outside the window $window", inside(careBar, window))
        SanctuaryTreat.entries.forEach { t ->
            val b = bounds(treat(t.labelEnglish))
            assertTrue("${t.labelEnglish} $b is not fully inside the care bar $careBar at ${widthDp}dp", inside(b, careBar))
            assertTrue("${t.labelEnglish} $b is shorter than 48 dp", b.bottom - b.top >= 48.dp)
        }
    }

    @Test
    fun compact411AllFourTreatsFitInsideTheCareBar() = assertAllTreatsInsideCareBar(411, 731)

    @Test
    fun landscape731AllFourTreatsFitInsideTheCareBar() = assertAllTreatsInsideCareBar(731, 411)

    private fun assertEmptySanctuaryOffersNoTreat(widthDp: Int, heightDp: Int) {
        setScreen(SanctuaryScene(emptyList()), widthDp, heightDp)
        SanctuaryTreat.entries.forEach { t ->
            composeRule.onAllNodes(hasText(t.labelEnglish) and hasClickAction() and isEnabled())
                .assertCountEquals(0)
        }
        composeRule.onAllNodes(hasText(str(R.string.sanctuary_care_prompt))).assertCountEquals(0)
        composeRule.onNodeWithTag(INVITATION).assertIsDisplayed()
        composeRule.onNode(hasText(str(R.string.sanctuary_milo_welcome_empty))).assertIsDisplayed()
        composeRule.onNode(hasText(str(R.string.sanctuary_open_quest)) and hasClickAction()).performClick()
        composeRule.waitForIdle()
        assertEquals("the invitation pill should route to the quest", 1, questOpened)
    }

    @Test
    fun emptySanctuaryOffersNoTreatAtCompactWidth() = assertEmptySanctuaryOffersNoTreat(411, 731)

    @Test
    fun emptySanctuaryOffersNoTreatInLandscape() = assertEmptySanctuaryOffersNoTreat(731, 411)

    @Test
    fun emptyLandscapeRecoversAtLeast65PercentOfTheScene() {
        setScreen(SanctuaryScene(emptyList()), 731, 411)
        val window = bounds(composeRule.onNodeWithTag(WINDOW))
        val pill = bounds(composeRule.onNodeWithTag(INVITATION))
        val bottomOverlay = window.bottom - pill.top
        val recovered = (window.bottom - window.top - bottomOverlay) / (window.bottom - window.top)
        assertTrue("bottom overlay starts at ${pill.top} in a ${window.bottom - window.top} window: only $recovered of the scene is clear", recovered >= 0.65f)
        val action = bounds(composeRule.onNode(hasText(str(R.string.sanctuary_open_quest)) and hasClickAction()))
        assertTrue("quest action $action is shorter than 48 dp", action.bottom - action.top >= 48.dp)
        assertTrue("quest action $action is outside the pill $pill", inside(action, pill))
    }

    @Test
    fun residentStateKeepsStatusMessageAndLanguageToggle() {
        setScreen(residents(), 731, 411)
        treat("Wild Figs").performClick()
        composeRule.waitForIdle()
        val ready = str(R.string.sanctuary_treat_ready).format("Wild Figs")
        val status = composeRule.onNode(hasText(ready))
        status.assertIsDisplayed()
        // Short landscape: the status line is folded into the CareBar header.
        assertTrue("status ${bounds(status)} should sit inside the care bar", inside(bounds(status), bounds(composeRule.onNodeWithTag(CARE_BAR))))

        composeRule.onNode(hasText(str(R.string.sanctuary_language_filipino)) and hasClickAction()).performClick()
        composeRule.waitForIdle()
        SanctuaryTreat.entries.forEach { t -> treat(t.labelFilipino).assertIsDisplayed() }
        composeRule.onNode(hasContentDescription(str(R.string.sanctuary_exit_description)) and hasClickAction()).assertIsDisplayed()
    }

    private companion object {
        const val WINDOW = "sanctuary-carebar-test-window"
        const val CARE_BAR = "sanctuary-care-bar"
        const val INVITATION = "sanctuary-invitation-pill"
    }
}
