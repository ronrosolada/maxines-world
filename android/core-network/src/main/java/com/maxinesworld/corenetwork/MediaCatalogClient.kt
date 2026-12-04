package com.maxinesworld.corenetwork

import com.maxinesworld.coremodel.MediaCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Fetches the small media catalog; media bytes are downloaded separately. */
class MediaCatalogClient(
    private val client: OkHttpClient,
    private val parser: MediaCatalogParser = MediaCatalogParser(),
    private val verifySignatures: Boolean = true,
) {
    suspend fun fetch(url: String): MediaCatalog = parse(fetchRaw(url))

    suspend fun fetchRaw(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Media catalog request failed: HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Media catalog response had no body")
            val raw = body.string()
            if (verifySignatures) verifySignature(url, raw)
            raw
        }
    }

    /** Fetches the detached signature beside the catalog and checks it before parsing. */
    private fun verifySignature(catalogUrl: String, raw: String) {
        val signatureUrl = catalogUrl + CatalogSignature.SIGNATURE_SUFFIX
        val request = Request.Builder().url(signatureUrl).get().build()
        val signature = try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Catalog signature request failed: HTTP ${response.code}")
                }
                response.body?.string()?.trim()
                    ?: throw IOException("Catalog signature response had no body")
            }
        } catch (e: IOException) {
            throw IOException("Catalog signature unavailable: ${e.message}", e)
        }
        if (!CatalogSignature.verifyText(raw, signature)) {
            throw IOException("Catalog signature verification failed")
        }
    }

    fun parse(raw: String): MediaCatalog = parser.parse(raw)
}
