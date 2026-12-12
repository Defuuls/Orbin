package com.orbin.playback.android.cache

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * A scripted origin on virtual time. Each URL serves [Script.bytes]; the script says how the origin
 * misbehaves. Every request is recorded.
 */
class FakeOrigin : Origin {
    data class Script(
        val bytes: ByteArray,
        val contentType: String? = "video/mp4",
        /** Answer 206 to a range; false answers 200 with the whole body (an origin that ignores ranges). */
        val honoursRanges: Boolean = true,
        /** Send no length (a chunked body). */
        val chunked: Boolean = false,
        /** The status to answer instead of serving, for every request. */
        val status: Int? = null,
        val retryAfter: String? = null,
        /** The first N requests close the body after [closeAfterBytes] bytes. */
        val earlyCloses: Int = 0,
        val closeAfterBytes: Int = 0,
        /** The first N requests fail before headers with an IOException. */
        val connectFailures: Int = 0,
        /** Never send headers. */
        val noHeaders: Boolean = false,
        /** Virtual time before the headers arrive. */
        val headerDelayMs: Long = 0,
        /** Stop sending after this many bytes of a body (from the request's start) until [release]. */
        val stallAfterBytes: Int? = null,
        /** Each read returns at most this many bytes, after [readDelayMs] of virtual time. */
        val chunkBytes: Int = 16 * 1024,
        val readDelayMs: Long = 0,
        /** Ranged requests (from > 0) after the first answer as if ranges were ignored. */
        val ignoreRangeOnResume: Boolean = false,
    )

    data class Request(
        val url: String,
        val from: Long,
    )

    private val scripts = HashMap<String, Script>()
    private val requestCounts = HashMap<String, Int>()
    val requests = mutableListOf<Request>()
    private val stallGate = CompletableDeferred<Unit>()

    fun serve(
        url: String,
        script: Script,
    ) {
        scripts[url] = script
    }

    fun serve(
        url: String,
        bytes: ByteArray,
    ) = serve(url, Script(bytes))

    /** Let every stalled body continue; from now on nothing stalls. */
    fun release() {
        stallGate.complete(Unit)
    }

    fun requestsFor(url: String): List<Request> = requests.filter { it.url == url }

    override suspend fun open(
        url: String,
        from: Long,
    ): OriginResponse {
        val script = scripts[url] ?: throw IOException("no script for $url")
        requests += Request(url, from)
        val attempt = requestCounts.merge(url, 1, Int::plus)!!
        if (script.noHeaders) awaitCancellation()
        if (script.headerDelayMs > 0) delay(script.headerDelayMs)
        if (attempt <= script.connectFailures) throw IOException("connection refused")
        script.status?.let { return response(it, script, null, 0, ByteArray(0), Int.MAX_VALUE) }
        val ignore = !script.honoursRanges || (script.ignoreRangeOnResume && from > 0)
        val start = if (from > 0 && !ignore) from else 0
        val body = script.bytes.copyOfRange(start.toInt(), script.bytes.size)
        val total = if (script.chunked) null else script.bytes.size.toLong()
        val closeAt = if (attempt <= script.earlyCloses) script.closeAfterBytes else Int.MAX_VALUE
        val status = if (from > 0 && !ignore) 206 else 200
        return response(status, script, total, start, body, closeAt)
    }

    private fun response(
        status: Int,
        script: Script,
        total: Long?,
        start: Long,
        body: ByteArray,
        closeAt: Int,
    ) = OriginResponse(
        status = status,
        contentType = script.contentType,
        totalLength = total,
        bodyStart = start,
        retryAfter = script.retryAfter,
        body = ScriptedBody(body, script, closeAt),
    )

    private inner class ScriptedBody(
        private val body: ByteArray,
        private val script: Script,
        private val closeAt: Int,
    ) : OriginBody {
        private var position = 0
        var closed = false

        override suspend fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (script.readDelayMs > 0) delay(script.readDelayMs)
            val stall = script.stallAfterBytes
            if (stall != null && position >= stall) stallGate.await()
            if (position >= closeAt) throw IOException("origin closed early")
            if (position >= body.size) return -1
            var n = minOf(length, script.chunkBytes, body.size - position, closeAt - position)
            if (stall != null && position < stall) n = minOf(n, stall - position)
            body.copyInto(buffer, offset, position, position + n)
            position += n
            return n
        }

        override fun close() {
            closed = true
        }
    }
}

/** Deterministic bytes, so a file can be compared byte for byte. */
fun media(size: Int): ByteArray = ByteArray(size) { (it * 31 + it / 251).toByte() }
