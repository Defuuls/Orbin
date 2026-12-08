package com.orbin.media.video

import java.io.File
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

internal class DiskLayout(
    private val root: File,
) {
    fun prepare() {
        partialDir().mkdirs()
        readyDir().mkdirs()
        metaDir().mkdirs()
        partialDir().listFiles()?.forEach { it.delete() }
    }

    fun partial(id: String): File = File(partialDir(), "$id$PARTIAL_SUFFIX")

    fun ready(
        id: String,
        extension: String?,
    ): File = File(readyDir(), if (extension.isNullOrEmpty()) id else "$id.$extension")

    fun read(
        file: File,
        offset: Long,
        length: Int,
    ): ByteArray {
        if (!file.isFile || length <= 0) return ByteArray(0)
        RandomAccessFile(file, "r").use { access ->
            access.seek(offset)
            val buffer = ByteArray(length)
            var filled = 0
            while (filled < length) {
                val count = access.read(buffer, filled, length - filled)
                if (count < 0) break
                filled += count
            }
            return if (filled == length) buffer else buffer.copyOf(filled)
        }
    }

    fun write(
        file: File,
        offset: Long,
        data: ByteArray,
        length: Int,
    ) {
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { access ->
            access.seek(offset)
            access.write(data, 0, length)
        }
    }

    fun truncate(file: File) {
        if (!file.exists()) return
        RandomAccessFile(file, "rw").use { it.setLength(0) }
    }

    fun digest(file: File): String {
        val hasher = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(LoopbackCodes.READ_CHUNK)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                hasher.update(buffer, 0, count)
            }
        }
        return hasher.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun save(
        entry: StreamEntry,
        file: File,
    ) {
        val meta = metaFile(entry.id)
        meta.parentFile?.mkdirs()
        meta.writeText(
            listOf(
                "u=${encode(entry.remoteUrl)}",
                "l=${entry.total ?: file.length()}",
                "s=${entry.digest.orEmpty()}",
                "t=${encode(entry.contentType)}",
                "m=${entry.lastUsedMs}",
            ).joinToString("\n"),
        )
    }

    fun loadAll(): List<StoredMeta> {
        val folder = metaDir()
        if (!folder.isDirectory) return emptyList()
        return folder.listFiles().orEmpty().mapNotNull { file -> readMeta(file) }
    }

    fun delete(file: File) {
        if (file.isDirectory) file.deleteRecursively() else file.delete()
    }

    fun deleteStrayExcept(keepNames: Set<String>) {
        listOf(readyDir(), partialDir(), metaDir()).forEach { folder ->
            folder.listFiles()?.forEach { file ->
                if (file.name.substringBefore('.') !in keepNames &&
                    file.name.substringBefore(PARTIAL_SUFFIX) !in keepNames
                ) {
                    file.delete()
                }
            }
        }
    }

    private fun readMeta(file: File): StoredMeta? {
        val lines = runCatching { file.readLines() }.getOrNull() ?: return null
        val values =
            lines.mapNotNull { line -> line.split('=', limit = 2).takeIf { it.size == 2 } }.associate {
                it[0] to
                    it[1]
            }
        val url = values["u"]?.let(::decode) ?: return null
        return StoredMeta(
            url = url,
            length = values["l"]?.toLongOrNull() ?: return null,
            digest = values["s"].orEmpty(),
            mediaType = values["t"]?.let(::decode) ?: StreamEntry.DEFAULT_MEDIA_TYPE,
            lastUsedMs = values["m"]?.toLongOrNull() ?: 0L,
        )
    }

    private fun partialDir(): File = File(root, PARTIAL_DIR)

    private fun readyDir(): File = File(root, READY_DIR)

    private fun metaDir(): File = File(root, META_DIR)

    private fun metaFile(id: String): File = File(metaDir(), "$id$META_SUFFIX")

    fun metaPath(id: String): File = metaFile(id)

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

    companion object {
        private const val PARTIAL_DIR = "partial"
        private const val READY_DIR = "ready"
        private const val META_DIR = "meta"
        private const val PARTIAL_SUFFIX = ".part"
        private const val META_SUFFIX = ".meta"
    }
}

internal fun streamId(url: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
    return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
}

internal fun storedExtension(url: String): String? {
    val path = url.substringBefore('?').substringBefore('#')
    val extension = path.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return extension.takeIf { it in MEDIA_EXTENSIONS }
}

private val MEDIA_EXTENSIONS = setOf("webm", "mp4", "m4v", "mov", "ogg", "mkv")
