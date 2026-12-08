@file:Suppress(
    "ReturnCount",
    "LongParameterList",
    "NestedBlockDepth",
    "LongMethod",
)

package com.orbin.media.video

import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

internal const val MAX_LOOPBACK_CONNECTIONS = 16
internal const val IDLE_REQUEST_MS = 5_000

private const val STATUS_OK = 200
private const val STATUS_PARTIAL = 206
private const val STATUS_BAD_REQUEST = 400
private const val STATUS_NOT_FOUND = 404
private const val STATUS_METHOD_NOT_ALLOWED = 405
private const val STATUS_RANGE = 416
private const val STATUS_TOO_LARGE = 431
private const val STATUS_RATE_LIMIT = 429
private const val STATUS_BAD_GATEWAY = 502
private const val COPY_BUFFER = 8 * 1024

/** What a valid token and id currently point at. */
internal interface LoopbackStreams {
    fun open(id: String): ServedMedia?
}

internal class ServedMedia(
    val type: String,
    val session: TransferSession?,
    val file: File?,
)

/**
 * One process-wide listener on 127.0.0.1. Each connection carries one request and then closes.
 * The token is required. A wrong token looks the same as an unknown id.
 */
internal class LoopbackHost(
    private val token: String,
    private val streams: LoopbackStreams,
    private val ceiling: () -> Long,
) {
    private val connections = AtomicInteger(0)
    private val server: ServerSocket =
        ServerSocket(0, MAX_LOOPBACK_CONNECTIONS, InetAddress.getByName("127.0.0.1"))
    private val acceptThread =
        Thread(::acceptLoop, "orbin-video-accept").apply {
            isDaemon = true
            start()
        }

    val port: Int = server.localPort

    fun close() {
        runCatching { server.close() }
        acceptThread.interrupt()
    }

    private fun acceptLoop() {
        while (!server.isClosed) {
            val socket =
                try {
                    server.accept()
                } catch (_: Exception) {
                    return
                }
            if (connections.incrementAndGet() > MAX_LOOPBACK_CONNECTIONS) {
                connections.decrementAndGet()
                runCatching { socket.close() }
                continue
            }
            Thread({
                try {
                    serve(socket)
                } finally {
                    connections.decrementAndGet()
                    runCatching { socket.close() }
                }
            }, "orbin-loopback-connection").apply { isDaemon = true }.start()
        }
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = IDLE_REQUEST_MS
        val request =
            try {
                readLocalRequest(socket.getInputStream())
            } catch (_: SocketTimeoutException) {
                return
            } catch (_: Exception) {
                return
            }
        socket.soTimeout = 0
        val output = socket.getOutputStream()
        when (request) {
            null -> return
            LocalRequest.TooLarge ->
                writeStatus(
                    output,
                    STATUS_TOO_LARGE,
                    "Request Header Fields Too Large",
                    emptyList(),
                    ByteArray(0),
                )
            is LocalRequest.Parsed -> respond(request, output)
        }
    }

    private fun respond(
        request: LocalRequest.Parsed,
        output: OutputStream,
    ) {
        val host = request.headers["host"]
        if (host != null && !hostAllowed(host)) {
            writeStatus(output, STATUS_BAD_REQUEST, "Bad Request", emptyList(), ByteArray(0))
            return
        }
        val id = request.streamId(token)
        val media = id?.let { streams.open(it) }
        if (id == null || media == null) {
            writeStatus(output, STATUS_NOT_FOUND, "Not Found", emptyList(), ByteArray(0))
            return
        }
        if (request.method != "GET" && request.method != "HEAD") {
            writeStatus(output, STATUS_METHOD_NOT_ALLOWED, "Method Not Allowed", emptyList(), ByteArray(0))
            return
        }
        val session = media.session
        val status = session?.failedStatus()
        if (status == STATUS_RATE_LIMIT) {
            writeStatus(output, STATUS_RATE_LIMIT, "Too Many Requests", emptyList(), ByteArray(0))
            return
        }
        val file = session?.publishedFile() ?: media.file
        if (file != null && session?.isFinished() != false) {
            serveFile(request, output, file, media.type, session?.length() ?: file.length())
            return
        }
        if (session == null) {
            writeStatus(output, STATUS_NOT_FOUND, "Not Found", emptyList(), ByteArray(0))
            return
        }
        session.awaitOutcome(HEADER_WAIT_MS)
        when (session.failedStatus()) {
            STATUS_RATE_LIMIT -> {
                writeStatus(output, STATUS_RATE_LIMIT, "Too Many Requests", emptyList(), ByteArray(0))
                return
            }
            STATUS_BAD_GATEWAY -> {
                if (session.prefixFraction() == null && session.publishedFile() == null) {
                    writeStatus(output, STATUS_BAD_GATEWAY, "Bad Gateway", emptyList(), ByteArray(0))
                    return
                }
            }
        }
        serveSession(request, output, session, media.type)
    }

    private fun serveFile(
        request: LocalRequest.Parsed,
        output: OutputStream,
        file: File,
        type: String,
        total: Long,
    ) {
        val window = resolveRange(request.headers["range"], total, ceiling())
        when (window) {
            is RangeWindow.Rejected -> rejectRange(output, total)
            is RangeWindow.Whole -> sendBytes(request, output, STATUS_OK, "OK", type, total, null, file, 0L, total)
            is RangeWindow.Slice ->
                sendBytes(
                    request,
                    output,
                    STATUS_PARTIAL,
                    "Partial Content",
                    type,
                    window.length,
                    "bytes ${window.start}-${window.endInclusive}/$total",
                    file,
                    window.start,
                    window.length,
                )
        }
    }

    private fun serveSession(
        request: LocalRequest.Parsed,
        output: OutputStream,
        session: TransferSession,
        type: String,
    ) {
        val header = request.headers["range"]
        val total = awaitLengthIfNeeded(session, header)
        if (session.failedStatus() == STATUS_RATE_LIMIT) {
            writeStatus(output, STATUS_RATE_LIMIT, "Too Many Requests", emptyList(), ByteArray(0))
            return
        }
        if (total == null) {
            streamUnknown(request, output, session, type)
            return
        }
        val window = resolveRange(header, total, ceiling())
        when (window) {
            is RangeWindow.Rejected -> rejectRange(output, total)
            is RangeWindow.Whole -> streamKnown(request, output, session, type, 0L, total - 1, total, partial = false)
            is RangeWindow.Slice ->
                streamKnown(
                    request,
                    output,
                    session,
                    type,
                    window.start,
                    window.endInclusive,
                    total,
                    partial = true,
                )
        }
    }

    private fun awaitLengthIfNeeded(
        session: TransferSession,
        header: String?,
    ): Long? {
        val existing = session.length()
        if (existing != null) return existing
        if (header == null || header.startsWith("bytes=0-")) return null
        val deadline = System.nanoTime() + HEADER_WAIT_MS * NANOS_PER_MILLI
        while (session.length() == null && System.nanoTime() < deadline && session.failedStatus() == null) {
            session.awaitByte(0L, SHORT_WAIT_MS)
        }
        return session.length()
    }

    private fun streamUnknown(
        request: LocalRequest.Parsed,
        output: OutputStream,
        session: TransferSession,
        type: String,
    ) {
        val headers = linkedMapOf("Content-Type" to type, "Accept-Ranges" to "bytes")
        writeHead(output, STATUS_OK, "OK", headers)
        if (request.method == "HEAD") return
        var position = 0L
        val buffer = ByteArray(COPY_BUFFER)
        while (true) {
            if (!session.awaitByte(position, HEADER_WAIT_MS) && !sessionHoldsOrDone(session, position)) break
            if (!sessionHoldsOrDone(session, position)) break
            val count = session.copyOut(position, buffer.size, buffer)
            if (count <= 0) break
            output.write(buffer, 0, count)
            position += count
            val length = session.length()
            if (length != null && position >= length) break
            if (session.publishedFile() != null && position >= (session.length() ?: position)) break
        }
    }

    private fun streamKnown(
        request: LocalRequest.Parsed,
        output: OutputStream,
        session: TransferSession,
        type: String,
        start: Long,
        endInclusive: Long,
        total: Long,
        partial: Boolean,
    ) {
        val length = endInclusive - start + 1
        val status = if (partial) STATUS_PARTIAL else STATUS_OK
        val reason = if (partial) "Partial Content" else "OK"
        val range = if (partial) "bytes $start-$endInclusive/$total" else null
        val file = session.publishedFile()
        if (file != null) {
            sendBytes(request, output, status, reason, type, length, range, file, start, length)
            return
        }
        val headers = baseHeaders(type, length, range)
        writeHead(output, status, reason, headers)
        if (request.method == "HEAD") return
        var position = start
        val buffer = ByteArray(COPY_BUFFER)
        while (position <= endInclusive) {
            if (!session.awaitByte(position, TRANSFER_BUDGET_MS)) break
            val count =
                session.copyOut(
                    position,
                    minOf(buffer.size.toLong(), endInclusive - position + 1).toInt(),
                    buffer,
                )
            if (count <= 0) break
            output.write(buffer, 0, count)
            position += count
        }
    }

    private fun sendBytes(
        request: LocalRequest.Parsed,
        output: OutputStream,
        status: Int,
        reason: String,
        type: String,
        length: Long,
        range: String?,
        file: File,
        offset: Long,
        count: Long,
    ) {
        writeHead(output, status, reason, baseHeaders(type, length, range))
        if (request.method == "HEAD") return
        file.inputStream().use { input ->
            var skipped = 0L
            while (skipped < offset) {
                val step = input.skip(offset - skipped)
                if (step <= 0L) break
                skipped += step
            }
            var left = count
            val buffer = ByteArray(COPY_BUFFER)
            while (left > 0L) {
                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                if (read < 0) break
                output.write(buffer, 0, read)
                left -= read
            }
        }
    }

    private fun rejectRange(
        output: OutputStream,
        total: Long,
    ) {
        writeStatus(
            output,
            STATUS_RANGE,
            "Range Not Satisfiable",
            listOf("Content-Range" to "bytes */$total"),
            ByteArray(0),
        )
    }

    private fun hostAllowed(host: String): Boolean {
        val expectedPort = port.toString()
        val normalized = host.trim().lowercase()
        return normalized == "127.0.0.1:$expectedPort" || normalized == "localhost:$expectedPort"
    }

    private fun sessionHoldsOrDone(
        session: TransferSession,
        position: Long,
    ): Boolean {
        val length = session.length()
        if (length != null && position >= length) return false
        return session.publishedFile() != null ||
            session.prefixFraction() != null ||
            session.copyOut(position, 1, ByteArray(1)) > 0
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val SHORT_WAIT_MS = 50L
    }
}

private fun baseHeaders(
    type: String,
    length: Long?,
    range: String?,
): Map<String, String> {
    val headers = linkedMapOf("Accept-Ranges" to "bytes", "Content-Type" to type)
    if (length != null && length >= 0L) headers["Content-Length"] = length.toString()
    if (range != null) headers["Content-Range"] = range
    return headers
}

private fun writeStatus(
    output: OutputStream,
    status: Int,
    reason: String,
    extra: List<Pair<String, String>>,
    body: ByteArray,
) {
    val headers = linkedMapOf("Content-Length" to body.size.toString())
    extra.forEach { (name, value) -> headers[name] = value }
    writeHead(output, status, reason, headers)
    output.write(body)
}

private fun writeHead(
    output: OutputStream,
    status: Int,
    reason: String,
    headers: Map<String, String>,
) {
    val text = StringBuilder()
    text
        .append("HTTP/1.1 ")
        .append(status)
        .append(' ')
        .append(reason)
        .append("\r\n")
    headers.forEach { (name, value) ->
        text
            .append(name)
            .append(": ")
            .append(value)
            .append("\r\n")
    }
    text.append("Connection: close\r\n\r\n")
    output.write(text.toString().toByteArray(StandardCharsets.ISO_8859_1))
    output.flush()
}

internal sealed class RangeWindow {
    data object Whole : RangeWindow()

    data class Slice(
        val start: Long,
        val endInclusive: Long,
    ) : RangeWindow() {
        val length: Long get() = endInclusive - start + 1
    }

    data object Rejected : RangeWindow()
}

internal fun resolveRange(
    header: String?,
    total: Long,
    ceiling: Long,
): RangeWindow {
    if (header.isNullOrBlank()) return if (total < 0L) RangeWindow.Rejected else RangeWindow.Whole
    if (total <= 0L) return RangeWindow.Rejected
    val first = header.substringAfter("bytes=", header).substringBefore(',').trim()
    if (!header.trim().lowercase().startsWith("bytes=")) return RangeWindow.Whole
    val bounds = first.split('-', limit = 2)
    if (bounds.size != 2) return RangeWindow.Rejected
    val startText = bounds[0].trim()
    val endText = bounds[1].trim()
    if (startText.isEmpty()) {
        val suffix = endText.toLongOrNull() ?: return RangeWindow.Rejected
        if (suffix <= 0L) return RangeWindow.Rejected
        val length = minOf(suffix, total)
        val start = total - length
        if (start >= ceiling) return RangeWindow.Rejected
        return RangeWindow.Slice(start, total - 1)
    }
    val start = startText.toLongOrNull() ?: return RangeWindow.Rejected
    if (start >= total || start >= ceiling) return RangeWindow.Rejected
    val end =
        if (endText.isEmpty()) {
            total - 1
        } else {
            endText.toLongOrNull() ?: return RangeWindow.Rejected
        }
    if (end < start) return RangeWindow.Rejected
    return RangeWindow.Slice(start, minOf(end, total - 1))
}
