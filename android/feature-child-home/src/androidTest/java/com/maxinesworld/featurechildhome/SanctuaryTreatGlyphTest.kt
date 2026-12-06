package com.maxinesworld.featurechildhome

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real-window fixture: never overrides density or consumes artificial insets. */
class SanctuaryTreatGlyphTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun glyphsKeepLabelsAndTargetsInRealWindow() {
        val species = SanctuarySpeciesCatalog.species.take(4)
        rule.setContent {
            MaxinesWorldTheme {
                androidx.compose.runtime.CompositionLocalProvider(com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled provides true) {
                LivingSanctuaryScreen(
                    scene = SanctuaryScene(species.mapIndexed { i, animal ->
                        SanctuaryResident(animal, animal.primaryHabitatId,
                            HabitatAnchor(.18f + .22f * i, .55f, .3f, i.toFloat(), .5f))
                    }), onBack = {},
                )
                }
            }
        }
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "t27").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            File(dir, "sanctuary.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        SanctuaryTreat.entries.forEach { treat ->
            val button = rule.onNode(hasText(treat.labelEnglish) and hasClickAction())
            button.assertIsDisplayed()
            val bounds = button.getUnclippedBoundsInRoot()
            assertTrue("${treat.name} target $bounds", bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp)
            val glyph = rule.onNodeWithTag("treat-glyph-${treat.name}", useUnmergedTree = true)
            glyph.assertIsDisplayed()
            val glyphBounds = glyph.getUnclippedBoundsInRoot()
            val fontScale = rule.activity.resources.configuration.fontScale
            val expected = if (fontScale >= 1.3f) 24.dp else 32.dp
            assertTrue("${treat.name} glyph $glyphBounds expected $expected", kotlin.math.abs((glyphBounds.right - glyphBounds.left).value - expected.value) < .1f && kotlin.math.abs((glyphBounds.bottom - glyphBounds.top).value - expected.value) < .1f)
            button.performClick()
            button.assertIsSelected()
        }
        rule.onNode(hasText(rule.activity.getString(R.string.sanctuary_language_filipino)) and hasClickAction()).performClick()
        SanctuaryTreat.entries.forEach { rule.onNode(hasText(it.labelFilipino) and hasClickAction()).assertIsDisplayed() }
    }
}
