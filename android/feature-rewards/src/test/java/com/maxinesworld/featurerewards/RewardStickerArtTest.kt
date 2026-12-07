package com.maxinesworld.featurerewards

import org.junit.Assert.assertEquals
import org.junit.Test

class RewardStickerArtTest {
    @Test fun activationSetIsTheExactApproved61Ids() {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(RewardStickerArt.catalogIds.sorted().joinToString("\n").toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(61, RewardStickerArt.catalogIds.size)
        assertEquals("abefa5fd2dee1261114b03858cbef72980e9eeb8a755d08b82a5b7cf11968ae1", digest)
        for (id in RewardStickerArt.catalogIds) {
            org.junit.Assert.assertNotNull(RewardStickerArt.resourceFor(id))
            assertEquals("reward_sticker_$id", badgeArtworkResourceName(id))
        }
        org.junit.Assert.assertNull(RewardStickerArt.resourceFor("amphibian_kaloula_walteri"))
    }

    @Test fun knownCatalogIdUsesApprovedResourceName() {
        assertEquals("reward_sticker_mammal_tarsier", badgeArtworkResourceName("mammal_tarsier"))
    }

    @Test fun unmatchedAndUnknownIdsRetainLegacyLookup() {
        for (id in listOf("reptile_box_turtle", "milestone_first_steps", "unknown")) {
            assertEquals("animal_$id", badgeArtworkResourceName(id))
        }
    }
}
