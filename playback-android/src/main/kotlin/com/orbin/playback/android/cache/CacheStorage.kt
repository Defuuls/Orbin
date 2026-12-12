package com.orbin.playback.android.cache

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * The one place the cache writes media bytes. A seam so a test can make a write fail the way a full
 * disk does (spec T45: the download fails, its incomplete file goes, the app stays responsive).
 */
fun interface CacheStorage {
    fun openPart(file: File): PartFile

    companion object {
        val Files = CacheStorage { RandomAccessPartFile(it) }
    }
}

/** An incomplete download, written at any offset. Thread-safe. */
interface PartFile : Closeable {
    @Throws(IOException::class)
    fun write(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    )

    /** Up to [length] bytes at [position]; -1 past the end of what the file holds. */
    @Throws(IOException::class)
    fun read(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int

    /** Cut the file to [length] bytes (a restart from byte 0 after an origin ignored a range). */
    @Throws(IOException::class)
    fun truncate(length: Long)

    /** Flush to disk before the file is renamed to its finished name. */
    @Throws(IOException::class)
    fun sync()
}

private class RandomAccessPartFile(
    file: File,
) : PartFile {
    private val raf = RandomAccessFile(file, "rw")

    @Synchronized
    override fun write(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ) {
        raf.seek(position)
        raf.write(buffer, offset, length)
    }

    @Synchronized
    override fun read(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        raf.seek(position)
        return raf.read(buffer, offset, length)
    }

    @Synchronized
    override fun truncate(length: Long) = raf.setLength(length)

    @Synchronized
    override fun sync() = raf.fd.sync()

    @Synchronized
    override fun close() = raf.close()
}
