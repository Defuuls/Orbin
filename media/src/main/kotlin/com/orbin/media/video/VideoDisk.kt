@file:Suppress("MagicNumber", "ReturnCount")

package com.orbin.media.video

import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32

/** Recognised containers. Anything else is stored without one of these suffixes. */
internal val VIDEO_FILE_EXTENSIONS = setOf("webm", "mp4", "m4v", "mov", "ogg", "mkv")

internal const val DEFAULT_VIDEO_CACHE_BYTES = 300L * 1024L * 1024L

private const val PART_SUFFIX = ".part"
private const val META_SUFFIX = ".meta"

/** Stable, non-secret id for a remote URL. The same URL always maps to the same id. */
internal fun videoStreamId(url: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
    val hex = CharArray(digest.size * 2)
    val alphabet = "0123456789abcdef"
    digest.forEachIndexed { index, byte ->
        val value = byte.toInt() and 0xff
        hex[index * 2] = alphabet[value ushr 4]
        hex[index * 2 + 1] = alphabet[value and 0x0f]
    }
    return String(hex)
}

internal fun videoExtension(url: String): String {
    val path = url.substringBefore('?').substringBefore('#')
    val ext = path.substringAfterLast('.', "").lowercase()
    return if (ext in VIDEO_FILE_EXTENSIONS) ext else "bin"
}

/** Finished files, partial downloads, and the integrity record beside them. */
internal class VideoDisk(
    directoryProvider: () -> File,
) {
    private val root: File = directoryProvider().apply { mkdirs() }

    fun directory(): File = root.apply { mkdirs() }

    fun finishedFile(
        id: String,
        extension: String,
    ): File = File(directory(), "$id.$extension")

    fun partialFile(
        id: String,
        extension: String,
    ): File = File(directory(), "$id.$extension$PART_SUFFIX")

    fun metaFile(id: String): File = File(directory(), "$id$META_SUFFIX")

    /** Drops partial files left behind when the process died. They are not finished media. */
    fun discardLeftoverPartials() {
        directory()
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith(PART_SUFFIX) }
            .forEach { it.delete() }
    }

    fun writeMeta(
        id: String,
        length: Long,
        crc: Long,
    ) {
        metaFile(id).writeText("$length\n$crc\n")
    }

    fun readMeta(id: String): Pair<Long, Long>? {
        val file = metaFile(id)
        if (!file.isFile) return null
        val lines = file.readLines()
        if (lines.size < 2) return null
        val length = lines[0].toLongOrNull() ?: return null
        val crc = lines[1].toLongOrNull() ?: return null
        return length to crc
    }

    fun deleteEntry(
        id: String,
        extension: String,
    ) {
        finishedFile(id, extension).delete()
        partialFile(id, extension).delete()
        metaFile(id).delete()
    }

    /** Bytes of finished video files only. Partials, spans, and integrity records are excluded. */
    fun finishedBytes(): Long = finishedVideoFiles().sumOf { it.length() }

    /**
     * Deletes the least recently used finished files until usage fits [ceiling].
     * [keep] paths are on screen, awaited, or still downloading, and stay.
     */
    fun trimTo(
        ceiling: Long,
        keep: Set<String>,
    ) {
        var used = finishedBytes()
        if (used <= ceiling) return
        val victims =
            finishedVideoFiles()
                .filter { it.absolutePath !in keep }
                .sortedBy { it.lastModified() }
        for (file in victims) {
            if (used <= ceiling) return
            val length = file.length()
            if (file.delete()) {
                used -= length
                matchingMeta(file)?.delete()
            }
        }
    }

    /** Removes every file in the folder except [keep] paths. */
    fun deleteAllExcept(keep: Set<String>) {
        directory().listFiles().orEmpty().forEach { file ->
            if (file.absolutePath !in keep && !metaKeptFor(file, keep)) file.delete()
        }
    }

    fun finishedVideoFiles(): List<File> =
        directory().listFiles().orEmpty().filter { file ->
            file.isFile && !file.name.endsWith(PART_SUFFIX) && extensionOf(file) in VIDEO_FILE_EXTENSIONS
        }

    private fun extensionOf(file: File): String = file.name.substringAfterLast('.', "").lowercase()

    private fun matchingMeta(finished: File): File? {
        val id = finished.name.substringBeforeLast('.')
        val meta = metaFile(id)
        return meta.takeIf { it.isFile }
    }

    private fun metaKeptFor(
        file: File,
        keep: Set<String>,
    ): Boolean {
        if (!file.name.endsWith(META_SUFFIX)) return false
        val id = file.name.removeSuffix(META_SUFFIX)
        return keep.any { kept -> File(kept).nameWithoutExtension == id }
    }
}

internal fun crc32(file: File): Long {
    val crc = CRC32()
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            crc.update(buffer, 0, count)
        }
    }
    return crc.value
}

/** A finished file whose recorded length or checksum no longer matches is not playable. */
internal fun VideoDisk.integrityMismatch(
    id: String,
    file: File,
): Boolean {
    val meta = readMeta(id) ?: return false
    if (file.length() != meta.first) return true
    return crc32(file) != meta.second
}
