package com.orbin.media.video

import com.orbin.network.di.VideoOkHttp
import com.orbin.network.interceptor.RetryAfter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local HTTP streaming and LRU disk cache server on `127.0.0.1`, translated from NekoSurf's
 * `VideoServer` (PR #89).
 *
 * ExoPlayer opens `http://127.0.0.1:<port>/<token>/<id>` and receives bytes as soon as they arrive
 * from upstream while the same download fills a cache file on disk. Complete files play directly
 * from disk. Seeking ahead (such as WebM cue indices at the end of a file) fetches the requested
 * byte range upstream without blocking the sequential download.
 *
 * Any app on the device can connect to a loopback port, and a stream's id is derived from its
 * public URL, so the id alone would let another app ask "is this file being watched right now?".
 * Every path therefore also carries [accessToken], a random value that exists only in this
 * process: a request without it gets the same 404 as an unknown id. Request lines and headers are
 * read with size, count and time limits so a local client cannot hold memory or a thread.
 */
@Singleton
@Suppress("TooManyFunctions")
class VideoServer internal constructor(
    private val cacheDirProvider: () -> File,
    private val client: OkHttpClient,
) {
    @Inject
    constructor(
        @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
        @VideoOkHttp client: OkHttpClient,
    ) : this(
        cacheDirProvider = { File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() } },
        client = client,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    @Volatile
    private var maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES

    private val downloads = ConcurrentHashMap<String, Download>()
    private val ids = ConcurrentHashMap<String, Download>()

    /**
     * Downloads that finished, still answerable by id. A small file can finish before the player
     * that was just handed its loopback address connects; without this that request found nothing
     * and playback failed. Bounded, oldest first; guarded by [lock].
     */
    private val finished = LinkedHashMap<String, Download>()
    private val progressFlows = ConcurrentHashMap<String, MutableStateFlow<Float?>>()
    private val loadedFlows = ConcurrentHashMap<String, MutableStateFlow<List<Pair<Float, Float>>>>()
    private val watched = mutableSetOf<String>()
    private val awaited = mutableMapOf<String, Int>()
    private val queued = mutableListOf<Download>()

    private var serverSocket: ServerSocket? = null
    private var serverPort: Int = -1

    /** Unguessable per-process path prefix; never written to disk or logged. */
    private val accessToken: String = randomAccessToken()

    fun maxCacheBytes(): Long = maxCacheBytes

    suspend fun setMaxCacheBytes(bytes: Long) {
        if (bytes == maxCacheBytes) return
        maxCacheBytes = bytes.coerceAtLeast(0L)
        withContext(Dispatchers.IO) { pruneCache() }
    }

    /**
     * Returns what the player should open for [url]: a `file://` URI if cached completely on disk,
     * otherwise a local `http://127.0.0.1:<port>/<token>/<id>` stream that starts downloading
     * immediately.
     */
    suspend fun source(url: String): String =
        withContext(Dispatchers.IO) {
            synchronized(lock) { watched.add(url) }
            val file = fileFor(url)
            if (file.exists() && !downloads.containsKey(url)) {
                progressFlow(url).value = 1f
                loadedFlow(url).value = ALL_LOADED
                touch(file)
                return@withContext file.toURI().toString()
            }
            val download = downloadFor(url, file)
            schedule()
            val port = ensureServer()
            "http://127.0.0.1:$port/$accessToken/${download.id}"
        }

    /** Marks [url] as actively watched so its download takes priority over background prefetches. */
    fun watch(url: String) {
        val changed = synchronized(lock) { watched.add(url) }
        if (changed) schedule()
    }

    /** Unmarks [url] as watched so its download continues in the background queue. */
    fun unwatch(url: String) {
        val changed = synchronized(lock) { watched.remove(url) }
        if (changed) schedule()
    }

    /** Queues a background prefetch for [url] without attaching a player. */
    suspend fun prefetch(url: String) =
        withContext(Dispatchers.IO) {
            val file = fileFor(url)
            synchronized(lock) {
                if (file.exists() || downloads.containsKey(url)) return@withContext
                val download = downloadForLocked(url, file)
                queued.add(download)
                var waiting = queued.count { !it.started }
                var i = 0
                while (waiting > MAX_QUEUED && i < queued.size) {
                    val dropped = queued[i]
                    if (dropped.started) {
                        i++
                        continue
                    }
                    queued.removeAt(i)
                    waiting--
                    if (downloads[dropped.url] === dropped) {
                        downloads.remove(dropped.url)
                        ids.remove(dropped.id)
                    }
                }
            }
            schedule()
        }

    fun progressOf(url: String): StateFlow<Float?> = progressFlow(url).asStateFlow()

    fun loadedOf(url: String): StateFlow<List<Pair<Float, Float>>> = loadedFlow(url).asStateFlow()

    suspend fun cachedFile(url: String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = fileFor(url)
                if (file.exists() && !downloads.containsKey(url)) file else null
            }.getOrNull()
        }

    suspend fun downloadedFile(
        url: String,
        onProgress: ((Float?) -> Unit)? = null,
    ): File? {
        val download = downloads[url] ?: return cachedFile(url)
        synchronized(lock) {
            awaited[url] = (awaited[url] ?: 0) + 1
        }
        schedule()
        val flow = progressFlow(url)
        val collectorJob =
            onProgress?.let { cb ->
                scope.launch {
                    flow.collect { cb(it) }
                }
            }
        try {
            download.done.await()
        } finally {
            collectorJob?.cancel()
            synchronized(lock) {
                val left = (awaited[url] ?: 1) - 1
                if (left <= 0) awaited.remove(url) else awaited[url] = left
            }
            schedule()
        }
        return if (download.failed) null else cachedFile(url)
    }

    suspend fun evict(url: String) =
        withContext(Dispatchers.IO) {
            val download =
                synchronized(lock) {
                    finished.values.removeAll { it.url == url }
                    downloads.remove(url)?.also { d ->
                        ids.remove(d.id)
                        queued.remove(d)
                    }
                }
            if (download != null) {
                download.cancel()
                schedule()
            }
            progressFlow(url).value = null
            loadedFlow(url).value = emptyList()
            runCatching {
                val file = fileFor(url)
                if (file.exists()) file.delete()
                val part = partFileFor(file)
                if (part.exists()) part.delete()
            }
            Unit
        }

    suspend fun cacheSize(): Long =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = cacheDirProvider()
                val files = dir.listFiles()
                files
                    ?.asSequence()
                    ?.filter { it.isFile && !it.name.endsWith(PART_SUFFIX) }
                    ?.sumOf { it.length() }
                    ?: 0L
            }.getOrDefault(0L)
        }

    suspend fun clearCache() =
        withContext(Dispatchers.IO) {
            synchronized(lock) { finished.clear() }
            runCatching {
                val dir = cacheDirProvider()
                val files = dir.listFiles()
                files
                    ?.filter { it.isFile && !it.name.endsWith(PART_SUFFIX) }
                    ?.forEach { it.delete() }
            }
            for ((url, flow) in progressFlows) {
                if (!downloads.containsKey(url)) {
                    flow.value = null
                    loadedFlow(url).value = emptyList()
                }
            }
        }

    /**
     * Deletes every cached file and abandons every download except those behind a video that is
     * open right now.
     *
     * Cached videos are ordinary files: nothing here encrypts them. A reader who locks the app
     * expects what they watched not to be sitting in its cache while it is closed, so leaving a
     * locked app calls this. What is on screen is kept, so playback is intact when they unlock.
     */
    suspend fun purgeUnwatched() =
        withContext(Dispatchers.IO) {
            val keptFiles = mutableSetOf<String>()
            val abandoned =
                synchronized(lock) {
                    val keptUrls = watched + awaited.keys
                    keptUrls.forEach { url ->
                        val file = fileFor(url)
                        keptFiles += file.name
                        keptFiles += partFileFor(file).name
                    }
                    finished.values.removeAll { it.url !in keptUrls }
                    downloads.values.filter { it.url !in keptUrls }.onEach { download ->
                        downloads.remove(download.url)
                        ids.remove(download.id)
                        queued.remove(download)
                    }
                }
            abandoned.forEach { it.cancel() }
            runCatching {
                cacheDirProvider()
                    .listFiles()
                    ?.filter { it.isFile && it.name !in keptFiles }
                    ?.forEach { it.delete() }
            }
            val keptUrls = synchronized(lock) { watched + awaited.keys }
            for ((url, flow) in progressFlows) {
                if (url !in keptUrls) {
                    flow.value = null
                    loadedFlow(url).value = emptyList()
                }
            }
            schedule()
        }

    fun close() {
        val socket =
            synchronized(lock) {
                val s = serverSocket
                serverSocket = null
                serverPort = -1
                s
            }
        runCatching { socket?.close() }
        downloads.values.forEach { it.cancel() }
        downloads.clear()
        ids.clear()
        queued.clear()
        synchronized(lock) { finished.clear() }
    }

    private fun ensureServer(): Int {
        synchronized(lock) {
            val existing = serverSocket
            if (existing != null && !existing.isClosed && serverPort > 0) {
                return serverPort
            }
            val loopback = InetAddress.getByAddress(byteArrayOf(LOOPBACK_OCTET_1, 0, 0, 1))
            val socket = ServerSocket(0, SERVER_BACKLOG, loopback)
            serverSocket = socket
            serverPort = socket.localPort
            scope.launch { acceptLoop(socket) }
            return serverPort
        }
    }

    private val clientSlots = java.util.concurrent.Semaphore(MAX_CLIENT_CONNECTIONS)

    private suspend fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val clientSocket =
                try {
                    socket.accept()
                } catch (_: IOException) {
                    break
                }
            if (!clientSlots.tryAcquire()) {
                runCatching { clientSocket.close() }
                continue
            }
            scope.launch {
                try {
                    handleClient(clientSocket)
                } finally {
                    clientSlots.release()
                }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { s ->
                // Bounds the request read only; a stream waiting on upstream bytes writes, not reads.
                s.soTimeout = CLIENT_READ_TIMEOUT_MS
                val output = s.getOutputStream()
                when (val request = readLocalRequest(s.getInputStream())) {
                    null -> return
                    LocalRequest.TooLarge ->
                        writeHttpStatus(output, HTTP_HEADER_FIELDS_TOO_LARGE, "Request Header Fields Too Large")
                    is LocalRequest.Parsed -> respond(request, output)
                }
            }
        } catch (_: SocketTimeoutException) {
            // A client that connected and never sent a request; the socket is already closed.
        } catch (_: IOException) {
            // The player went away mid-response. Nothing to report: it will ask again if it cares.
        }
    }

    private fun respond(
        request: LocalRequest.Parsed,
        output: OutputStream,
    ) {
        val host = request.headers["host"]
        if (host != null &&
            host != "127.0.0.1:$serverPort" &&
            !host.equals("localhost:$serverPort", ignoreCase = true)
        ) {
            writeHttpStatus(output, HTTP_BAD_REQUEST, "Bad Request")
            return
        }
        // One answer for a wrong token and an unknown id, so neither can be told from the other.
        val download = request.streamId(accessToken)?.let { id -> ids[id] ?: synchronized(lock) { finished[id] } }
        if (download == null) {
            writeHttpStatus(output, HTTP_NOT_FOUND, "Not Found")
            return
        }
        if (request.method != "GET" && request.method != "HEAD") {
            writeHttpStatus(output, HTTP_METHOD_NOT_ALLOWED, "Method Not Allowed")
            return
        }
        download.serve(output, request.headers["range"], headOnly = request.method == "HEAD")
    }

    private fun downloadFor(
        url: String,
        file: File,
    ): Download = synchronized(lock) { downloadForLocked(url, file) }

    private fun downloadForLocked(
        url: String,
        file: File,
    ): Download {
        downloads[url]?.let { return it }
        val id = sha256Hex(url).take(ID_HEX_LENGTH)
        val download = Download(id = id, url = url, finalFile = file)
        downloads[url] = download
        ids[id] = download
        return download
    }

    private fun isPriorityUrl(url: String): Boolean = url in watched || (awaited[url] ?: 0) > 0

    private fun schedule() {
        val toStart = mutableListOf<Download>()
        synchronized(lock) {
            val activeWatched =
                downloads.values.filter { d ->
                    !d.cancelled && !d.done.isCompleted && isPriorityUrl(d.url)
                }
            for (d in activeWatched) {
                if (!d.started) {
                    d.started = true
                    toStart.add(d)
                }
                d.paused = false
            }

            val hasWatchedPending = activeWatched.isNotEmpty()
            var runningBg = 0
            for (d in downloads.values) {
                if (!isPriorityUrl(d.url) && d.started && !d.done.isCompleted) {
                    if (hasWatchedPending) {
                        d.paused = true
                    } else {
                        d.paused = false
                        runningBg++
                    }
                }
            }

            if (!hasWatchedPending) {
                val iter = queued.iterator()
                while (iter.hasNext() && runningBg < MAX_BACKGROUND) {
                    val d = iter.next()
                    if (d.cancelled || d.done.isCompleted) {
                        iter.remove()
                        continue
                    }
                    if (!d.started) {
                        d.started = true
                        d.paused = false
                        toStart.add(d)
                        runningBg++
                    }
                }
            }
        }
        toStart.forEach { d -> scope.launch { d.run() } }
    }

    private fun fileFor(url: String): File {
        val dir = cacheDirProvider().apply { mkdirs() }
        val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
        val safeExt = if (ext in listOf("webm", "mp4", "m4v", "mov", "ogg", "mkv")) ".$ext" else ".bin"
        return File(dir, "${sha256Hex(url)}$safeExt")
    }

    private fun partFileFor(finalFile: File): File = File(finalFile.parentFile, "${finalFile.name}$PART_SUFFIX")

    private fun touch(file: File) {
        runCatching { file.setLastModified(System.currentTimeMillis()) }
    }

    private fun pruneCache() {
        val limit = maxCacheBytes
        val dir = cacheDirProvider()
        val keptNames =
            synchronized(lock) {
                (watched + awaited.keys + downloads.keys)
                    .mapTo(mutableSetOf()) { fileFor(it).name }
            }
        val rawFiles = dir.listFiles()
        val files =
            rawFiles
                ?.filter { it.isFile && !it.name.endsWith(PART_SUFFIX) && it.name !in keptNames }
                ?.sortedBy { it.lastModified() }
                ?.toMutableList()
                ?: return
        var total =
            rawFiles
                .filter { it.isFile && !it.name.endsWith(PART_SUFFIX) }
                .sumOf { it.length() }
        while (total > limit && files.isNotEmpty()) {
            val oldest = files.removeAt(0)
            val len = oldest.length()
            if (oldest.delete()) {
                total -= len
            }
        }
    }

    private fun progressFlow(url: String): MutableStateFlow<Float?> =
        progressFlows.getOrPut(url) { MutableStateFlow(null) }

    private fun loadedFlow(url: String): MutableStateFlow<List<Pair<Float, Float>>> =
        loadedFlows.getOrPut(url) { MutableStateFlow(emptyList()) }

    private inner class Download(
        val id: String,
        val url: String,
        val finalFile: File,
    ) {
        val partFile: File = partFileFor(finalFile)
        val done = CompletableDeferred<Unit>()

        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        private val dataLock = Object()
        private val fileLock = Any()

        @Volatile
        var started: Boolean = false

        @Volatile
        var paused: Boolean = false

        @Volatile
        var cancelled: Boolean = false

        @Volatile
        var failed: Boolean = false

        @Volatile
        var rateLimited: Boolean = false

        @Volatile
        var totalLength: Long = -1L

        @Volatile
        var contentType: String = "video/webm"

        // Sequential bytes written from offset 0.
        @Volatile
        var sequentialEnd: Long = 0L

        // Additional ranges fetched ahead of sequentialEnd (e.g., WebM cues at EOF).
        private val extraRanges = mutableListOf<LongRange>()

        fun cancel() {
            cancelled = true
            synchronized(dataLock) { dataLock.notifyAll() }
            if (!done.isCompleted) done.complete(Unit)
        }

        suspend fun run() {
            try {
                var attempt = 0
                while (!cancelled && (totalLength < 0L || sequentialEnd < totalLength)) {
                    waitWhilePaused()
                    if (cancelled) break
                    val outcome = executeAttempt(attempt)
                    attempt = outcome.nextAttempt
                    if (outcome.delayMs > 0L && !cancelled) {
                        delay(outcome.delayMs)
                    }
                }
                if (!cancelled && (totalLength < 0L || sequentialEnd >= totalLength)) {
                    finalizeFile()
                } else {
                    failed = true
                }
            } catch (_: Throwable) {
                failed = true
            } finally {
                cleanupDownload()
            }
        }

        private suspend fun waitWhilePaused() {
            while (paused && !cancelled) {
                delay(POLL_INTERVAL_MS)
            }
        }

        private fun executeAttempt(currentAttempt: Int): AttemptOutcome {
            val address = url.toHttpUrlOrNull() ?: throw IOException("Invalid URL: $url")
            val offset = sequentialEnd
            val reqBuilder = Request.Builder().url(address)
            if (offset > 0L) {
                reqBuilder.header("Range", "bytes=$offset-")
            }
            return try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    handleResponse(response, offset, currentAttempt)
                }
            } catch (e: IOException) {
                if (cancelled) return AttemptOutcome(currentAttempt, 0L)
                val nextAttempt = currentAttempt + 1
                if (rateLimited || nextAttempt > MAX_RETRIES) throw e
                val backoff = minOf(RETRY_BASE_DELAY_MS * (1 shl (nextAttempt - 1)), RETRY_MAX_DELAY_MS)
                AttemptOutcome(nextAttempt, backoff)
            }
        }

        private fun handleResponse(
            response: Response,
            offset: Long,
            currentAttempt: Int,
        ): AttemptOutcome =
            when {
                response.code == RetryAfter.HTTP_TOO_MANY_REQUESTS -> {
                    rateLimited = true
                    throw IOException("HTTP ${RetryAfter.HTTP_TOO_MANY_REQUESTS}")
                }
                !response.isSuccessful && response.code != HTTP_PARTIAL_CONTENT -> {
                    throw IOException("HTTP ${response.code}")
                }
                else -> {
                    consumeResponse(response, offset)
                    handleIncompleteResponse(offset, currentAttempt)
                }
            }

        private fun handleIncompleteResponse(
            offset: Long,
            currentAttempt: Int,
        ): AttemptOutcome {
            val active = !cancelled && !paused
            val incomplete = totalLength > 0L && sequentialEnd < totalLength
            if (!active || !incomplete) {
                return AttemptOutcome(currentAttempt, 0L)
            }
            if (sequentialEnd > offset) {
                return AttemptOutcome(0, RETRY_BASE_DELAY_MS)
            }
            val nextAttempt = currentAttempt + 1
            if (nextAttempt > MAX_RETRIES) {
                throw IOException(
                    "Upstream closed stream before totalLength ($sequentialEnd/$totalLength)",
                )
            }
            val backoff =
                minOf(RETRY_BASE_DELAY_MS * (1 shl (nextAttempt - 1)), RETRY_MAX_DELAY_MS)
            return AttemptOutcome(nextAttempt, backoff)
        }

        private fun cleanupDownload() {
            synchronized(dataLock) { dataLock.notifyAll() }
            synchronized(lock) {
                val current = downloads[url]
                if (current === this@Download) {
                    downloads.remove(url)
                    ids.remove(id)
                    if (!cancelled) {
                        finished[id] = this@Download
                        while (finished.size > MAX_FINISHED) finished.remove(finished.keys.first())
                    }
                }
                queued.remove(this@Download)
                // An abandoned download may have reopened its partial file after whoever cancelled
                // it deleted that file. Nothing resumes it, so it must not be left behind - unless
                // a newer download of the same URL now owns the same path.
                if (cancelled && (current == null || current === this@Download)) {
                    runCatching { partFile.delete() }
                }
            }
            if (!done.isCompleted) done.complete(Unit)
            schedule()
        }

        private fun consumeResponse(
            response: Response,
            requestedOffset: Long,
        ) {
            val body = response.body
            response.header("Content-Type")?.let { contentType = it }
            val resolvedTotal =
                if (response.code == HTTP_PARTIAL_CONTENT) {
                    parseContentRangeTotal(response.header("Content-Range"))
                        ?: (requestedOffset + body.contentLength().coerceAtLeast(0L))
                } else {
                    if (requestedOffset > 0L && response.code == HTTP_OK) {
                        // Server ignored Range; restart from 0.
                        sequentialEnd = 0L
                    }
                    body.contentLength()
                }
            if (resolvedTotal > 0L) {
                totalLength = resolvedTotal
            }
            synchronized(dataLock) { dataLock.notifyAll() }
            if (resolvedTotal > maxCacheBytes) {
                abortForCacheLimit()
                return
            }

            partFile.parentFile?.mkdirs()
            val initialWritePos = if (response.code == HTTP_OK && requestedOffset > 0L) 0L else requestedOffset
            if (streamResponseToPartFile(body, initialWritePos)) {
                abortForCacheLimit()
                return
            }
            if (totalLength < 0L && !paused && !cancelled) {
                totalLength = sequentialEnd
                publishProgress()
            }
        }

        private fun streamResponseToPartFile(
            body: okhttp3.ResponseBody,
            initialWritePos: Long,
        ): Boolean {
            var exceededCache = false
            RandomAccessFile(partFile, "rw").use { raf ->
                synchronized(fileLock) {
                    if (totalLength in 1L..maxCacheBytes && raf.length() < totalLength) {
                        raf.setLength(totalLength)
                    }
                }
                var writePos = initialWritePos
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                val stream = body.byteStream()
                var lastProgressBytes = writePos
                var lastProgressAtMs = System.currentTimeMillis()
                while (!cancelled && !paused) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    if (writePos + count > maxCacheBytes) {
                        exceededCache = true
                        break
                    }
                    synchronized(fileLock) {
                        raf.seek(writePos)
                        raf.write(buffer, 0, count)
                    }
                    writePos += count
                    synchronized(dataLock) {
                        if (writePos > sequentialEnd) {
                            sequentialEnd = writePos
                        }
                        dataLock.notifyAll()
                    }
                    val now = System.currentTimeMillis()
                    if (writePos - lastProgressBytes >= PROGRESS_BYTE_STEP ||
                        now - lastProgressAtMs >= PROGRESS_TIME_STEP_MS
                    ) {
                        lastProgressBytes = writePos
                        lastProgressAtMs = now
                        publishProgress()
                    }
                }
                publishProgress()
            }
            return exceededCache
        }

        private fun abortForCacheLimit() {
            cancelled = true
            failed = true
            synchronized(fileLock) { runCatching { partFile.delete() } }
            synchronized(dataLock) { dataLock.notifyAll() }
        }

        private fun finalizeFile() {
            synchronized(fileLock) {
                if (partFile.exists()) {
                    if (totalLength > 0L) {
                        RandomAccessFile(partFile, "rw").use { it.setLength(totalLength) }
                    }
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                    touch(finalFile)
                }
            }
            progressFlow(url).value = 1f
            loadedFlow(url).value = ALL_LOADED
            pruneCache()
        }

        fun serve(
            output: OutputStream,
            rangeHeader: String?,
            headOnly: Boolean,
        ) {
            waitForHeaders()
            if (failed && totalLength < 0L) {
                if (rateLimited) {
                    writeHttpStatus(output, RetryAfter.HTTP_TOO_MANY_REQUESTS, "Too Many Requests")
                } else {
                    writeHttpStatus(output, HTTP_BAD_GATEWAY, "Bad Gateway")
                }
                return
            }

            val total = totalLength
            val range = parseRequestRange(rangeHeader, total)
            if (rangeHeader != null && range == null && total > 0L) {
                val resp =
                    "HTTP/1.1 $HTTP_RANGE_NOT_SATISFIABLE Range Not Satisfiable\r\n" +
                        "Content-Range: bytes */$total\r\nConnection: close\r\n\r\n"
                output.write(resp.toByteArray(Charsets.US_ASCII))
                output.flush()
                return
            }

            val start = range?.first ?: 0L
            val end = resolveServeEnd(range, total)
            writeServeHeaders(output, range, total, start, end)
            if (headOnly) return

            if (start > sequentialEnd + AHEAD_FETCH_THRESHOLD_BYTES && !hasRange(start, end)) {
                scope.launch { fetchAheadRange(start, end) }
            }
            streamBody(output, start, end)
        }

        private fun isAwaitingHeaders(): Boolean = totalLength < 0L && !failed && !cancelled && !done.isCompleted

        private fun waitForHeaders() {
            val deadline = System.currentTimeMillis() + HEADER_WAIT_TIMEOUT_MS
            synchronized(dataLock) {
                while (isAwaitingHeaders() && System.currentTimeMillis() < deadline) {
                    dataLock.wait(POLL_INTERVAL_MS)
                }
            }
        }

        private fun resolveServeEnd(
            range: LongRange?,
            total: Long,
        ): Long =
            when {
                range != null && range.last != Long.MAX_VALUE -> range.last
                total > 0L -> total - 1L
                else -> -1L
            }

        private fun writeServeHeaders(
            output: OutputStream,
            range: LongRange?,
            total: Long,
            start: Long,
            end: Long,
        ) {
            val length = if (end >= start) end - start + 1L else -1L
            val headerBuilder = StringBuilder()
            if (range != null && total > 0L) {
                headerBuilder.append("HTTP/1.1 $HTTP_PARTIAL_CONTENT Partial Content\r\n")
                headerBuilder.append("Content-Range: bytes $start-$end/$total\r\n")
            } else {
                headerBuilder.append("HTTP/1.1 $HTTP_OK OK\r\n")
            }
            headerBuilder.append("Content-Type: $contentType\r\n")
            headerBuilder.append("Accept-Ranges: bytes\r\n")
            if (length >= 0L) {
                headerBuilder.append("Content-Length: $length\r\n")
            }
            headerBuilder.append("Connection: close\r\n\r\n")
            output.write(headerBuilder.toString().toByteArray(Charsets.US_ASCII))
            output.flush()
        }

        private fun streamBody(
            output: OutputStream,
            start: Long,
            end: Long,
        ) {
            val reader = SourceStreamReader()
            var dirty = false
            try {
                dirty = streamBodyLoop(output, start, end, reader)
            } finally {
                if (dirty) runCatching { output.flush() }
                reader.close()
            }
        }

        private fun streamBodyLoop(
            output: OutputStream,
            start: Long,
            end: Long,
            reader: SourceStreamReader,
        ): Boolean {
            var pos = start
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            var dirty = false
            while (!cancelled && (end < 0L || pos <= end)) {
                val availableEnd = availableEndAt(pos)
                when {
                    availableEnd > pos -> {
                        val read = reader.read(pos, availableEnd, end, buffer)
                        if (read <= 0 || !writeChunk(output, buffer, read)) return dirty
                        dirty = true
                        pos += read
                    }
                    done.isCompleted -> {
                        if (!finalFile.exists() || pos >= finalFile.length()) return dirty
                    }
                    else -> {
                        if (dirty && !flushChunk(output)) return dirty
                        dirty = false
                        awaitData()
                    }
                }
            }
            return dirty
        }

        private fun awaitData() {
            synchronized(dataLock) {
                dataLock.wait(POLL_INTERVAL_MS)
            }
        }

        private fun flushChunk(output: OutputStream): Boolean =
            try {
                output.flush()
                true
            } catch (_: IOException) {
                false
            }

        private inner class SourceStreamReader {
            private var openFile: File? = null
            private var raf: RandomAccessFile? = null

            fun read(
                pos: Long,
                availableEnd: Long,
                end: Long,
                buffer: ByteArray,
            ): Int =
                synchronized(fileLock) {
                    val sourceFile = if (finalFile.exists()) finalFile else partFile
                    if (!sourceFile.exists()) return@synchronized -1
                    val existing = if (openFile == sourceFile) raf else null
                    val file =
                        existing ?: run {
                            runCatching { raf?.close() }
                            RandomAccessFile(sourceFile, "r").also {
                                raf = it
                                openFile = sourceFile
                            }
                        }
                    val remaining =
                        if (end >= 0L) minOf(availableEnd - pos, end - pos + 1L) else availableEnd - pos
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    file.seek(pos)
                    file.read(buffer, 0, toRead)
                }

            fun close() {
                runCatching { raf?.close() }
                raf = null
                openFile = null
            }
        }

        private fun writeChunk(
            output: OutputStream,
            buffer: ByteArray,
            count: Int,
        ): Boolean =
            try {
                output.write(buffer, 0, count)
                true
            } catch (_: IOException) {
                false
            }

        private fun hasRange(
            start: Long,
            end: Long,
        ): Boolean =
            synchronized(dataLock) {
                if (end >= 0L && end < sequentialEnd) return@synchronized true
                extraRanges.any { start in it && (end < 0L || end in it) }
            }

        private fun availableEndAt(pos: Long): Long =
            synchronized(dataLock) {
                if (pos < sequentialEnd) return@synchronized sequentialEnd
                val match = extraRanges.firstOrNull { pos in it }
                if (match != null) match.last + 1L else pos
            }

        private fun fetchAheadRange(
            start: Long,
            end: Long,
        ) {
            if (start >= maxCacheBytes) return
            val address = url.toHttpUrlOrNull() ?: return
            val rangeEnd = if (end >= start) end else start + AHEAD_FETCH_THRESHOLD_BYTES - 1L
            val request =
                Request
                    .Builder()
                    .url(address)
                    .header("Range", "bytes=$start-$rangeEnd")
                    .build()
            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful && response.code != HTTP_PARTIAL_CONTENT) return@use
                    partFile.parentFile?.mkdirs()
                    val buffer = ByteArray(STREAM_BUFFER_BYTES)
                    val stream = response.body.byteStream()
                    var writePos = start
                    var exceededCache = false
                    RandomAccessFile(partFile, "rw").use { raf ->
                        while (!cancelled && !paused) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            if (writePos + count > maxCacheBytes) {
                                exceededCache = true
                                break
                            }
                            synchronized(fileLock) {
                                if (finalFile.exists()) return@use
                                raf.seek(writePos)
                                raf.write(buffer, 0, count)
                            }
                            synchronized(dataLock) {
                                extraRanges.add(writePos until (writePos + count))
                                dataLock.notifyAll()
                            }
                            writePos += count
                        }
                    }
                    if (exceededCache) {
                        abortForCacheLimit()
                        return@use
                    }
                    publishProgress()
                }
            }
        }

        private fun publishProgress() {
            val total = totalLength
            if (total <= 0L) return
            val seq = (sequentialEnd.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            progressFlow(url).value = seq
            val ranges =
                synchronized(dataLock) {
                    buildList {
                        if (sequentialEnd > 0L) add(0f to seq)
                        for (r in extraRanges) {
                            val s = (r.first.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val e = ((r.last + 1L).toFloat() / total.toFloat()).coerceIn(s, 1f)
                            add(s to e)
                        }
                    }
                }
            loadedFlow(url).value = ranges
        }
    }

    private data class AttemptOutcome(
        val nextAttempt: Int,
        val delayMs: Long,
    )

    companion object {
        private const val CACHE_DIR_NAME = "orbin_video_cache"
        private const val PART_SUFFIX = ".part"
        const val DEFAULT_MAX_CACHE_BYTES = 300L * 1024 * 1024
        private const val MAX_BACKGROUND = 2
        private const val MAX_QUEUED = 6
        private const val MAX_FINISHED = 16
        private const val MAX_RETRIES = 4
        private const val AHEAD_FETCH_THRESHOLD_BYTES = 256L * 1024L
        private const val SERVER_BACKLOG = 50
        private const val LOOPBACK_OCTET_1: Byte = 127
        private const val ID_HEX_LENGTH = 24
        private const val STREAM_BUFFER_BYTES = 16 * 1024
        private const val POLL_INTERVAL_MS = 50L
        private const val HEADER_WAIT_TIMEOUT_MS = 10_000L
        private const val RETRY_BASE_DELAY_MS = 500L
        private const val RETRY_MAX_DELAY_MS = 5_000L
        private const val HTTP_OK = 200
        private const val HTTP_PARTIAL_CONTENT = 206
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_HEADER_FIELDS_TOO_LARGE = 431
        private const val MAX_CLIENT_CONNECTIONS = 16
        private const val CLIENT_READ_TIMEOUT_MS = 5_000
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_METHOD_NOT_ALLOWED = 405
        private const val HTTP_RANGE_NOT_SATISFIABLE = 416
        private const val HTTP_BAD_GATEWAY = 502
        private val ALL_LOADED = listOf(0f to 1f)
    }
}

private fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

private fun parseContentRangeTotal(header: String?): Long? {
    if (header == null) return null
    val slash = header.lastIndexOf('/')
    if (slash < 0) return null
    return header.substring(slash + 1).trim().toLongOrNull()
}

private fun parseRequestRange(
    header: String?,
    totalLength: Long,
): LongRange? {
    if (header == null || !header.startsWith("bytes=", ignoreCase = true)) return null
    val spec = header.substringAfter('=').substringBefore(',').trim()
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startPart = spec.substring(0, dash).trim()
    val endPart = spec.substring(dash + 1).trim()
    return if (startPart.isEmpty()) {
        parseSuffixRange(endPart, totalLength)
    } else {
        parseExplicitRange(startPart, endPart, totalLength)
    }
}

private fun parseSuffixRange(
    endPart: String,
    totalLength: Long,
): LongRange? {
    val suffix = endPart.toLongOrNull()
    return if (suffix == null || suffix <= 0L || totalLength <= 0L) {
        null
    } else {
        val start = (totalLength - suffix).coerceAtLeast(0L)
        start until totalLength
    }
}

private fun parseExplicitRange(
    startPart: String,
    endPart: String,
    totalLength: Long,
): LongRange? {
    val start = startPart.toLongOrNull()
    val invalidStart = start == null || (totalLength > 0L && start >= totalLength)
    return if (invalidStart) {
        null
    } else {
        val parsedEnd = endPart.toLongOrNull()
        val end =
            when {
                parsedEnd != null && totalLength > 0L -> minOf(parsedEnd, totalLength - 1L)
                parsedEnd != null -> parsedEnd
                totalLength > 0L -> totalLength - 1L
                else -> Long.MAX_VALUE
            }
        if (end < start) null else start..end
    }
}

/** What a loopback client asked for, read within [MAX_REQUEST_LINE_BYTES] and [MAX_REQUEST_HEADERS]. */
internal sealed interface LocalRequest {
    /** A line or the header block was larger than a real player ever sends. */
    data object TooLarge : LocalRequest

    data class Parsed(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
    ) : LocalRequest {
        /** The stream id, when the path is exactly `<token>/<id>` for this process's [token]. */
        fun streamId(token: String): String? {
            val separator = path.indexOf('/')
            if (separator <= 0) return null
            val presented = path.substring(0, separator).toByteArray(Charsets.US_ASCII)
            if (!MessageDigest.isEqual(presented, token.toByteArray(Charsets.US_ASCII))) return null
            return path.substring(separator + 1).takeIf { it.isNotEmpty() && '/' !in it }
        }
    }
}

/** Null when the connection closed, or sent something that is not a request line, first. */
internal fun readLocalRequest(
    input: InputStream,
    deadlineMs: Long = System.currentTimeMillis() + REQUEST_READ_DEADLINE_MS,
): LocalRequest? =
    when (val line = readHttpLine(input, deadlineMs)) {
        HttpLine.End -> null
        HttpLine.TooLong -> LocalRequest.TooLarge
        is HttpLine.Text -> {
            val parts = line.value.split(' ')
            // Not a request line at all: nothing worth answering.
            if (parts.size < 2) {
                null
            } else {
                readHeaders(input, deadlineMs)?.let { parsedRequest(parts, it) } ?: LocalRequest.TooLarge
            }
        }
    }

private fun parsedRequest(
    requestLine: List<String>,
    headers: Map<String, String>,
) = LocalRequest.Parsed(
    method = requestLine[0].uppercase(Locale.US),
    path = requestLine[1].substringBefore('?').trimStart('/'),
    headers = headers,
)

/** The header block, lower-cased by name; null when a line or the block is over its limit. */
private fun readHeaders(
    input: InputStream,
    deadlineMs: Long,
): Map<String, String>? {
    val headers = mutableMapOf<String, String>()
    var headerLines = 0
    while (true) {
        val line =
            when (val next = readHttpLine(input, deadlineMs)) {
                HttpLine.End -> ""
                HttpLine.TooLong -> return null
                is HttpLine.Text -> next.value
            }
        if (line.isEmpty()) return headers
        if (++headerLines > MAX_REQUEST_HEADERS) return null
        val colon = line.indexOf(':')
        if (colon > 0) {
            headers[line.substring(0, colon).trim().lowercase(Locale.US)] = line.substring(colon + 1).trim()
        }
    }
}

private sealed interface HttpLine {
    data object End : HttpLine

    data object TooLong : HttpLine

    data class Text(
        val value: String,
    ) : HttpLine
}

private fun readHttpLine(
    input: InputStream,
    deadlineMs: Long,
): HttpLine {
    val sb = StringBuilder()
    while (true) {
        if (System.currentTimeMillis() > deadlineMs) {
            throw SocketTimeoutException("Request read deadline exceeded")
        }
        val b = input.read()
        if (b == -1 || b == '\n'.code) {
            if (b == -1 && sb.isEmpty()) return HttpLine.End
            if (sb.endsWith('\r')) sb.setLength(sb.length - 1)
            return if (sb.length > MAX_REQUEST_LINE_BYTES) HttpLine.TooLong else HttpLine.Text(sb.toString())
        }
        // One byte of slack for the carriage return that ends a line exactly at the limit.
        if (sb.length > MAX_REQUEST_LINE_BYTES) return HttpLine.TooLong
        sb.append(b.toChar())
    }
}

private const val REQUEST_READ_DEADLINE_MS = 5_000L

/** ExoPlayer's requests are a few hundred bytes; these leave an order of magnitude of headroom. */
internal const val MAX_REQUEST_LINE_BYTES = 8 * 1024
internal const val MAX_REQUEST_HEADERS = 64
private const val ACCESS_TOKEN_BYTES = 16
private const val PROGRESS_BYTE_STEP = 256 * 1024L
private const val PROGRESS_TIME_STEP_MS = 100L

private fun randomAccessToken(): String =
    ByteArray(ACCESS_TOKEN_BYTES)
        .also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }

private fun writeHttpStatus(
    output: OutputStream,
    code: Int,
    reason: String,
) {
    val response = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    runCatching {
        output.write(response.toByteArray(Charsets.US_ASCII))
        output.flush()
    }
}
