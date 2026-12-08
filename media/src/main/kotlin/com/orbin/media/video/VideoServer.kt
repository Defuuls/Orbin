@file:Suppress("MagicNumber")

package com.orbin.media.video

import android.content.Context
import com.orbin.network.di.VideoOkHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loopback byte stream and on-disk video cache for one process.
 * Players open 127.0.0.1. Origin bytes are fetched with the app's video HTTP stack.
 */
@Singleton
class VideoServer internal constructor(
    cacheFolder: () -> File,
    originCalls: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val disk = VideoDisk(cacheFolder)
    private val catalog = VideoCatalog(disk, originCalls, ::maxCacheBytes, clock)
    private val token = newToken()
    private val streams =
        object : LoopbackStreams {
            override fun open(id: String): ServedMedia? = catalog.open(id)
        }
    private val host = LoopbackHost(token, streams, ::maxCacheBytes)
    private var ceiling = DEFAULT_VIDEO_CACHE_BYTES

    @Inject
    constructor(
        @ApplicationContext context: Context,
        @VideoOkHttp originCalls: OkHttpClient,
    ) : this(
        cacheFolder = { File(context.cacheDir, CACHE_DIRECTORY).apply { mkdirs() } },
        originCalls = originCalls,
    )

    init {
        disk.discardLeftoverPartials()
    }

    fun maxCacheBytes(): Long = ceiling

    suspend fun setMaxCacheBytes(bytes: Long) {
        withContext(Dispatchers.IO) {
            val next = bytes.coerceAtLeast(0L)
            if (next == ceiling) return@withContext
            ceiling = next
            catalog.trim()
        }
    }

    suspend fun source(url: String): String =
        withContext(Dispatchers.IO) {
            if (!url.isHttp()) return@withContext url
            val session = catalog.beginForeground(url)
            val cached = catalog.cachedFile(url)
            if (session == null && cached != null) cached.toURI().toString() else loopback(url)
        }

    fun watch(url: String) {
        catalog.watch(url)
    }

    fun unwatch(url: String) {
        catalog.unwatch(url)
    }

    suspend fun prefetch(url: String) {
        withContext(Dispatchers.IO) { catalog.prefetch(url) }
    }

    fun progressOf(url: String): StateFlow<Float?> = catalog.progressOf(url)

    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>> = catalog.loadedOf(url)

    suspend fun cachedFile(url: String): File? = withContext(Dispatchers.IO) { catalog.cachedFile(url) }

    suspend fun downloadedFile(
        url: String,
        onProgress: ((Float?) -> Unit)? = null,
    ): File? =
        withContext(Dispatchers.IO) {
            catalog.markAwaited(url)
            try {
                if (!catalog.isActive(url)) return@withContext catalog.cachedFile(url)
                while (catalog.isActive(url)) {
                    onProgress?.invoke(catalog.progressOf(url).value)
                    delay(POLL_MS)
                }
                if (catalog.failureStatus(url) != null) null else catalog.cachedFile(url)
            } finally {
                catalog.clearAwaited(url)
            }
        }

    suspend fun evict(url: String) {
        withContext(Dispatchers.IO) { catalog.evict(url) }
    }

    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) { disk.finishedBytes() }

    suspend fun clearCache() {
        withContext(Dispatchers.IO) { catalog.clearFinished() }
    }

    suspend fun purgeUnwatched() {
        withContext(Dispatchers.IO) { catalog.purgeExceptOpen() }
    }

    /** Cancels a transfer that is still retrying and forgets the one silent refetch. */
    internal fun abandonForRetry(url: String) {
        catalog.abandonForRetry(url)
    }

    internal fun loadFailed(url: String): Boolean {
        val status = catalog.failureStatus(url) ?: return false
        return status != 0 && catalog.cachedFile(url) == null
    }

    fun close() {
        host.close()
        catalog.closeAll()
    }

    private fun loopback(url: String): String = "http://127.0.0.1:${host.port}/$token/${videoStreamId(url)}"

    private companion object {
        const val CACHE_DIRECTORY = "loopback-video"
        const val POLL_MS = 20L
        const val TOKEN_BYTES = 16

        fun newToken(): String {
            val bytes = ByteArray(TOKEN_BYTES)
            SecureRandom().nextBytes(bytes)
            val alphabet = "0123456789abcdef"
            val chars = CharArray(bytes.size * 2)
            bytes.forEachIndexed { index, byte ->
                val value = byte.toInt() and 0xff
                chars[index * 2] = alphabet[value ushr 4]
                chars[index * 2 + 1] = alphabet[value and 0x0f]
            }
            return String(chars)
        }
    }
}

private fun String.isHttp(): Boolean = startsWith("http://") || startsWith("https://")
