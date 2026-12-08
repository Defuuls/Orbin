@file:Suppress(
    "TooManyFunctions",
    "ReturnCount",
    "LongMethod",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "ComplexCondition",
)

package com.orbin.media.video

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.RandomAccessFile
import java.util.TreeMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal const val HEADER_WAIT_MS = 10_000L
internal const val TRANSFER_BUDGET_MS = 15_000L
internal const val MAX_EXTRA_ATTEMPTS = 4
internal const val SIDE_FETCH_GAP_BYTES = 256L * 1024L

private const val HTTP_OK = 200
private const val HTTP_PARTIAL = 206
private const val HTTP_RATE_LIMIT = 429
private const val HTTP_BAD_GATEWAY = 502

/** Why a transfer stopped talking to the origin. */
internal enum class TransferEnd {
    COMPLETE,
    RATE_LIMITED,
    FAILED,
    CANCELLED,
}

/**
 * Bytes of one remote object, readable as they arrive.
 * A far seek is fetched on its own. The forward download keeps going.
 * A rate limit is not retried. A drop before the promised length is, inside a time budget.
 * A stall after headers is not retried here.
 */
internal class TransferSession(
    val remoteUrl: String,
    val id: String,
    private val disk: VideoDisk,
    private val extension: String,
    private val originCalls: OkHttpClient,
    private val ceilingBytes: () -> Long,
    private val clock: () -> Long,
    private val onUpdate: () -> Unit,
) {
    private val lock = ReentrantLock()
    private val arrived = lock.newCondition()
    private val calls = mutableListOf<Call>()
    private val covered = TreeMap<Long, Long>()

    private var storage: RandomAccessFile? = null
    private var totalLength: Long? = null
    private var contentType: String? = null
    private var prefix = 0L
    private var end = TransferEnd.COMPLETE
    private var terminalStatus: Int? = null
    private var cancelled = false
    private var published: File? = null
    private var sideStarts = mutableSetOf<Long>()
    private var forwardRunning = false

    val part: File get() = disk.partialFile(id, extension)
    val finished: File get() = disk.finishedFile(id, extension)

    fun contentType(): String = contentType ?: "video/webm"

    fun length(): Long? = lock.withLock { totalLength }

    fun failedStatus(): Int? = lock.withLock { terminalStatus }

    fun isFinished(): Boolean = lock.withLock { published != null }

    fun isFailed(): Boolean =
        lock.withLock {
            terminalStatus != null &&
                published == null &&
                !forwardRunning &&
                sideStarts.isEmpty()
        }

    fun publishedFile(): File? = lock.withLock { published }

    fun prefixFraction(): Float? =
        lock.withLock {
            val total = totalLength ?: return null
            if (total <= 0L) return null
            if (published != null) return 1f
            return (prefix.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }

    fun coveredFractions(): List<Pair<Float, Float>> =
        lock.withLock {
            val total = totalLength
            if (published != null) return listOf(0f to 1f)
            if (total == null || total <= 0L) return emptyList()
            return coveredRanges().map { (start, endExclusive) ->
                (start.toFloat() / total.toFloat()) to (endExclusive.toFloat() / total.toFloat())
            }
        }

    fun start() {
        Thread({ runForward() }, "orbin-video-forward").apply { isDaemon = true }.start()
    }

    /** Blocks until headers, a failure, or the first stored byte. Returns the terminal status. */
    fun awaitOutcome(waitMs: Long): Int? {
        val deadline = System.nanoTime() + waitMs * NANOS_PER_MILLI
        lock.withLock {
            while (terminalStatus == null && totalLength == null && prefix == 0L && published == null && !cancelled) {
                val left = deadline - System.nanoTime()
                if (left <= 0L) return terminalStatus
                arrived.awaitNanos(left)
            }
            return terminalStatus
        }
    }

    fun cancel() {
        val pending =
            lock.withLock {
                cancelled = true
                arrived.signalAll()
                calls.toList()
            }
        pending.forEach { runCatching { it.cancel() } }
        lock.withLock {
            closeStorage()
            if (published == null) {
                part.delete()
            }
        }
    }

    /** Blocks until [position] is stored, the transfer ends, or [waitMs] elapses. */
    fun awaitByte(
        position: Long,
        waitMs: Long,
    ): Boolean {
        val deadline = System.nanoTime() + waitMs * NANOS_PER_MILLI
        lock.withLock {
            while (!holds(position) && !endedWithout(position)) {
                val left = deadline - System.nanoTime()
                if (left <= 0L) return false
                ensureSideFetch(position)
                arrived.awaitNanos(left)
            }
            return holds(position)
        }
    }

    fun read(
        position: Long,
        length: Int,
    ): Int {
        lock.withLock {
            val file = storage ?: published?.let { RandomAccessFile(it, "r").also { opened -> storage = opened } }
            if (file == null) return -1
            val available = contiguousFrom(position)
            if (available <= 0L) return -1
            val count = minOf(length.toLong(), available).toInt()
            file.seek(position)
            val buffer = ByteArray(count)
            val got = file.read(buffer)
            if (got <= 0) return -1
            return got
        }
    }

    fun copyOut(
        position: Long,
        length: Int,
        target: ByteArray,
    ): Int {
        lock.withLock {
            val file = openRead() ?: return -1
            val available = contiguousFrom(position)
            if (available <= 0L) return 0
            val count = minOf(length.toLong(), available).toInt()
            file.seek(position)
            return file.read(target, 0, count).coerceAtLeast(0)
        }
    }

    private fun runForward() {
        val started = clock()
        var attempt = 0
        val maxAttempts = 1 + MAX_EXTRA_ATTEMPTS
        while (attempt < maxAttempts && clock() - started < TRANSFER_BUDGET_MS) {
            if (lock.withLock { cancelled || published != null }) return
            attempt += 1
            val outcome = fetchForwardOnce(started)
            when (outcome) {
                Attempt.DONE, Attempt.RATE_LIMIT, Attempt.STALLED, Attempt.TOO_BIG, Attempt.CANCELLED -> return
                Attempt.RETRY -> Unit
            }
        }
        finishIncomplete()
    }

    private fun fetchForwardOnce(startedAt: Long): Attempt {
        val offset = lock.withLock { prefix }
        val request = rangeRequest(offset)
        val call = originCalls.newCall(request)
        track(call)
        val headersArrived = java.util.concurrent.CountDownLatch(1)
        val watchdog =
            Thread({
                if (!headersArrived.await(HEADER_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    call.cancel()
                }
            }, "orbin-video-headers").apply { isDaemon = true }
        watchdog.start()
        return try {
            call.execute().use { response ->
                headersArrived.countDown()
                consumeForward(response, offset, startedAt)
            }
        } catch (_: Exception) {
            headersArrived.countDown()
            when {
                lock.withLock { cancelled } -> Attempt.CANCELLED
                call.isCanceled() -> {
                    fail(HTTP_BAD_GATEWAY)
                    Attempt.DONE
                }
                else -> Attempt.RETRY
            }
        } finally {
            untrack(call)
            headersArrived.countDown()
        }
    }

    private fun consumeForward(
        response: Response,
        offset: Long,
        startedAt: Long,
    ): Attempt {
        if (response.code == HTTP_RATE_LIMIT) {
            fail(HTTP_RATE_LIMIT)
            return Attempt.RATE_LIMIT
        }
        if (response.code != HTTP_OK && response.code != HTTP_PARTIAL) {
            return if (clock() - startedAt >= TRANSFER_BUDGET_MS) {
                finishIncomplete()
                Attempt.DONE
            } else {
                Attempt.RETRY
            }
        }
        if (offset > 0L && response.code == HTTP_OK) {
            lock.withLock {
                prefix = 0L
                covered.clear()
                openWrite().setLength(0L)
            }
        }
        rememberHeaders(response, offset)
        val promised = response.header("Content-Length")?.toLongOrNull()
        if (objectExceedsCeiling(promised, offset)) {
            failOverCeiling()
            return Attempt.TOO_BIG
        }
        val knownLength = response.body.contentLength()
        val base = if (offset > 0L && response.code != HTTP_OK) offset else 0L
        if (knownLength in 0 until SMALL_BODY_BYTES) {
            val payload =
                try {
                    response.body.bytes()
                } catch (_: Exception) {
                    return if (offset == lock.withLock { prefix }) Attempt.STALLED else Attempt.RETRY
                }
            var written = 0
            while (written < payload.size) {
                if (lock.withLock { cancelled }) return Attempt.CANCELLED
                val count = minOf(DEFAULT_BUFFER_SIZE, payload.size - written)
                appendForward(payload.copyOfRange(written, written + count), count, base, written.toLong())
                written += count
                if (objectExceedsCeiling(null, lock.withLock { prefix })) {
                    failOverCeiling()
                    return Attempt.TOO_BIG
                }
            }
            if (lock.withLock { totalLength == null }) {
                lock.withLock { totalLength = prefix }
            }
        } else {
            val input = response.body.byteStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var written = 0L
            while (true) {
                if (lock.withLock { cancelled }) return Attempt.CANCELLED
                val count =
                    try {
                        input.read(buffer)
                    } catch (_: Exception) {
                        return if (written == 0L &&
                            offset == lock.withLock { prefix }
                        ) {
                            Attempt.STALLED
                        } else {
                            Attempt.RETRY
                        }
                    }
                if (count < 0) break
                if (count == 0) continue
                appendForward(buffer.copyOf(count), count, base, written)
                written += count
                if (objectExceedsCeiling(null, lock.withLock { prefix })) {
                    failOverCeiling()
                    return Attempt.TOO_BIG
                }
            }
            if (lock.withLock { totalLength == null }) {
                lock.withLock { totalLength = prefix }
            }
        }
        val expected = promised?.let { if (response.code == HTTP_OK) it else offset + it }
        val have = lock.withLock { prefix }
        if (expected != null && have < expected) return Attempt.RETRY
        publishIfComplete()
        return Attempt.DONE
    }

    private fun appendForward(
        buffer: ByteArray,
        count: Int,
        base: Long,
        written: Long,
    ) {
        lock.withLock {
            val file = openWrite()
            val at = if (base == 0L && written == 0L && prefix > 0L) prefix else base + written
            val position = if (responseRestarted(base, written)) 0L else at
            file.seek(position)
            file.write(buffer, 0, count)
            noteCovered(position, position + count)
            prefix = contiguousFrom(0L)
            arrived.signalAll()
        }
        onUpdate()
        publishIfComplete()
    }

    private fun responseRestarted(
        base: Long,
        written: Long,
    ): Boolean = base == 0L && written == 0L && prefix == 0L

    private fun ensureSideFetch(position: Long) {
        if (published != null || cancelled) return
        if (holds(position)) return
        if (position < prefix + SIDE_FETCH_GAP_BYTES) return
        val ceiling = ceilingBytes()
        if (position >= ceiling) return
        if (!sideStarts.add(position)) return
        Thread({ runSide(position) }, "orbin-video-range").apply { isDaemon = true }.start()
    }

    private fun runSide(position: Long) {
        val call = originCalls.newCall(rangeRequest(position))
        track(call)
        try {
            call.execute().use { response ->
                if (response.code == HTTP_OK) {
                    restartFromFull(response)
                    return
                }
                if (response.code != HTTP_PARTIAL) return
                rememberHeaders(response, position)
                val body = response.body.byteStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var cursor = position
                while (true) {
                    val count = body.read(buffer)
                    if (count < 0) break
                    lock.withLock {
                        val file = openWrite()
                        file.seek(cursor)
                        file.write(buffer, 0, count)
                        noteCovered(cursor, cursor + count)
                        prefix = contiguousFrom(0L)
                        arrived.signalAll()
                    }
                    cursor += count
                    onUpdate()
                }
                publishIfComplete()
            }
        } catch (_: Exception) {
            // The forward download still covers the picture. A failed side seek can be asked again.
            lock.withLock { sideStarts.remove(position) }
        } finally {
            untrack(call)
            lock.withLock {
                sideStarts.remove(position)
                arrived.signalAll()
            }
        }
    }

    private fun restartFromFull(response: Response) {
        lock.withLock {
            prefix = 0L
            covered.clear()
            openWrite().setLength(0L)
        }
        rememberHeaders(response, 0L)
        val body = response.body.byteStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var cursor = 0L
        while (true) {
            val count = body.read(buffer)
            if (count < 0) break
            lock.withLock {
                val file = openWrite()
                file.seek(cursor)
                file.write(buffer, 0, count)
                noteCovered(cursor, cursor + count)
                prefix = contiguousFrom(0L)
                arrived.signalAll()
            }
            cursor += count
        }
        publishIfComplete()
    }

    private fun rememberHeaders(
        response: Response,
        offset: Long,
    ) {
        val type = response.header("Content-Type")
        val declared =
            response.header("Content-Length")?.toLongOrNull()
                ?: response.body.contentLength().takeIf { it >= 0L }
        val total =
            response.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                ?: declared?.let { length -> if (response.code == HTTP_OK) length else offset + length }
        lock.withLock {
            if (type != null) contentType = type.substringBefore(';').trim()
            if (total != null && total >= 0L) totalLength = total
        }
        onUpdate()
    }

    private fun objectExceedsCeiling(
        promised: Long?,
        already: Long,
    ): Boolean {
        val ceiling = ceilingBytes()
        if (promised != null && promised > ceiling) return true
        return already > ceiling
    }

    private fun failOverCeiling() {
        fail(HTTP_BAD_GATEWAY)
        lock.withLock {
            closeStorage()
            part.delete()
            disk.metaFile(id).delete()
            published = null
        }
    }

    private fun fail(status: Int) {
        lock.withLock {
            terminalStatus = status
            end = if (status == HTTP_RATE_LIMIT) TransferEnd.RATE_LIMITED else TransferEnd.FAILED
            forwardRunning = false
            arrived.signalAll()
        }
        onUpdate()
    }

    private fun finishIncomplete() {
        lock.withLock {
            forwardRunning = false
            if (prefix == 0L && covered.isEmpty()) {
                terminalStatus = HTTP_BAD_GATEWAY
                end = TransferEnd.FAILED
            } else {
                end = TransferEnd.COMPLETE
                val known = totalLength
                if (known == null) totalLength = prefix
            }
            arrived.signalAll()
        }
        publishIfComplete()
        onUpdate()
    }

    private fun publishIfComplete() {
        val target =
            lock.withLock {
                val total = totalLength
                if (published != null || cancelled) return
                if (total == null || prefix < total) return
                closeStorage()
                if (finished.exists()) finished.delete()
                if (!part.renameTo(finished)) {
                    part.copyTo(finished, overwrite = true)
                    part.delete()
                }
                published = finished
                totalLength = finished.length()
                prefix = finished.length()
                forwardRunning = false
                terminalStatus = null
                arrived.signalAll()
                finished
            }
        disk.writeMeta(id, target.length(), crc32(target))
        target.setLastModified(clock())
        onUpdate()
    }

    private fun rangeRequest(offset: Long): Request {
        val builder = Request.Builder().url(remoteUrl)
        if (offset > 0L) builder.header("Range", "bytes=$offset-")
        return builder.build()
    }

    private fun track(call: Call) {
        lock.withLock {
            calls.add(call)
            forwardRunning = true
        }
    }

    private fun untrack(call: Call) {
        lock.withLock { calls.remove(call) }
    }

    private fun holds(position: Long): Boolean =
        contiguousFrom(position) > 0L || (published != null && position < (totalLength ?: 0L))

    private fun endedWithout(position: Long): Boolean {
        if (cancelled) return true
        if (published != null) return !holds(position)
        if (terminalStatus != null && !forwardRunning && sideStarts.isEmpty()) return !holds(position)
        return false
    }

    private fun noteCovered(
        start: Long,
        endExclusive: Long,
    ) {
        if (endExclusive <= start) return
        var from = start
        var to = endExclusive
        val lower = covered.floorEntry(start)
        if (lower != null && lower.value >= start) {
            from = lower.key
            to = maxOf(to, lower.value)
            covered.remove(lower.key)
        }
        while (true) {
            val next = covered.ceilingEntry(from) ?: break
            if (next.key > to) break
            to = maxOf(to, next.value)
            covered.remove(next.key)
        }
        covered[from] = to
    }

    private fun contiguousFrom(position: Long): Long {
        val entry = covered.floorEntry(position) ?: return 0L
        if (entry.value <= position) return 0L
        return entry.value - position
    }

    private fun coveredRanges(): List<Pair<Long, Long>> = covered.entries.map { it.key to it.value }

    private fun openWrite(): RandomAccessFile {
        val current = storage
        if (current != null) return current
        part.parentFile?.mkdirs()
        return RandomAccessFile(part, "rw").also { storage = it }
    }

    private fun openRead(): RandomAccessFile? {
        storage?.let { return it }
        val file = published ?: part.takeIf { it.isFile } ?: finished.takeIf { it.isFile } ?: return null
        return RandomAccessFile(file, "r").also { storage = it }
    }

    private fun closeStorage() {
        runCatching { storage?.close() }
        storage = null
    }

    private enum class Attempt {
        DONE,
        RETRY,
        RATE_LIMIT,
        STALLED,
        TOO_BIG,
        CANCELLED,
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val SMALL_BODY_BYTES = 32 * 1024
    }
}
