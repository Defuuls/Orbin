package com.orbin.media.video

import android.content.Context
import com.orbin.network.di.VideoOkHttp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread

/**
 * Loopback byte stream and finished-file cache. One instance per process.
 * The access token is kept in memory and is never written or logged.
 */
@Singleton
class VideoServer internal constructor(
    private val root: File,
    private val origin: OkHttpClient,
    private val freeBytes: () -> Long,
    private val nowMs: () -> Long,
) {
    private val progressFlows = ConcurrentHashMap<String, MutableStateFlow<Float?>>()
    private val rangeFlows = ConcurrentHashMap<String, MutableStateFlow<List<Pair<Float, Float>>>>()
    private val cache =
        LoopbackCache(root, origin, freeBytes, nowMs) { url, fraction, loaded ->
            progressFlows.getOrPut(url) { MutableStateFlow(null) }.value = fraction
            rangeFlows.getOrPut(url) { MutableStateFlow(emptyList()) }.value = loaded
        }
    private val token: String = newToken()
    private val ready = CountDownLatch(1)
    private val clients = AtomicInteger(0)

    @Volatile private var closed = false

    @Volatile private var listener: ServerSocket? = null

    internal constructor(
        root: File,
        origin: OkHttpClient,
    ) : this(root, origin, { root.usableSpace }, { System.currentTimeMillis() })

    @Inject
    constructor(
        @ApplicationContext context: Context,
        @VideoOkHttp origin: OkHttpClient,
    ) : this(
        root = File(context.cacheDir, CACHE_DIRECTORY),
        origin = origin,
        freeBytes = { File(context.cacheDir, CACHE_DIRECTORY).usableSpace },
        nowMs = { System.currentTimeMillis() },
    )

    init {
        thread(isDaemon = true, name = "loopback-accept") {
            openListener()
        }
    }

    fun maxCacheBytes(): Long = cache.byteCeiling

    suspend fun setMaxCacheBytes(bytes: Long) {
        withContext(Dispatchers.IO) { cache.setCeiling(bytes) }
    }

    suspend fun source(url: String): String =
        withContext(Dispatchers.IO) {
            if (!isRemote(url)) return@withContext url
            awaitReady()
            when (val located = cache.resolve(url)) {
                is LocatedMedia.OnDisk -> located.file.toURI().toString()
                is LocatedMedia.Streaming -> loopback(located.id)
            }
        }

    /**
     * Reader tapped Retry: cancel origin retries still in flight and start one new request.
     */
    suspend fun retry(url: String): String =
        withContext(Dispatchers.IO) {
            if (!isRemote(url)) return@withContext url
            awaitReady()
            when (val located = cache.retryFresh(url)) {
                is LocatedMedia.OnDisk -> located.file.toURI().toString()
                is LocatedMedia.Streaming -> loopback(located.id)
            }
        }

    fun watch(url: String) {
        if (isRemote(url)) cache.watch(url)
    }

    fun unwatch(url: String) {
        if (isRemote(url)) cache.unwatch(url)
    }

    suspend fun prefetch(url: String) {
        if (!isRemote(url)) return
        withContext(Dispatchers.IO) {
            awaitReady()
            cache.prefetch(url)
        }
    }

    fun progressOf(url: String): StateFlow<Float?> = progressFlows.getOrPut(url) { MutableStateFlow(null) }

    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>> =
        rangeFlows.getOrPut(url) {
            MutableStateFlow(emptyList())
        }

    suspend fun cachedFile(url: String): File? = withContext(Dispatchers.IO) { cache.finishedFile(url) }

    suspend fun downloadedFile(
        url: String,
        onProgress: ((Float?) -> Unit)? = null,
    ): File? =
        withContext(Dispatchers.IO) {
            if (!isRemote(url)) return@withContext null
            awaitReady()
            if (onProgress != null) {
                progressOf(url).value?.let(onProgress)
            }
            cache.awaitFile(url)
        }

    suspend fun evict(url: String) {
        withContext(Dispatchers.IO) { cache.evict(url) }
    }

    suspend fun cacheSize(): Long = withContext(Dispatchers.IO) { cache.usageBytes() }

    suspend fun clearCache() {
        withContext(Dispatchers.IO) { cache.clearFinished() }
    }

    suspend fun purgeUnwatched() {
        withContext(Dispatchers.IO) { cache.purgeExceptOpen() }
    }

    fun close() {
        closed = true
        runCatching { listener?.close() }
        cache.shutdown()
        ready.countDown()
    }

    internal fun couldntPlay(url: String): Boolean = cache.find(streamId(url))?.couldntPlay == true

    private fun openListener() {
        try {
            cache.open()
            val socket = ServerSocket()
            socket.bind(InetSocketAddress(LOOPBACK_HOST, EPHEMERAL_PORT))
            listener = socket
            ready.countDown()
            acceptClients(socket)
        } catch (_: java.io.IOException) {
            ready.countDown()
        }
    }

    private fun acceptClients(socket: ServerSocket) {
        while (!closed) {
            val client =
                try {
                    socket.accept()
                } catch (_: java.io.IOException) {
                    break
                }
            if (clients.incrementAndGet() > PlaybackBudgets.MAX_CLIENTS) {
                clients.decrementAndGet()
                runCatching { client.close() }
                continue
            }
            thread(isDaemon = true, name = "loopback-client") {
                try {
                    LoopbackExchange.serve(client, cache, token, socket.localPort)
                } finally {
                    clients.decrementAndGet()
                    runCatching { client.close() }
                }
            }
        }
    }

    private fun awaitReady() {
        ready.await()
    }

    private fun loopback(id: String): String {
        val port = listener?.localPort ?: error("Loopback listener is not bound")
        return "http://$LOOPBACK_HOST:$port/$token/$id"
    }

    private fun isRemote(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")

    private fun newToken(): String {
        val bytes = ByteArray(PlaybackBudgets.TOKEN_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    companion object {
        const val CACHE_DIRECTORY = "stream-cache"
        private const val LOOPBACK_HOST = "127.0.0.1"
        private const val EPHEMERAL_PORT = 0
    }
}
