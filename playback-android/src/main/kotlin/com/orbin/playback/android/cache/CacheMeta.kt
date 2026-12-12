package com.orbin.playback.android.cache

import java.io.File
import java.io.IOException

/**
 * What the cache remembers beside a finished file: its expected length, so a truncated or grown
 * file is discarded, and the origin's content type, so it can be served again. Two lines of text.
 * The URL is not written to disk.
 */
internal data class CacheMeta(
    val length: Long,
    val contentType: String?,
) {
    @Throws(IOException::class)
    fun writeBeside(finished: File) {
        val meta = CacheNames.meta(finished)
        val temp = File(meta.path + ".tmp")
        temp.writeText("$length\n${contentType.orEmpty()}\n")
        if (!temp.renameTo(meta)) {
            temp.delete()
            throw IOException("could not write ${meta.name}")
        }
    }

    companion object {
        /** The meta beside [finished], or null when it is missing or unreadable. */
        fun readBeside(finished: File): CacheMeta? {
            val lines = runCatching { CacheNames.meta(finished).readLines() }.getOrNull() ?: return null
            val length = lines.getOrNull(0)?.toLongOrNull()?.takeIf { it >= 0 } ?: return null
            val type = lines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() && it.none(Char::isISOControl) }
            return CacheMeta(length, type)
        }
    }
}
