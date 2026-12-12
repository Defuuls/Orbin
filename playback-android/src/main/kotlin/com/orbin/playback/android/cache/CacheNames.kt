package com.orbin.playback.android.cache

import java.io.File
import java.security.MessageDigest

/**
 * How a remote URL maps to files in the cache folder. The same URL, query included, is always the
 * same entry; a different query is a different entry.
 *
 * - `<key>.<ext>` is the finished file.
 * - `<key>.<ext>.meta` beside it records the expected length and the origin's content type, so a
 *   truncated file is recognised and the type can be served again.
 * - `<key>.<ext>.part` is a download in progress. It never outlives the process.
 *
 * The key is the SHA-256 of the URL. It is also the loopback path's id, which the spec says is not
 * a secret.
 */
object CacheNames {
    /** Extensions kept from the URL path, as the spec lists them. */
    val VIDEO_EXTENSIONS = setOf("webm", "mp4", "m4v", "mov", "ogg", "mkv")

    /** What anything else is stored under, so it is never mistaken for one of those. */
    const val OTHER_EXTENSION = "bin"

    const val PART_SUFFIX = ".part"
    const val META_SUFFIX = ".meta"

    fun key(url: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte ->
                HEX[(byte.toInt() shr NIBBLE_BITS) and NIBBLE].toString() +
                    HEX[byte.toInt() and NIBBLE]
            }

    /** The recognised extension of the URL's path (the query and fragment are ignored), lowercased. */
    fun extension(url: String): String {
        val path =
            url
                .substringBefore('#')
                .substringBefore('?')
                .substringAfter("://", "")
                .substringAfter('/', "")
        val last = path.substringAfterLast('/')
        val ext = last.substringAfterLast('.', "").lowercase()
        return if (ext in VIDEO_EXTENSIONS) ext else OTHER_EXTENSION
    }

    fun finished(
        folder: File,
        url: String,
    ): File = File(folder, "${key(url)}.${extension(url)}")

    fun part(finished: File): File = File(finished.path + PART_SUFFIX)

    fun meta(finished: File): File = File(finished.path + META_SUFFIX)

    /** The key of a finished file's name, or null when the name is not one this cache writes. */
    fun keyOfFinished(name: String): String? {
        val key = name.substringBefore('.')
        val ext = name.substringAfter('.', "")
        val validExt = ext in VIDEO_EXTENSIONS || ext == OTHER_EXTENSION
        return key.takeIf { validExt && it.length == KEY_LENGTH && it.all { c -> c in HEX } }
    }

    private const val HEX = "0123456789abcdef"
    private const val NIBBLE = 0xF
    private const val NIBBLE_BITS = 4
    private const val KEY_LENGTH = 64
}
