package com.maxinesworld.featurerewards

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * T3.1: the Living Sanctuary used to compare `badge_mammal_tarsier` (species
 * catalog) against `mammal_tarsier` (earned id from badge_catalog.json), so no
 * animal ever matched and the scene stayed empty. Guard the two sides against
 * drifting apart again.
 */
class SanctuaryCatalogConsistencyTest {

    private fun catalogFile(): File {
        val candidates = listOf(
            File("../app/src/main/assets/badge_catalog.json"),
            File("app/src/main/assets/badge_catalog.json"),
            File("android/app/src/main/assets/badge_catalog.json"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate badge_catalog.json. Tried: " + candidates.joinToString { it.absolutePath })
    }

    private fun catalogIds(): Set<String> =
        Json.parseToJsonElement(catalogFile().readText()).jsonArray
            .mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.content }
            .toSet()

    @Test
    fun `every sanctuary species badge id exists in the shipped badge catalog`() {
        val ids = catalogIds()
        assertEquals("badge catalog size", 63, ids.size)
        val orphans = SanctuarySpeciesCatalog.species
            .map { it.badgeId }
            .filterNot { it in ids }
        assertTrue("Sanctuary species missing from badge_catalog.json: $orphans", orphans.isEmpty())
    }

    @Test
    fun `an earned catalog badge plus its habitat shows one resident`() {
        val scene = SanctuarySceneEngine().build(
            unlockedHabitats = setOf("sanctuary-meadow"),
            earnedBadges = setOf("mammal_tarsier"),
            dateSeed = 7,
        )
        assertEquals(1, scene.residents.size)
        assertEquals("mammal_tarsier", scene.residents.single().species.badgeId)
    }
}
