package com.orbin.media.video

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class OriginPump(
    private val origin: OkHttpClient,
    private val cache: LoopbackCache,
) {
    private val pumps =
        Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "origin-fetch").apply { isDaemon = true }
        }
    private val timers =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "origin-timer").apply { isDaemon = true }
        }

    fun start(
        entry: StreamEntry,
        generation: Int,
        singleAttempt: Boolean,
    ) {
        pumps.execute { runAttemptSeries(entry, generation, singleAttempt) }
    }

    fun fetchGap(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ) {
        pumps.execute { runGap(entry, start, endInclusive) }
    }

    fun shutdown() {
        pumps.shutdownNow()
        timers.shutdownNow()
    }

    @Suppress("ReturnCount")
    private fun runAttemptSeries(
        entry: StreamEntry,
        generation: Int,
        singleAttempt: Boolean,
    ) {
        var extraFailures = 0
        var budgetStartedAt = 0L
        while (cache.isCurrent(entry, generation)) {
            when (val outcome = fetchOnce(entry, generation, resume = true)) {
                FetchOutcome.DONE -> {
                    cache.markFinished(entry, generation)
                    return
                }
                FetchOutcome.STOPPED -> return
                FetchOutcome.RATE_LIMITED -> {
                    cache.markFailed(entry, generation, LoopbackCodes.TOO_MANY_REQUESTS)
                    return
                }
                FetchOutcome.HEADER_TIMEOUT -> {
                    cache.markFailed(entry, generation, LoopbackCodes.BAD_GATEWAY)
                    return
                }
                FetchOutcome.TOO_BIG, FetchOutcome.DISK_FULL -> {
                    cache.dropPartial(entry, generation)
                    cache.markFailed(entry, generation, LoopbackCodes.BAD_GATEWAY)
                    return
                }
                FetchOutcome.EARLY_CLOSE -> {
                    if (budgetStartedAt == 0L) budgetStartedAt = System.nanoTime()
                    val waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - budgetStartedAt)
                    val exhausted =
                        singleAttempt ||
                            extraFailures >= PlaybackBudgets.EXTRA_ORIGIN_RETRIES ||
                            waitedMs >= PlaybackBudgets.RETRY_BUDGET_MS
                    if (exhausted) {
                        finishExhausted(entry, generation)
                        return
                    }
                    extraFailures++
                }
            }
        }
    }

    private fun finishExhausted(
        entry: StreamEntry,
        generation: Int,
    ) {
        if (cache.prefixEnd(entry) >
            0L
        ) {
            cache.markPartial(entry, generation)
        } else {
            cache.markFailed(entry, generation, LoopbackCodes.BAD_GATEWAY)
        }
    }

    private fun runGap(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ) {
        val outcome = fetchWindow(entry, start, endInclusive)
        cache.gapFinished(entry, start, outcome == FetchOutcome.DONE)
    }

    private fun fetchOnce(
        entry: StreamEntry,
        generation: Int,
        resume: Boolean,
    ): FetchOutcome {
        val prefix = if (resume) cache.prefixEnd(entry) else 0L
        return fetchAt(entry, generation, prefix, endInclusive = null, resume = resume)
    }

    private fun fetchWindow(
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ): FetchOutcome = fetchAt(entry, generation = entry.generation, start, endInclusive, resume = false)

    private fun fetchAt(
        entry: StreamEntry,
        generation: Int,
        offset: Long,
        endInclusive: Long?,
        resume: Boolean,
    ): FetchOutcome {
        if (resume && !cache.isCurrent(entry, generation)) return FetchOutcome.STOPPED
        val builder = Request.Builder().url(entry.remoteUrl).header("Accept-Encoding", "identity")
        if (offset > 0L || endInclusive != null) {
            val endText = endInclusive?.toString().orEmpty()
            builder.header("Range", "bytes=$offset-$endText")
        }
        val call = origin.newCall(builder.build())
        if (!cache.attachCall(entry, generation, call, resume)) {
            call.cancel()
            return FetchOutcome.STOPPED
        }
        return execute(entry, generation, call, offset, resume)
    }

    private fun execute(
        entry: StreamEntry,
        generation: Int,
        call: Call,
        offset: Long,
        resume: Boolean,
    ): FetchOutcome {
        val headersSeen = AtomicBoolean(false)
        val timeout =
            timers.schedule(
                { if (!headersSeen.get()) call.cancel() },
                PlaybackBudgets.HEADER_WAIT_MS,
                TimeUnit.MILLISECONDS,
            )
        return try {
            call.execute().use { response ->
                headersSeen.set(true)
                timeout.cancel(false)
                consume(entry, generation, response, offset, resume)
            }
        } catch (_: IOException) {
            timeout.cancel(false)
            if (resume && !cache.isCurrent(entry, generation)) {
                FetchOutcome.STOPPED
            } else if (!headersSeen.get()) {
                FetchOutcome.HEADER_TIMEOUT
            } else {
                FetchOutcome.EARLY_CLOSE
            }
        }
    }

    @Suppress("ReturnCount")
    private fun consume(
        entry: StreamEntry,
        generation: Int,
        response: Response,
        offset: Long,
        resume: Boolean,
    ): FetchOutcome {
        if (resume && !cache.isCurrent(entry, generation)) return FetchOutcome.STOPPED
        if (response.code == LoopbackCodes.TOO_MANY_REQUESTS) return FetchOutcome.RATE_LIMITED
        if (response.code != LoopbackCodes.OK && response.code != LoopbackCodes.PARTIAL) return FetchOutcome.EARLY_CLOSE
        val restart = offset > 0L && response.code == LoopbackCodes.OK
        val writeOffset = if (restart || response.code == LoopbackCodes.OK) 0L else contentStart(response) ?: offset
        if (restart) cache.rewind(entry, generation)
        rememberLength(entry, generation, response, writeOffset)
        if (cache.exceedsCeiling(entry)) return FetchOutcome.TOO_BIG
        return writeBody(entry, generation, response, writeOffset, resume)
    }

    private fun rememberLength(
        entry: StreamEntry,
        generation: Int,
        response: Response,
        offset: Long,
    ) {
        val total = totalLength(response, offset)
        val type = response.body.contentType()?.toString() ?: response.header("Content-Type")
        cache.noteDescription(entry, generation, total, type)
    }

    @Suppress("ReturnCount")
    private fun writeBody(
        entry: StreamEntry,
        generation: Int,
        response: Response,
        offset: Long,
        resume: Boolean,
    ): FetchOutcome {
        val promised = bodyLength(response)
        var position = offset
        var received = 0L
        val buffer = ByteArray(LoopbackCodes.READ_CHUNK)
        response.body.byteStream().use { input ->
            while (true) {
                if (resume && !cache.isCurrent(entry, generation)) return FetchOutcome.STOPPED
                val count = input.read(buffer)
                if (count < 0) break
                when (cache.applyChunk(entry, generation, position, buffer, count, guardGeneration = resume)) {
                    StoreWrite.OK -> Unit
                    StoreWrite.DISK_FULL -> return FetchOutcome.DISK_FULL
                    StoreWrite.TOO_BIG -> return FetchOutcome.TOO_BIG
                    StoreWrite.STOPPED -> return FetchOutcome.STOPPED
                }
                position += count
                received += count
            }
        }
        if (promised != null && received < promised) return FetchOutcome.EARLY_CLOSE
        if (response.body.contentLength() < 0L && offset == 0L) cache.noteDescription(entry, generation, position, null)
        return FetchOutcome.DONE
    }

    private fun totalLength(
        response: Response,
        offset: Long,
    ): Long? {
        contentRangeTotal(response)?.let { return it }
        val length = response.body.contentLength()
        if (length >= 0L && response.code == LoopbackCodes.OK) return length
        if (length >= 0L && offset == 0L) return length
        return null
    }

    private fun bodyLength(response: Response): Long? {
        val length = response.body.contentLength()
        return length.takeIf { it >= 0L }
    }

    private fun contentStart(response: Response): Long? = contentRange(response)?.first

    private fun contentRangeTotal(response: Response): Long? = contentRange(response)?.third

    @Suppress("ReturnCount")
    private fun contentRange(response: Response): Triple<Long, Long, Long>? {
        val header = response.header("Content-Range") ?: return null
        val match = CONTENT_RANGE.matchEntire(header.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[RANGE_TOTAL_GROUP].toLongOrNull() ?: return null
        return Triple(start, end, total)
    }

    private companion object {
        val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)")
        const val RANGE_TOTAL_GROUP = 3
    }
}

internal enum class FetchOutcome {
    DONE,
    STOPPED,
    EARLY_CLOSE,
    RATE_LIMITED,
    HEADER_TIMEOUT,
    TOO_BIG,
    DISK_FULL,
}

internal enum class StoreWrite {
    OK,
    DISK_FULL,
    TOO_BIG,
    STOPPED,
}
