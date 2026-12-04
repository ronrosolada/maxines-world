package com.maxinesworld.corecontent

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the declared language of every bundled Assessment Arena pack.
 *
 * The app reads this field to choose child-facing copy and TTS. A pack id is not
 * a language contract: ids such as math-g3-ph and gmrc-g3-ph contain no
 * "filipino" marker yet still need Filipino copy. This test keeps catalog and
 * pack-file metadata in lockstep.
 */
class ArenaCatalogLanguageTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun arenaDir(): File {
        val candidates = listOf(
            File("../app/src/main/assets/assessment-packs"),
            File("app/src/main/assets/assessment-packs"),
            File("android/app/src/main/assets/assessment-packs")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate assessment-packs. Tried: " +
                candidates.joinToString { it.absolutePath })
    }

    @Test
    fun `catalog and pack files agree on a closed language set`() {
        val dir = arenaDir()
        val catalog = json.parseToJsonElement(File(dir, "catalog.json").readText()).jsonObject
        val packs = catalog.getValue("packs").jsonArray
        val seen = mutableSetOf<String>()

        assertEquals(18, packs.size)
        for (entry in packs) {
            val meta = entry.jsonObject
            val id = meta.getValue("id").jsonPrimitive.content
            val file = meta.getValue("file").jsonPrimitive.content
            val catalogLanguage = meta.getValue("language").jsonPrimitive.content
            assertTrue("$id has an unsupported language: $catalogLanguage", catalogLanguage in setOf("en", "fil"))

            val packFile = File(dir, File(file).name)
            assertTrue("Missing pack file for $id: $packFile", packFile.isFile)
            val pack = json.parseToJsonElement(packFile.readText()).jsonObject
            assertEquals(id, pack.getValue("id").jsonPrimitive.content)
            assertEquals(
                "Catalog and pack language disagree for $id",
                catalogLanguage,
                pack.getValue("language").jsonPrimitive.content,
            )
            seen += catalogLanguage
        }

        assertEquals(setOf("en", "fil"), seen)
        val filipinoPackIds = setOf(
            "filipino-g3-ph",
            "filipino-g3-sg",
            "filipino-g3-us",
            "gmrc-g3-ph",
            "makabansa-g3-ph",
            "math-g3-ph",
            "science-g3-ph",
        )
        for (entry in packs) {
            val meta = entry.jsonObject
            val id = meta.getValue("id").jsonPrimitive.content
            if (id in filipinoPackIds) {
                assertEquals("$id should declare Filipino", "fil", meta.getValue("language").jsonPrimitive.content)
            } else {
                assertEquals("$id should declare English", "en", meta.getValue("language").jsonPrimitive.content)
            }
        }
    }
}
