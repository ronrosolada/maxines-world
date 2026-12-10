package com.maxinesworld.featurechildhome

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeStickerArtworkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun wonCompactSlotShowsAnimalButUnknownKeepsNeutralPaw() = checkSlot(wide = false)

    @Test fun wonWideSlotShowsAnimalButUnknownKeepsNeutralPaw() = checkSlot(wide = true)

    @Test fun wideSlotResolvesTheApprovedDrawableNotTheLegacyAnimal() {
        val context = rule.activity
        val id = resolveStickerDrawable(context, StickerUi("mammal_tarsier", won = true))
        org.junit.Assert.assertEquals("reward_sticker_mammal_tarsier", id?.let(context.resources::getResourceEntryName))
    }

    private fun checkSlot(wide: Boolean) {
        var badgeId by mutableStateOf("mammal_tarsier")
        rule.setContent {
            MaxinesWorldTheme {
                val stickers = WildlifeStickersUi(1, 63, listOf(StickerUi(badgeId, won = true)))
                if (wide) WideWildlifeStickersCard(stickers, questComplete = false, onOpenCollection = {})
                else WildlifeStickersPreview(stickers, onOpenCollection = {})
            }
        }

        fun countPixels(id: String, predicate: (Float, Float, Float) -> Boolean): Int {
            val pixels = rule.onNodeWithContentDescription("$id collected sticker").captureToImage().toPixelMap()
            return (0 until pixels.height).sumOf { y ->
                (0 until pixels.width).count { x -> pixels[x, y].let { predicate(it.red, it.green, it.blue) } }
            }
        }
        val fur = countPixels("mammal_tarsier") { r, g, b -> r in 0.23f..0.78f && r > g + 0.09f && g > b + 0.04f }
        assertTrue("Won Tarsier slot should render copper fur ($fur pixels)", fur > 20)

        rule.runOnIdle { badgeId = "unknown_test_badge" }
        val paw = countPixels("unknown_test_badge") { r, g, b -> g > r + 0.14f && b > r + 0.10f }
        assertTrue("Unknown collected sticker should show a neutral teal paw ($paw pixels)", paw > 20)
    }
}
