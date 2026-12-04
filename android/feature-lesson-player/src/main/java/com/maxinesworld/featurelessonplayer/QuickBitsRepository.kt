package com.maxinesworld.featurelessonplayer

import android.content.Context
import com.maxinesworld.corenetwork.CatalogSignature
import com.maxinesworld.corenetwork.ContentEndpoints
import com.maxinesworld.coremodel.QuickBitItem
import com.maxinesworld.coremodel.QuickBitsCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class BulkDownloadProgress(
    val isRunning: Boolean = false,
    val totalVideos: Int = 0,
    val completedVideos: Int = 0,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val currentItemTitle: String? = null,
    val error: String? = null,
)

/**
 * The catalog names exact files on the household host. Redirects are disabled
 * because a redirect is either a misconfiguration or an attempt to move
 * playback or downloads off-host after the catalog was validated.
 */
internal fun quickBitsHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .build()

@Singleton
class QuickBitsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val okHttpClient: OkHttpClient = quickBitsHttpClient()

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val storageDir: File by lazy {
        File(context.filesDir, "quickbits").apply {
            if (!exists()) mkdirs()
        }
    }

    private val downloadMutex = Mutex()
    private val downloadSemaphore = Semaphore(2)

    private val _bulkProgress = MutableStateFlow(BulkDownloadProgress())
    val bulkProgress: StateFlow<BulkDownloadProgress> = _bulkProgress.asStateFlow()

    private var cachedCatalog: QuickBitsCatalog? = null

    suspend fun getCatalog(forceRefresh: Boolean = false): QuickBitsCatalog = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedCatalog != null) {
            return@withContext cachedCatalog!!
        }

        // Try fetching online catalog from Caddy server first, then fallback to bundled asset.
        // A catalog with invalid or duplicate ids is rejected so it can never replace
        // the last accepted catalog.
        var catalog: QuickBitsCatalog? = null
        try {
            val request = Request.Builder()
                .url("${ContentEndpoints.baseUrl}/quickbits/quickbits_catalog.json")
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrBlank()) {
                        val signatureRequest = Request.Builder()
                            .url("${ContentEndpoints.baseUrl}/quickbits/quickbits_catalog.json${CatalogSignature.SIGNATURE_SUFFIX}")
                            .build()
                        val signature = okHttpClient.newCall(signatureRequest).execute().use { sigResponse ->
                            if (!sigResponse.isSuccessful) {
                                throw IOException("Quick Bits signature HTTP ${sigResponse.code}")
                            }
                            sigResponse.body?.string()?.trim()
                        }
                        if (signature.isNullOrBlank() || !CatalogSignature.verifyText(body, signature)) {
                            throw IOException("Quick Bits catalog signature verification failed")
                        }
                        catalog = QuickBitsStoragePolicy.validateCatalog(
                            json.decodeFromString<QuickBitsCatalog>(body)
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Server offline, unreachable, or serving an invalid catalog: fall back.
        }

        if (catalog == null) {
            try {
                context.assets.open("quickbits_catalog.json").use { input ->
                    val text = input.bufferedReader().readText()
                    catalog = QuickBitsStoragePolicy.validateCatalog(
                        json.decodeFromString<QuickBitsCatalog>(text)
                    )
                }
            } catch (_: Exception) {
                // Keep any previously accepted catalog rather than failing the screen.
            }
        }

        val result = (catalog ?: cachedCatalog)?.withResolvedMediaUrls()
            ?: throw IOException("Failed to load Quick Bits catalog from server or assets")
        cachedCatalog = result
        result
    }

    /** One mutex per canonical target path; never evicted, so it cannot be lost mid-wait. */
    private val itemMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(target: File): Mutex =
        itemMutexes.getOrPut(target.canonicalPath) { Mutex() }

    fun getLocalFile(item: QuickBitItem): File? {
        if (!QuickBitsStoragePolicy.isValidId(item.id)) return null
        val file = QuickBitsStoragePolicy.videoFile(storageDir, item.id)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun isDownloaded(item: QuickBitItem): Boolean {
        if (!QuickBitsStoragePolicy.isValidId(item.id)) return false
        val file = QuickBitsStoragePolicy.videoFile(storageDir, item.id)
        return file.exists() && file.length() > 0L
    }

    suspend fun downloadItem(
        item: QuickBitItem,
        trustedBaseUrls: List<String> = listOfNotNull(ContentEndpoints.baseUrl, ContentEndpoints.fallbackBaseUrl),
        onProgress: ((bytesDownloaded: Long, totalBytes: Long) -> Unit)? = null,
    ): File =
        withContext(Dispatchers.IO) {
            if (!QuickBitsStoragePolicy.isValidId(item.id)) {
                throw IOException("Invalid Quick Bits id for ${item.title}")
            }
            if (!ContentEndpoints.isTrustedUrl(item.videoUrl, trustedBaseUrls)) {
                throw IOException("Refusing to download ${item.title} from an untrusted host")
            }
            val targetFile = QuickBitsStoragePolicy.videoFile(storageDir, item.id)
            // Serialize per canonical target, outside the global semaphore: two callers for the
            // same item must not share its .part file, and waiting on one item must not consume
            // a download slot (M-MEDIA2).
            mutexFor(targetFile).withLock {
                if (targetFile.exists() && targetFile.length() > 0L) {
                    return@withContext targetFile
                }

                downloadSemaphore.withPermit {
                    val tempFile = QuickBitsStoragePolicy.partialFile(storageDir, item.id)
                    if (tempFile.exists()) tempFile.delete()

                    val request = Request.Builder()
                        .url(item.videoUrl)
                        .build()

                    try {
                        okHttpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IOException("Failed to download video ${item.id}: HTTP ${response.code}")
                            }
                            val body = response.body ?: throw IOException("Empty response body for ${item.id}")
                            val expectedBytes = if (item.sizeBytes > 0) item.sizeBytes else body.contentLength()

                            body.byteStream().use { input ->
                                FileOutputStream(tempFile).use { output ->
                                    val buffer = ByteArray(8192)
                                    var read: Int
                                    var downloaded = 0L

                                    while (input.read(buffer).also { read = it } != -1) {
                                        output.write(buffer, 0, read)
                                        downloaded += read
                                        onProgress?.invoke(downloaded, expectedBytes)
                                    }
                                }
                            }

                            val writtenBytes = tempFile.length()
                            if (writtenBytes <= 0L) {
                                tempFile.delete()
                                throw IOException("Downloaded file is empty for ${item.id}")
                            }
                            // Check the closed file, not the byte counter: a truncated stream
                            // returns success from read() and would otherwise install a
                            // short video that fails to play (M-MEDIA2).
                            if (expectedBytes > 0 && writtenBytes != expectedBytes) {
                                tempFile.delete()
                                throw IOException(
                                    "Downloaded ${item.id} has $writtenBytes bytes, expected $expectedBytes"
                                )
                            }

                            // Same-directory atomic rename: never a moment where the destination
                            // is missing or half-written.
                            moveAtomically(tempFile, targetFile)
                            targetFile
                        }
                    } catch (e: Exception) {
                        if (tempFile.exists()) tempFile.delete()
                        if (e is CancellationException) throw e
                        throw IOException("Download failed for ${item.title}: ${e.message}", e)
                    }
                }
            }
        }

    private fun moveAtomically(source: File, destination: File) {
        try {
            Files.move(
                source.toPath(),
                destination.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    suspend fun downloadAll(items: List<QuickBitItem>) = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val toDownload = items.filter { !isDownloaded(it) }
            if (toDownload.isEmpty()) {
                _bulkProgress.value = BulkDownloadProgress(
                    isRunning = false,
                    totalVideos = items.size,
                    completedVideos = items.size,
                    totalBytes = items.sumOf { it.sizeBytes },
                    downloadedBytes = items.sumOf { it.sizeBytes }
                )
                return@withLock
            }

            val totalBytes = items.sumOf { it.sizeBytes }
            var currentDownloadedBytes = items.filter { isDownloaded(it) }.sumOf { it.sizeBytes }
            var completedCount = items.count { isDownloaded(it) }

            _bulkProgress.value = BulkDownloadProgress(
                isRunning = true,
                totalVideos = items.size,
                completedVideos = completedCount,
                totalBytes = totalBytes,
                downloadedBytes = currentDownloadedBytes,
                currentItemTitle = toDownload.firstOrNull()?.title
            )

            for (item in toDownload) {
                var itemPrevBytes = 0L
                try {
                    _bulkProgress.value = _bulkProgress.value.copy(
                        currentItemTitle = item.title
                    )
                    downloadItem(item) { bytesDownloaded, _ ->
                        val delta = bytesDownloaded - itemPrevBytes
                        itemPrevBytes = bytesDownloaded
                        currentDownloadedBytes += delta
                        _bulkProgress.value = _bulkProgress.value.copy(
                            downloadedBytes = currentDownloadedBytes
                        )
                    }
                    completedCount++
                    _bulkProgress.value = _bulkProgress.value.copy(
                        completedVideos = completedCount
                    )
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    _bulkProgress.value = _bulkProgress.value.copy(
                        error = "Failed downloading: ${item.title}"
                    )
                }
            }

            _bulkProgress.value = _bulkProgress.value.copy(
                isRunning = false,
                currentItemTitle = null
            )
        }
    }

    suspend fun clearAllDownloads(): Boolean = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            var allSuccess = true
            storageDir.listFiles()?.forEach { file ->
                if (file.isFile && !file.delete()) {
                    allSuccess = false
                }
            }
            _bulkProgress.value = BulkDownloadProgress()
            allSuccess
        }
    }

    fun getStorageMetrics(): Pair<Int, Long> {
        var count = 0
        var totalBytes = 0L
        storageDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".mp4") && file.length() > 0L) {
                count++
                totalBytes += file.length()
            }
        }
        return Pair(count, totalBytes)
    }
}

/**
 * The catalogs — bundled asset and anything served by the content host — store media
 * paths relative to that host, so no address is baked into the repository or the APK.
 * Absolute URLs are left alone, which keeps older catalogs working unchanged.
 */
internal fun QuickBitsCatalog.withResolvedMediaUrls(
    baseUrl: String = ContentEndpoints.baseUrl,
): QuickBitsCatalog = copy(
    items = items.mapNotNull { item ->
        val videoUrl = ContentEndpoints.resolve(item.videoUrl, baseUrl)
            ?: return@mapNotNull null
        val rawThumbnail = item.thumbnailUrl
        val thumbnailUrl = rawThumbnail?.let { ContentEndpoints.resolve(it, baseUrl) }
        if (rawThumbnail != null && thumbnailUrl == null) return@mapNotNull null
        item.copy(videoUrl = videoUrl, thumbnailUrl = thumbnailUrl)
    },
)
