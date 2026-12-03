package com.maxinesworld.corenetwork

/**
 * Resolves the optional-media host from build configuration instead of source code.
 *
 * The address is supplied at build time through the gradle properties
 * `maxines.contentBaseUrl` (default `http://maxines.home`) and
 * `maxines.contentFallbackBaseUrl` (blank disables fallback), so the repository and
 * the packaged catalog carry a DNS name rather than a LAN address. On the tablet the
 * name resolves through the household resolver; anywhere else it resolves to nothing,
 * and the app falls back to its bundled content.
 */
object ContentEndpoints {

    /** Primary content host, normalised without a trailing slash. */
    val baseUrl: String = BuildConfig.CONTENT_BASE_URL.trim().trimEnd('/')

    /** Optional second host used when the primary is unreachable; null when unset. */
    val fallbackBaseUrl: String? = BuildConfig.CONTENT_FALLBACK_BASE_URL
        .trim()
        .trimEnd('/')
        .takeIf { it.isNotEmpty() && it != baseUrl }

    /**
     * Turns a catalog path into an absolute URL against [base].
     * Values that are already absolute pass through untouched, so a catalog served by
     * the content host keeps working whether it stores paths or full URLs.
     */
    fun resolve(pathOrUrl: String, base: String = baseUrl): String = when {
        pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://") -> pathOrUrl
        pathOrUrl.startsWith("/") -> base + pathOrUrl
        else -> "$base/$pathOrUrl"
    }

    /**
     * Returns [url] plus, when a fallback host is configured, the same path on that host.
     * Order matters: the primary is always tried first.
     */
    fun candidates(url: String): List<String> {
        val fallback = fallbackBaseUrl ?: return listOf(url)
        val alternate = swapBase(url, baseUrl, fallback) ?: return listOf(url)
        return listOf(url, alternate)
    }

    /**
     * Rewrites [url] from [fromBase] onto [toBase], preserving the path.
     * Returns null when [url] does not sit under [fromBase].
     */
    fun swapBase(url: String, fromBase: String, toBase: String): String? =
        if (url.startsWith(fromBase)) toBase + url.removePrefix(fromBase) else null
}
