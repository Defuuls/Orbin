package com.orbin.playback.android.cache

import com.orbin.playback.RetryAfter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/** Why a download ended without a finished file. */
sealed interface DownloadFailure {
    /** The origin answered 429. Never retried inside the server; the core runs the visible countdown. */
    data class RateLimited(
        val retryAfterMs: Long?,
    ) : DownloadFailure

    /** The origin answered a status that retrying will not change (a 4xx other than 429). */
    data class Refused(
        val status: Int,
    ) : DownloadFailure

    /** The origin never sent headers within [ServerRetries.headersTimeout]. */
    data object NoHeaders : DownloadFailure

    /** Early closes or other failures used up [ServerRetries.MAX_RETRIES]. */
    data object RetriesExhausted : DownloadFailure

    /** Writing to disk failed: the disk is full, or the folder went away. */
    data object StorageFailed : DownloadFailure

    /** The object is larger than the cache ceiling, so it is not kept. */
    data object TooLarge : DownloadFailure

    /** Dropped, purged, retried by the reader, or shut down. */
    data object Cancelled : DownloadFailure
}

/** Everything a reader or the cache can observe about one download. Immutable. */
data class DownloadState(
    val ranges: ByteRanges = ByteRanges.EMPTY,
    /** The object's length once known: from the origin, or when a body of unknown length ends. */
    val totalLength: Long? = null,
    val contentType: String? = null,
    /** Set once the finished file is in place. */
    val finished: File? = null,
    val failure: DownloadFailure? = null,
) {
    val isDone: Boolean get() = finished != null || failure != null
}

/** Thrown to a reader waiting on bytes of a download that failed. */
class DownloadFailedException(
    val failure: DownloadFailure,
) : IOException("download failed: $failure")

/**
 * One object being fetched into a sparse incomplete file. The forward fetch runs from the end of the
 * stored prefix; at most one out-of-order fetch runs beside it for a far seek, and a newer far seek
 * replaces it. Readers wait for the bytes they need, and are never given a hole.
 *
 * Byte ranges are guarded by this object's own lock, because the forward and far fetches write from
 * IO threads. Everything about which downloads exist and run is the cache's, on its one thread.
 */
@Suppress("TooManyFunctions") // One function per step of a fetch reads closest to the spec.
// An IOException here is an outcome (retry, fail, or give up a far fetch), never lost: each catch maps it.
internal class Download(
    val url: String,
    val key: String,
    val finishedFile: File,
    private val origin: Origin,
    private val storage: CacheStorage,
    private val scope: CoroutineScope,
    /** The cache ceiling right now. Zero means files are kept only while open, so no object is too large. */
    private val ceilingBytes: () -> Long,
    private val wallClockMs: () -> Long,
    /** Called once, from an IO thread, when the download finishes, fails or is cancelled. */
    private val onDone: (Download) -> Unit,
) {
    private val partFile: File = CacheNames.part(finishedFile)
    private val lock = Any()
    private val _state = MutableStateFlow(DownloadState())
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    /** Whether this download may move bytes right now. The cache sets it; fetches wait on it. */
    val permit = MutableStateFlow(false)

    /** Whether a fetch was ever started. A download that never started holds no file. */
    @Volatile var started: Boolean = false
        private set

    private var part: PartFile? = null
    private var forward: Job? = null
    private var far: Job? = null
    private var farStart: Long = -1
    private var readers = 0
    private var doneReported = false

    /** Start fetching, once. Bytes only move while [permit] is true. */
    fun start() {
        synchronized(lock) {
            if (started || _state.value.isDone) return
            started = true
            forward = scope.launch { runForward() }
        }
    }

    /** Stop, delete the incomplete file, and report [DownloadFailure.Cancelled]. */
    fun cancel() = fail(DownloadFailure.Cancelled)

    /** A reader of this download's bytes. Close it when done; the file stays open while any reader is. */
    fun openReader(): DownloadReader {
        synchronized(lock) { readers++ }
        return DownloadReader(this)
    }

    // The forward fetch.

    private suspend fun runForward() {
        var retries = 0
        while (true) {
            when (val outcome = attempt()) {
                Attempt.Complete -> return finish()
                is Attempt.Fatal -> return fail(outcome.failure)
                Attempt.Retryable -> {
                    if (retries == ServerRetries.MAX_RETRIES) return fail(DownloadFailure.RetriesExhausted)
                    delay(ServerRetries.waits[retries])
                    retries++
                }
            }
        }
    }

    private sealed interface Attempt {
        data object Complete : Attempt

        data object Retryable : Attempt

        data class Fatal(
            val failure: DownloadFailure,
        ) : Attempt
    }

    @Suppress("ReturnCount") // Each early return is one way an attempt ends.
    private suspend fun attempt(): Attempt {
        awaitPermit()
        val from = _state.value.ranges.prefixEnd
        val response =
            try {
                withTimeoutOrNull(ServerRetries.headersTimeout) { origin.open(url, from) }
                    ?: return Attempt.Fatal(DownloadFailure.NoHeaders)
            } catch (expected: IOException) {
                return Attempt.Retryable
            }
        response.use {
            val refusal = refusal(response)
            if (refusal != null) return refusal
            // An origin that ignores the range answers 200: start again from byte 0, so the file stays exact.
            val position = if (response.status == HTTP_OK) restartFromZeroIfNeeded(from) else response.bodyStart
            learn(response)
            tooLarge(_state.value.totalLength)?.let { return it }
            return copyBody(response.body, position, forwardFetch = true)
        }
    }

    private fun refusal(response: OriginResponse): Attempt? =
        when {
            response.status == HTTP_TOO_MANY_REQUESTS ->
                Attempt.Fatal(DownloadFailure.RateLimited(RetryAfter.parseMs(response.retryAfter, wallClockMs())))
            response.status == HTTP_OK || response.status == HTTP_PARTIAL -> null
            response.status >= HTTP_SERVER_ERROR -> Attempt.Retryable
            else -> Attempt.Fatal(DownloadFailure.Refused(response.status))
        }

    private fun restartFromZeroIfNeeded(from: Long): Long {
        if (from == 0L && _state.value.ranges.isEmpty) return 0
        synchronized(lock) {
            far?.cancel()
            part?.truncate(0)
            _state.value = _state.value.copy(ranges = ByteRanges.EMPTY)
        }
        return 0
    }

    private fun learn(response: OriginResponse) {
        synchronized(lock) {
            val current = _state.value
            _state.value =
                current.copy(
                    totalLength = current.totalLength ?: response.totalLength,
                    contentType = current.contentType ?: response.contentType,
                )
        }
    }

    private fun tooLarge(length: Long?): Attempt.Fatal? {
        val ceiling = ceilingBytes()
        return if (ceiling > 0 && length != null && length > ceiling) Attempt.Fatal(DownloadFailure.TooLarge) else null
    }

    /** Copy [body] into the file from [start]. The far fetch stops at the next stored byte. */
    @Suppress("ReturnCount") // Each early return is one way a copy ends.
    private suspend fun copyBody(
        body: OriginBody,
        start: Long,
        forwardFetch: Boolean,
    ): Attempt {
        val buffer = ByteArray(CHUNK_BYTES)
        var position = start
        val stopAt =
            if (forwardFetch) {
                Long.MAX_VALUE
            } else {
                _state.value.ranges.nextStartAtOrAfter(start + 1)
                    ?: Long.MAX_VALUE
            }
        while (position < stopAt) {
            awaitPermit()
            val wanted = minOf(CHUNK_BYTES.toLong(), stopAt - position).toInt()
            val read =
                try {
                    body.read(buffer, 0, wanted)
                } catch (expected: IOException) {
                    return Attempt.Retryable
                }
            if (read < 0) break
            tooLarge(position + read)?.let { return it }
            try {
                ensurePart().write(position, buffer, 0, read)
            } catch (expected: IOException) {
                return Attempt.Fatal(DownloadFailure.StorageFailed)
            }
            stored(position, position + read)
            position += read
        }
        // A far fetch just stops; only the forward fetch decides whether the object is complete.
        return if (forwardFetch) forwardBodyEnded() else Attempt.Complete
    }

    private fun forwardBodyEnded(): Attempt =
        synchronized(lock) {
            val current = _state.value
            val total = current.totalLength
            when {
                // A body of unknown length ends where it ends.
                total == null -> {
                    _state.value = current.copy(totalLength = current.ranges.prefixEnd)
                    Attempt.Complete
                }
                current.ranges.coversPrefix(total) -> Attempt.Complete
                // The origin closed before the promised length.
                else -> Attempt.Retryable
            }
        }

    private fun stored(
        start: Long,
        end: Long,
    ) {
        synchronized(lock) {
            _state.value = _state.value.copy(ranges = _state.value.ranges.plus(start, end))
        }
    }

    private suspend fun awaitPermit() {
        if (!permit.value) permit.first { it }
    }

    private fun ensurePart(): PartFile =
        synchronized(lock) {
            part ?: storage.openPart(partFile).also { part = it }
        }

    // The far fetch.

    /**
     * A reader wants [position], well ahead of the stored prefix: fetch it on its own so it becomes
     * readable without waiting for the forward fetch. At most one far fetch runs; a newer one
     * replaces it. A range that would start at or beyond the cache ceiling is not fetched.
     */
    fun fetchAhead(position: Long) {
        val ceiling = ceilingBytes()
        if (ceiling in 1..position) return
        synchronized(lock) {
            val current = _state.value
            if (current.isDone || !started || farStart == position) return
            if (current.totalLength != null && position >= current.totalLength) return
            far?.cancel()
            farStart = position
            far = scope.launch { runFar(position) }
        }
    }

    private suspend fun runFar(start: Long) {
        try {
            val response = withTimeoutOrNull(ServerRetries.headersTimeout) { origin.open(url, start) } ?: return
            response.use {
                // Only an origin that honours the range helps; otherwise the forward fetch will get there.
                if (response.status != HTTP_PARTIAL || response.bodyStart != start) return
                learn(response)
                copyBody(response.body, start, forwardFetch = false)
            }
        } catch (expected: IOException) {
            // A failed far fetch is not a playback failure: the forward fetch continues.
            return
        }
    }

    // Endings.

    private fun finish() {
        val total = _state.value.totalLength ?: 0
        val file =
            synchronized(lock) {
                try {
                    val written = ensurePart()
                    written.truncate(total)
                    written.sync()
                    CacheMeta(total, _state.value.contentType).writeBeside(finishedFile)
                    if (!partFile.renameTo(finishedFile)) throw IOException("rename failed")
                    finishedFile
                } catch (expected: IOException) {
                    null
                }
            }
        if (file == null) return fail(DownloadFailure.StorageFailed)
        synchronized(lock) {
            far?.cancel()
            _state.value = _state.value.copy(finished = file)
            closePartIfUnread()
        }
        reportDone()
    }

    private fun fail(failure: DownloadFailure) {
        synchronized(lock) {
            if (_state.value.isDone) return
            _state.value = _state.value.copy(failure = failure)
            forward?.cancel()
            far?.cancel()
            part?.let { runCatching { it.close() } }
            part = null
            partFile.delete()
            CacheNames.meta(finishedFile).takeIf { _state.value.finished == null }?.delete()
        }
        reportDone()
    }

    private fun reportDone() {
        val first =
            synchronized(lock) {
                val wasReported = doneReported
                doneReported = true
                !wasReported
            }
        if (first) onDone(this)
    }

    // Reading.

    /**
     * Wait until [position] is readable, then read up to [length] bytes there. Returns -1 at the end
     * of the object. Throws [DownloadFailedException] when the download fails first.
     */
    internal suspend fun read(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (position > _state.value.ranges.prefixEnd + FAR_SEEK_BYTES) fetchAhead(position)
        val ready =
            _state.first { s ->
                s.failure != null ||
                    s.ranges.contiguousFrom(position) > 0 ||
                    (s.totalLength != null && position >= s.totalLength)
            }
        ready.failure?.let { throw DownloadFailedException(it) }
        val total = ready.totalLength
        if (total != null && position >= total) return -1
        val available = minOf(length.toLong(), ready.ranges.contiguousFrom(position)).toInt()
        return synchronized(lock) {
            val file = part ?: throw DownloadFailedException(DownloadFailure.Cancelled)
            file.read(position, buffer, offset, available)
        }
    }

    internal fun readerClosed() {
        synchronized(lock) {
            readers--
            closePartIfUnread()
        }
    }

    /** After the finish, the renamed file's handle stays open only while a reader holds it. */
    private fun closePartIfUnread() {
        if (readers > 0 || _state.value.finished == null) return
        part?.let { runCatching { it.close() } }
        part = null
    }

    /** Wait for this download to end. For tests and the cache's own waits. */
    suspend fun awaitDone(): DownloadState = _state.first { it.isDone }

    companion object {
        /** 64 KiB per read and write (performance review). */
        const val CHUNK_BYTES = 64 * 1024

        /** A read this far past the stored prefix starts a far fetch rather than waiting. */
        const val FAR_SEEK_BYTES = 1024L * 1024

        private const val HTTP_OK = 200
        private const val HTTP_PARTIAL = 206
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVER_ERROR = 500
    }
}

/** One reader of a [Download]. Reads wait for bytes; [close] lets the file handle go. */
class DownloadReader internal constructor(
    private val download: Download,
) : AutoCloseable {
    private var closed = false

    val state: StateFlow<DownloadState> get() = download.state

    suspend fun read(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        check(!closed) { "reader is closed" }
        return download.read(position, buffer, offset, length)
    }

    override fun close() {
        if (closed) return
        closed = true
        download.readerClosed()
    }
}
