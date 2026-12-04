package com.maxinesworld.featurelessonplayer

import com.maxinesworld.coremodel.QuickBitItem
import com.maxinesworld.coremodel.QuickBitsCatalog
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class QuickBitsCatalogParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Test
    fun `parse sample catalog json correctly`() {
        val sampleJson = """
        {
          "version": 1,
          "section": "Quick Bits",
          "targetAge": "8-10",
          "totalCount": 2,
          "totalSizeBytes": 25000000,
          "totalSizeMb": 23.84,
          "categories": ["animals", "space"],
          "items": [
            {
              "id": "qb_animals_5yHeg5hnq4Q",
              "videoId": "5yHeg5hnq4Q",
              "title": "Reindeer Fun Facts! 🦌",
              "channel": "Nat Geo Kids",
              "category": "animals",
              "durationSeconds": 75,
              "sizeBytes": 10000000,
              "sizeMb": 9.54,
              "resolution": "854x480",
              "videoUrl": "quickbits/qb_animals_5yHeg5hnq4Q.mp4",
              "thumbnailUrl": "quickbits/qb_animals_5yHeg5hnq4Q.jpg"
            },
            {
              "id": "qb_space_0MzWiKjSr9I",
              "videoId": "0MzWiKjSr9I",
              "title": "What Is a Nebula in Deep Space?",
              "channel": "NASA Space Place",
              "category": "space",
              "durationSeconds": 169,
              "sizeBytes": 15000000,
              "sizeMb": 14.30,
              "resolution": "854x480",
              "videoUrl": "https://cdn.example.test/quickbits/qb_space_0MzWiKjSr9I.mp4",
              "thumbnailUrl": "https://cdn.example.test/quickbits/qb_space_0MzWiKjSr9I.jpg"
            }
          ]
        }
        """.trimIndent()

        val catalog = json.decodeFromString<QuickBitsCatalog>(sampleJson)
        assertEquals(1, catalog.version)
        assertEquals("Quick Bits", catalog.section)
        assertEquals(2, catalog.items.size)
        assertEquals("qb_animals_5yHeg5hnq4Q", catalog.items[0].id)
        assertEquals("animals", catalog.items[0].category)
        assertEquals(75, catalog.items[0].durationSeconds)
        assertEquals("Nat Geo Kids", catalog.items[0].channel)
        assertEquals("space", catalog.items[1].category)
        assertEquals(15000000L, catalog.items[1].sizeBytes)
    }

    @Test
    fun `relative catalog paths resolve against the given content host`() {
        val catalog = QuickBitsCatalog(
            version = 1,
            section = "Quick Bits",
            items = listOf(
                QuickBitItem(
                    id = "qb_animals_5yHeg5hnq4Q",
                    title = "Reindeer Fun Facts",
                    category = "animals",
                    durationSeconds = 75,
                    videoUrl = "quickbits/qb_animals_5yHeg5hnq4Q.mp4",
                    thumbnailUrl = "quickbits/qb_animals_5yHeg5hnq4Q.jpg",
                ),
            ),
        )

        val resolved = catalog.withResolvedMediaUrls("http://content.test")

        assertEquals(
            "http://content.test/quickbits/qb_animals_5yHeg5hnq4Q.mp4",
            resolved.items.single().videoUrl,
        )
        assertEquals(
            "http://content.test/quickbits/qb_animals_5yHeg5hnq4Q.jpg",
            resolved.items.single().thumbnailUrl,
        )
    }

    @Test
    fun `absolute catalog urls stay unchanged on the trusted host`() {
        val catalog = QuickBitsCatalog(
            version = 1,
            section = "Quick Bits",
            items = listOf(
                QuickBitItem(
                    id = "qb_space_0MzWiKjSr9I",
                    title = "What Is a Nebula",
                    category = "space",
                    durationSeconds = 169,
                    videoUrl = "https://content.test/qb_space_0MzWiKjSr9I.mp4",
                ),
            ),
        )

        val resolved = catalog.withResolvedMediaUrls("http://content.test")

        assertEquals(
            "https://content.test/qb_space_0MzWiKjSr9I.mp4",
            resolved.items.single().videoUrl,
        )
        assertNull(resolved.items.single().thumbnailUrl)
    }

    @Test
    fun `catalog items pointing off the trusted host are dropped`() {
        val catalog = QuickBitsCatalog(
            version = 1,
            section = "Quick Bits",
            items = listOf(
                QuickBitItem(
                    id = "qb_space_evil",
                    title = "Off-host video",
                    category = "space",
                    durationSeconds = 10,
                    videoUrl = "https://cdn.example.test/evil.mp4",
                ),
                QuickBitItem(
                    id = "qb_space_thumb",
                    title = "Off-host thumbnail",
                    category = "space",
                    durationSeconds = 10,
                    videoUrl = "quickbits/good.mp4",
                    thumbnailUrl = "https://cdn.example.test/evil.jpg",
                ),
                QuickBitItem(
                    id = "qb_space_good",
                    title = "Good",
                    category = "space",
                    durationSeconds = 10,
                    videoUrl = "quickbits/good.mp4",
                ),
            ),
        )

        val resolved = catalog.withResolvedMediaUrls("http://content.test")

        assertEquals(listOf("qb_space_good"), resolved.items.map { it.id })
        assertEquals("http://content.test/quickbits/good.mp4", resolved.items.single().videoUrl)
    }

    @Test
    fun `category filtering works as expected`() {
        val items = listOf(
            QuickBitItem(id = "1", title = "Lion", category = "animals", durationSeconds = 30, videoUrl = "url1"),
            QuickBitItem(id = "2", title = "Stars", category = "space", durationSeconds = 40, videoUrl = "url2"),
            QuickBitItem(id = "3", title = "Math", category = "math", durationSeconds = 50, videoUrl = "url3")
        )

        val animals = items.filter { it.category.equals("animals", ignoreCase = true) }
        val space = items.filter { it.category.equals("space", ignoreCase = true) }
        val all = items

        assertEquals(1, animals.size)
        assertEquals("Lion", animals[0].title)
        assertEquals(1, space.size)
        assertEquals(3, all.size)
    }
}
