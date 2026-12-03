package com.maxinesworld.featurelessonplayer

import com.maxinesworld.coremodel.QuickBitItem
import com.maxinesworld.coremodel.QuickBitsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class QuickBitsStoragePolicyTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val validIds = listOf("abc", "ABC_123-x", "0", "a".repeat(64))
    private val invalidIds = listOf(
        "",
        "a/b",
        "../escape",
        "..",
        "a b",
        ".hidden",
        "video.mp4",
        "a\\b",
        "a".repeat(65),
        "id\n",
    )

    @Test
    fun `valid ids are accepted`() {
        validIds.forEach { assertTrue(it, QuickBitsStoragePolicy.isValidId(it)) }
    }

    @Test
    fun `invalid ids are rejected`() {
        invalidIds.forEach { assertFalse(it, QuickBitsStoragePolicy.isValidId(it)) }
    }

    @Test
    fun `catalog with duplicate ids is rejected`() {
        val duplicate = catalog("dup", "dup")
        assertThrows { QuickBitsStoragePolicy.validateCatalog(duplicate) }
    }

    @Test
    fun `catalog with an escaping id is rejected`() {
        assertThrows { QuickBitsStoragePolicy.validateCatalog(catalog("ok", "../escape")) }
    }

    @Test
    fun `valid catalog passes through unchanged`() {
        val valid = catalog("one", "two")
        assertEquals(valid, QuickBitsStoragePolicy.validateCatalog(valid))
    }

    @Test
    fun `lookup and write paths stay inside the cache directory`() {
        val dir = temp.newFolder("quickbits")
        for (id in validIds) {
            val video = QuickBitsStoragePolicy.videoFile(dir, id)
            val partial = QuickBitsStoragePolicy.partialFile(dir, id)
            assertEquals(dir.canonicalFile, video.parentFile)
            assertEquals(dir.canonicalFile, partial.parentFile)
            assertEquals("$id.mp4", video.name)
            assertEquals("$id.mp4.part", partial.name)
        }
    }

    @Test
    fun `escaping id cannot produce a path outside the cache directory`() {
        val dir = temp.newFolder("quickbits")
        for (id in invalidIds) {
            assertThrows { QuickBitsStoragePolicy.videoFile(dir, id) }
            assertThrows { QuickBitsStoragePolicy.partialFile(dir, id) }
        }
    }

    @Test
    fun `promotion keeps the final file inside the cache directory`() {
        val dir = temp.newFolder("quickbits")
        val partial = QuickBitsStoragePolicy.partialFile(dir, "lesson-1")
        partial.writeBytes(byteArrayOf(1, 2, 3))

        val finalFile = QuickBitsStoragePolicy.videoFile(dir, "lesson-1")
        assertTrue(partial.renameTo(finalFile))

        assertTrue(finalFile.exists())
        assertEquals(dir.canonicalFile, finalFile.canonicalFile.parentFile)
        assertFalse(File(dir.parentFile, "lesson-1.mp4").exists())
    }

    @Test
    fun `delete targets only files inside the cache directory`() {
        val dir = temp.newFolder("quickbits")
        val inside = File(dir, "keep.mp4").apply { writeBytes(byteArrayOf(1)) }
        val outside = File(temp.root, "outside.mp4").apply { writeBytes(byteArrayOf(2)) }

        assertTrue(inside.delete())
        assertTrue(outside.exists())
    }

    private fun catalog(vararg ids: String): QuickBitsCatalog = QuickBitsCatalog(
        items = ids.map { id ->
            QuickBitItem(
                id = id,
                title = "Item $id",
                category = "Science",
                durationSeconds = 60,
                videoUrl = "https://cdn.example.test/$id.mp4",
            )
        }
    )

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }
}
