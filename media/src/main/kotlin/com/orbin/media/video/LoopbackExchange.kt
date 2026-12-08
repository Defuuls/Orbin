package com.orbin.media.video

import java.io.OutputStream
import java.net.Socket
import java.security.MessageDigest

internal object LoopbackExchange {
    fun serve(
        socket: Socket,
        cache: LoopbackCache,
        token: String,
        port: Int,
    ) {
        socket.soTimeout = PlaybackBudgets.IDLE_CONNECTION_MS
        val request =
            try {
                readClientRequest(socket.getInputStream())
            } finally {
                socket.soTimeout = 0
            }
        val output = socket.getOutputStream()
        when (request) {
            ParsedRequest.Unreadable -> Unit
            ParsedRequest.TooLarge -> output.sendStatus(LoopbackCodes.HEADERS_TOO_LARGE)
            is ParsedRequest.Ready -> answer(output, request, cache, token, port)
        }
    }

    private fun answer(
        output: OutputStream,
        request: ParsedRequest.Ready,
        cache: LoopbackCache,
        token: String,
        port: Int,
    ) {
        val host = request.headers["host"]
        if (host != null && !hostAllowed(host, port)) {
            output.sendStatus(LoopbackCodes.BAD_REQUEST)
            return
        }
        val entry = locate(request.path, token, cache)
        if (entry == null) {
            output.sendStatus(LoopbackCodes.NOT_FOUND)
            return
        }
        if (!request.method.equals(GET, ignoreCase = true) && !request.method.equals(HEAD, ignoreCase = true)) {
            output.sendStatus(LoopbackCodes.METHOD_NOT_ALLOWED)
            return
        }
        writeMedia(
            output,
            cache,
            entry,
            request.headers["range"],
            head = request.method.equals(HEAD, ignoreCase = true),
        )
    }

    private fun writeMedia(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        rangeHeader: String?,
        head: Boolean,
    ) {
        val asked = parseByteRequest(rangeHeader)
        val openStream =
            asked is ByteRequest.Entire ||
                (asked is ByteRequest.From && asked.start == 0L && cache.knownLength(entry) == null)
        if (openStream) {
            writeWhole(output, cache, entry, head)
        } else {
            writeRange(output, cache, entry, asked, head)
        }
    }

    private fun writeRange(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        asked: ByteRequest,
        head: Boolean,
    ) {
        if (asked is ByteRequest.Closed && asked.start < cache.byteCeiling) {
            writeClosed(output, cache, entry, asked, head)
            return
        }
        val total = cache.knownLength(entry) ?: cache.waitForLength(entry)
        val slice = total?.let { sliceOf(asked, it) }
        val pastCeiling = slice != null && slice.first >= cache.byteCeiling
        val rejected = total == null || slice == null || asked is ByteRequest.Rejected || pastCeiling
        if (rejected) {
            rejectRange(output, cache, entry, total)
            return
        }
        if (slice.first > cache.prefixEnd(entry)) cache.scheduleGap(entry, slice.first, slice.last)
        if (!cache.awaitRange(entry, slice.first, slice.last)) {
            if (cache.hasPrefix(entry)) {
                writeWhole(output, cache, entry, head)
            } else {
                output.sendStatus(
                    cache.failureStatus(entry) ?: LoopbackCodes.BAD_GATEWAY,
                )
            }
            return
        }
        val headers =
            mediaHeaders(cache, entry) +
                ("Content-Range" to "bytes ${slice.first}-${slice.last}/$total") +
                ("Content-Length" to (slice.last - slice.first + 1L).toString())
        output.sendHead(LoopbackCodes.PARTIAL, headers)
        if (!head) writeSpan(output, cache, entry, slice.first, slice.last)
    }

    private fun writeClosed(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        asked: ByteRequest.Closed,
        head: Boolean,
    ) {
        if (asked.start > cache.prefixEnd(entry)) cache.scheduleGap(entry, asked.start, asked.endInclusive)
        if (!cache.awaitRange(entry, asked.start, asked.endInclusive)) {
            output.sendStatus(cache.failureStatus(entry) ?: LoopbackCodes.BAD_GATEWAY)
            return
        }
        val total = cache.knownLength(entry) ?: (asked.endInclusive + 1L)
        val end = minOf(asked.endInclusive, total - 1L)
        val headers =
            mediaHeaders(cache, entry) +
                ("Content-Range" to "bytes ${asked.start}-$end/$total") +
                ("Content-Length" to (end - asked.start + 1L).toString())
        output.sendHead(LoopbackCodes.PARTIAL, headers)
        if (!head) writeSpan(output, cache, entry, asked.start, end)
    }

    private fun rejectRange(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        total: Long?,
    ) {
        if (total != null) {
            output.sendStatus(LoopbackCodes.RANGE_NOT_SATISFIABLE, listOf(contentRange(total)))
        } else {
            output.sendStatus(cache.failureStatus(entry) ?: LoopbackCodes.BAD_GATEWAY)
        }
    }

    private fun writeWhole(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        head: Boolean,
    ) {
        val firstByte = cache.awaitByte(entry, 0L)
        if (firstByte == null) {
            output.sendStatus(cache.failureStatus(entry) ?: LoopbackCodes.BAD_GATEWAY)
            return
        }
        val complete = cache.finishedLength(entry)
        val headers = mediaHeaders(cache, entry).toMutableList()
        if (complete != null) headers += "Content-Length" to complete.toString()
        output.sendHead(LoopbackCodes.OK, headers)
        if (head) return
        var position = 0L
        while (true) {
            val available = cache.awaitByte(entry, position) ?: break
            val count = minOf(LoopbackCodes.READ_CHUNK.toLong(), available - position + 1L).toInt()
            val bytes = cache.readBytes(entry, position, count)
            if (bytes.isEmpty()) break
            output.write(bytes)
            position += bytes.size
            if (complete != null && position >= complete) break
        }
        output.flush()
    }

    private fun writeSpan(
        output: OutputStream,
        cache: LoopbackCache,
        entry: StreamEntry,
        start: Long,
        endInclusive: Long,
    ) {
        var position = start
        while (position <= endInclusive) {
            val count = minOf(LoopbackCodes.READ_CHUNK.toLong(), endInclusive - position + 1L).toInt()
            val bytes = cache.readBytes(entry, position, count)
            if (bytes.isEmpty()) break
            output.write(bytes)
            position += bytes.size
        }
        output.flush()
    }

    private fun locate(
        path: String,
        token: String,
        cache: LoopbackCache,
    ): StreamEntry? {
        val parts = path.substringBefore('?').split('/')
        if (parts.size != PATH_PARTS) return null
        val given = parts[TOKEN_INDEX]
        val id = parts[ID_INDEX]
        if (given.isEmpty() || id.isEmpty() || !tokensMatch(given, token)) return null
        return cache.find(id)
    }

    private fun mediaHeaders(
        cache: LoopbackCache,
        entry: StreamEntry,
    ): List<Pair<String, String>> =
        listOf(
            "Accept-Ranges" to "bytes",
            "Content-Type" to cache.mediaType(entry),
        )

    private fun hostAllowed(
        host: String,
        port: Int,
    ): Boolean {
        val loopback = "127.0.0.1:$port"
        val local = "localhost:$port"
        return host.equals(loopback, ignoreCase = true) || host.equals(local, ignoreCase = true)
    }

    private fun contentRange(total: Long): Pair<String, String> = "Content-Range" to "bytes */$total"

    private fun tokensMatch(
        given: String,
        expected: String,
    ): Boolean =
        MessageDigest.isEqual(given.toByteArray(Charsets.ISO_8859_1), expected.toByteArray(Charsets.ISO_8859_1))

    private fun sliceOf(
        request: ByteRequest,
        total: Long,
    ): LongRange? {
        if (total <= 0L) return null
        val last = total - 1L
        return when (request) {
            ByteRequest.Entire -> 0L..last
            is ByteRequest.From -> if (request.start > last) null else request.start..last
            is ByteRequest.Closed ->
                if (request.start > last) {
                    null
                } else {
                    request.start..minOf(request.endInclusive, last)
                }
            is ByteRequest.Suffix -> {
                val start = if (request.length >= total) 0L else total - request.length
                start..last
            }
            ByteRequest.Rejected -> null
        }
    }

    private const val GET = "GET"
    private const val HEAD = "HEAD"
    private const val PATH_PARTS = 3
    private const val TOKEN_INDEX = 1
    private const val ID_INDEX = 2
}
