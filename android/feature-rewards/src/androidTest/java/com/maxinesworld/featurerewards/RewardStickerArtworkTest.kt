package com.maxinesworld.featurerewards

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.theme.LeafGreen
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.CollectibleBadge
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class RewardStickerArtworkTest {
    @get:Rule val rule = createComposeRule()

    private fun badge(id: String, collected: Boolean = true) = CollectibleBadge(
        id = id, biome = "forest_friends", name = id, title = "Test sticker",
        funFact = "An animal fact.", isCollected = collected,
    )

    @Test fun allApprovedMappingsDecodeOfflineAndFallbacksRemainUnmapped() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(61, RewardStickerArt.catalogIds.size)
        for (id in RewardStickerArt.catalogIds) {
            val resource = resolveBadgeArtwork(id) { error("Approved art must precede legacy lookup") }
            assertEquals(RewardStickerArt.resourceFor(id), resource)
            assertEquals("reward_sticker_$id", context.resources.getResourceEntryName(resource))
            val bitmap = BitmapFactory.decodeResource(context.resources, resource)
            assertNotNull(id, bitmap)
            assertEquals(256, bitmap.width)
            assertEquals(256, bitmap.height)
            assertTrue(bitmap.hasAlpha())
            bitmap.recycle()
        }
        @Suppress("DiscouragedApi")
        val turtle = context.resources.getIdentifier("animal_reptile_box_turtle", "drawable", context.packageName)
        assertTrue("Existing turtle art remains available", turtle != 0)
        assertEquals(turtle, resolveBadgeArtwork("reptile_box_turtle") { name ->
            context.resources.getIdentifier(name, "drawable", context.packageName)
        })
        assertEquals(0, resolveBadgeArtwork("unknown") { 0 })
        for (id in listOf("reptile_box_turtle", "milestone_first_steps", "unknown")) {
            assertNull(RewardStickerArt.resourceFor(id))
            assertEquals("animal_$id", badgeArtworkResourceName(id))
        }
    }

    @Test fun earnedAndFallbackArtworkPreserveNamesWhileLockedArtStaysHidden() {
        rule.setContent {
            MaxinesWorldTheme {
                Column {
                    BadgeArtwork(badge("mammal_tarsier"), Modifier.size(80.dp), LeafGreen)
                    BadgeArtwork(badge("reptile_box_turtle"), Modifier.size(80.dp), LeafGreen)
                    BadgeArtwork(badge("unknown"), Modifier.size(80.dp), LeafGreen)
                    BadgeCard(badge("bird_eagle", collected = false))
                }
            }
        }
        for (id in listOf("mammal_tarsier", "reptile_box_turtle", "unknown")) {
            rule.onNodeWithContentDescription("$id sticker").assertExists()
        }
        rule.onNodeWithContentDescription("bird_eagle sticker", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun revealUsesMappedArtOffline() {
        rule.setContent {
            MaxinesWorldTheme {
                CompositionLocalProvider(LocalAnimationsDisabled provides true) {
                    BadgeRevealScreen(badge("mammal_tarsier"), ChallengeProgress(), {}, {})
                }
            }
        }
        rule.onNodeWithContentDescription("mammal_tarsier sticker", useUnmergedTree = true).assertExists()
    }

    @Test fun detailFrontUsesTheSharedArtworkSeam() {
        rule.setContent {
            MaxinesWorldTheme {
                CompositionLocalProvider(LocalAnimationsDisabled provides true) {
                    BadgeFlipCard(badge("mammal_tarsier"), LeafGreen, Modifier.size(300.dp))
                }
            }
        }
        rule.onNodeWithContentDescription("mammal_tarsier sticker", useUnmergedTree = true).assertExists()
    }
}
