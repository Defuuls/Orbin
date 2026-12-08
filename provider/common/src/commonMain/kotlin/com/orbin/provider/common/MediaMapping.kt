package com.orbin.provider.common

import com.orbin.core.model.MediaType
import com.orbin.provider.api.UriParts

/**
 * The media rules every engine shares: which server-given names and paths are safe to put in a
 * URL, how a file's type is read, and how its shown name is cleaned. Engines give their files in
 * two forms - a bare server name plus extension (vichan) or a path or absolute URL (LynxChan) - so
 * both forms are here. Each rule exists once so a fix reaches every engine.
 */
object MediaMapping {
    /** Server file names: digits on 4chan, a few more characters on some vichan forks. */
    private val SAFE_SERVER_NAME = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val SAFE_EXTENSION = Regex("^\\.[A-Za-z0-9]{1,8}$")

    private const val HEX_RADIX = 16
    private const val NIBBLE_BITS = 4
    private const val PERCENT_ESCAPE_LENGTH = 3

    /**
     * Whether a server [name] and its [extension] (with its dot, or empty) can be pasted into a
     * media URL. A hostile or broken site could otherwise add path segments, a query or a
     * fragment through either field.
     */
    fun isSafeServerName(
        name: String,
        extension: String?,
    ): Boolean = SAFE_SERVER_NAME.matches(name) && (extension.isNullOrEmpty() || SAFE_EXTENSION.matches(extension))

    /**
     * A site-relative path or absolute URL the engine returned for a file, if it is safe to
     * request: a root-relative path with no traversal, query, fragment or encoded slash, or an
     * `https` URL on a host [isAllowedHost] accepts, with no traversal. Whitespace around it is
     * trimmed; null when unsafe.
     */
    fun safeLocation(
        raw: String?,
        isAllowedHost: (String) -> Boolean,
    ): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value.hasUnsafeCharacters()) return null
        return if (value.startsWith('/')) {
            val lower = value.lowercase()
            val hasUnsafeRelative =
                value.startsWith("//") ||
                    value.contains('?') ||
                    value.contains('#') ||
                    lower.contains("%2f") ||
                    lower.contains("%5c")
            val decoded = if (hasUnsafeRelative) null else percentDecode(value)
            val isSafePath = decoded != null && decoded.split('/').none { it == "." || it == ".." }
            value.takeIf { isSafePath }
        } else {
            val uri = UriParts.parse(value)
            val host = uri?.host
            val decodedPath = uri?.path?.let(::percentDecode)
            val hasTraversal = decodedPath == null || decodedPath.split('/').any { it == "." || it == ".." }
            val isAllowedAbsoluteUrl =
                !hasTraversal &&
                    uri.scheme.equals("https", ignoreCase = true) &&
                    host != null &&
                    isAllowedHost(host)
            value.takeIf { isAllowedAbsoluteUrl }
        }
    }

    /** A [safeLocation] as a full URL: absolute URLs as given, paths on [siteUrl]. */
    fun resolveLocation(
        siteUrl: String,
        location: String,
    ): String =
        if (location.startsWith("https://", ignoreCase = true)) {
            location
        } else {
            siteUrl.trimEnd('/') + location
        }

    /** The last path segment of a location, without any query; may be empty. */
    fun fileNameOf(location: String): String =
        UriParts.parse(location)?.path.orEmpty().substringAfterLast('/').ifBlank {
            location.substringAfterLast('/')
        }

    /**
     * A poster's original file name made safe to show and to suggest when saving: no directory
     * part, no `..`, no control characters, no leading dots. [fallback] when nothing is left.
     */
    fun cleanFileName(
        raw: String?,
        fallback: String,
    ): String {
        val stripped =
            raw
                ?.replace('\\', '/')
                ?.substringAfterLast('/')
                ?.replace("..", "")
                ?.filterNot { it.isISOControl() }
                ?.trim()
                ?.trimStart('.')
        return stripped?.takeIf { it.isNotEmpty() } ?: fallback
    }

    /** The type named by a file [extension], with or without its dot, ignoring case. */
    fun typeFromExtension(extension: String): MediaType =
        when (extension.removePrefix(".").lowercase()) {
            "jpg", "jpeg", "png", "webp", "bmp" -> MediaType.IMAGE
            "gif", "apng" -> MediaType.ANIMATED_IMAGE
            "webm", "mp4", "mov", "mkv" -> MediaType.VIDEO
            "mp3", "ogg", "opus", "flac", "wav", "m4a" -> MediaType.AUDIO
            else -> MediaType.UNKNOWN
        }

    /** The type named by a MIME type, exactly as the site gave it. */
    fun typeFromMime(mime: String): MediaType =
        when {
            mime.startsWith("image/gif") -> MediaType.ANIMATED_IMAGE
            mime.startsWith("image/") -> MediaType.IMAGE
            mime.startsWith("video/") -> MediaType.VIDEO
            mime.startsWith("audio/") -> MediaType.AUDIO
            else -> MediaType.UNKNOWN
        }

    /** A file extension, without its dot, for a MIME type; the subtype when unknown, else `bin`. */
    fun extensionFromMime(mime: String): String =
        when (mime) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "video/webm" -> "webm"
            "video/mp4" -> "mp4"
            "audio/mpeg" -> "mp3"
            "audio/ogg" -> "ogg"
            else -> mime.substringAfter('/', missingDelimiterValue = "bin")
        }

    /**
     * Control characters, whitespace and a backslash each either break URL resolution or are an
     * escaping or traversal attempt.
     */
    private fun String.hasUnsafeCharacters(): Boolean = any { it.isISOControl() || it.isWhitespace() } || contains("\\")

    private fun percentDecode(input: String): String? {
        if ('%' !in input) return input
        val out = StringBuilder(input.length)
        var i = 0
        var valid = true
        while (i < input.length && valid) {
            val ch = input[i]
            if (ch == '%') {
                val hi = input.getOrNull(i + 1)?.digitToIntOrNull(HEX_RADIX)
                val lo = input.getOrNull(i + 2)?.digitToIntOrNull(HEX_RADIX)
                if (hi == null || lo == null) {
                    valid = false
                } else {
                    out.append(((hi shl NIBBLE_BITS) or lo).toChar())
                    i += PERCENT_ESCAPE_LENGTH
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString().takeIf { valid }
    }
}
