package com.maxinesworld.featurerewards

import com.maxinesworld.coremodel.BadgeBiome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L15/F21: every biome header carries its own glyph, never a shared Park fallback. */
class BiomeHeaderIconTest {

    @Test
    fun everyBiomeHeaderHasADistinctIcon() {
        val names = BadgeBiome.entries.associateWith { biomeHeaderIcon(it).name }
        assertEquals(
            "biome header icons must be distinct: $names",
            BadgeBiome.entries.size,
            names.values.toSet().size,
        )
    }

    @Test
    fun biomeHeaderIconsUseTheRoundedSet() {
        BadgeBiome.entries.forEach { biome ->
            val name = biomeHeaderIcon(biome).name
            assertTrue("$biome uses $name, expected a Rounded icon", name.startsWith("Rounded."))
        }
    }
}
