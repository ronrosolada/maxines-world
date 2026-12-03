package com.maxinesworld.featurelessonplayer

import com.maxinesworld.coremodel.QuickBitsCatalog
import java.io.File

/**
 * P4-T1: Quick Bits ids arrive from remote JSON, so they are untrusted input.
 * Accept only single-segment ASCII ids and rebuild every file path inside the
 * cache directory so a crafted id cannot escape it.
 */
internal object QuickBitsStoragePolicy {

    private val ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")

    fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)

    fun requireValidId(id: String) {
        require(isValidId(id)) { "Invalid Quick Bits id" }
    }

    /**
     * Returns [catalog] when every id is valid and unique; throws otherwise so
     * the caller can keep the previously accepted catalog.
     */
    fun validateCatalog(catalog: QuickBitsCatalog): QuickBitsCatalog {
        val ids = catalog.items.map { it.id }
        require(ids.all(::isValidId)) { "Quick Bits catalog contains an invalid id" }
        require(ids.size == ids.toSet().size) { "Quick Bits catalog contains duplicate ids" }
        return catalog
    }

    /** Canonical file inside [cacheDir] for [id] plus [suffix]. */
    fun fileIn(cacheDir: File, id: String, suffix: String): File {
        requireValidId(id)
        val dir = cacheDir.canonicalFile
        val file = File(dir, "$id$suffix").canonicalFile
        require(file.parentFile == dir) { "Quick Bits path escapes the cache directory" }
        return file
    }

    fun videoFile(cacheDir: File, id: String): File = fileIn(cacheDir, id, ".mp4")

    fun partialFile(cacheDir: File, id: String): File = fileIn(cacheDir, id, ".mp4.part")
}
