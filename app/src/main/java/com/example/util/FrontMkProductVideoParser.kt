package com.example.util

import java.net.URI

/**
 * Validates and extracts video identifiers from standard HTTPS product video links
 * (watch URLs, short links, vertical shorts, and embed URLs) for the FrontMK product gallery.
 */
object FrontMkProductVideoParser {

    private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

    private val ALLOWED_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtu.be",
        "www.youtu.be",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com"
    )

    /**
     * Extracts a strictly validated 11-character video ID, or returns null if the URL
     * is empty, malformed, non-HTTPS, or not from a supported video host.
     */
    fun extractVideoId(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in ALLOWED_HOSTS) return null

        val pathSegments = uri.path.orEmpty()
            .split('/')
            .filter { it.isNotBlank() }

        val candidate: String? = when {
            host == "youtu.be" || host == "www.youtu.be" -> {
                pathSegments.firstOrNull()
            }
            pathSegments.firstOrNull() == "watch" -> {
                extractQueryParam(uri.rawQuery, "v")
            }
            pathSegments.size >= 2 && pathSegments[0] in setOf("shorts", "embed", "live", "v") -> {
                pathSegments[1]
            }
            else -> {
                extractQueryParam(uri.rawQuery, "v")
            }
        }

        val cleanId = candidate?.trim()?.take(11) ?: return null
        return cleanId.takeIf { VIDEO_ID_REGEX.matches(it) }
    }

    fun isValidVideoLink(rawUrl: String?): Boolean = extractVideoId(rawUrl) != null

    fun normalizeCanonicalUrl(rawUrl: String?): String {
        val id = extractVideoId(rawUrl) ?: return ""
        return "https://www.youtube.com/watch?v=$id"
    }

    fun thumbnailUrl(videoId: String): String =
        "https://img.youtube.com/vi/$videoId/hqdefault.jpg"

    fun highResThumbnailUrl(videoId: String): String =
        "https://img.youtube.com/vi/$videoId/sddefault.jpg"

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        return rawQuery.split('&')
            .firstNotNullOfOrNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null
                else {
                    val k = pair.substring(0, idx)
                    if (k == key) pair.substring(idx + 1) else null
                }
            }
    }
}
