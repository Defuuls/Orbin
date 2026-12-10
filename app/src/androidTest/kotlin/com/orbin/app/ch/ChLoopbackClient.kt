package com.orbin.app.ch

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI

/**
 * A raw HTTP/1.1 client for probing the loopback server byte for byte. It never follows redirects,
 * never retries, and reports a connection that closed before any status line as [Reply.status] null.
 */
object ChLoopbackClient {
    data class Reply(
        /** Null when the connection closed, or timed out, before a status line arrived. */
        val status: Int?,
        val headers: Map<String, String>,
        val body: ByteArray,
        /** True when the server closed the connection; false when [readTimeoutMs] ran out first. */
        val closedByServer: Boolean,
        val elapsedMs: Long,
    ) {
        fun summary(): Map<String, Any?> =
            mapOf(
                "status" to status,
                "contentLength" to headers["content-length"],
                "contentRange" to headers["content-range"],
                "contentType" to headers["content-type"],
                "acceptRanges" to headers["accept-ranges"],
                "connection" to headers["connection"],
                "bodyBytes" to body.size,
                "closedByServer" to closedByServer,
                "elapsedMs" to elapsedMs,
            )
    }

    /** Sends `METHOD path HTTP/1.1` with a correct Host header plus [headers], or [raw] verbatim when given. */
    fun request(
        url: String,
        method: String = "GET",
        headers: List<Pair<String, String>> = emptyList(),
        raw: ByteArray? = null,
        readTimeoutMs: Int = 20_000,
    ): Reply {
        val uri = URI(url)
        val path = uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
        val request =
            raw ?: buildString {
                append("$method $path HTTP/1.1\r\n")
                if (headers.none { it.first.equals("Host", ignoreCase = true) }) {
                    append("Host: ${uri.host}:${uri.port}\r\n")
                }
                headers.forEach { (name, value) -> append("$name: $value\r\n") }
                append("\r\n")
            }.toByteArray(Charsets.ISO_8859_1)
        val started = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(uri.host, uri.port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = readTimeoutMs
            runCatching { socket.getOutputStream().apply { write(request) }.flush() }
            val bytes = ByteArrayOutputStream()
            val closed = drain(socket.getInputStream(), bytes)
            val elapsed = (System.nanoTime() - started) / 1_000_000
            return parse(bytes.toByteArray(), closed, elapsed)
        }
    }

    /** Opens a connection, sends nothing, and reports how long the server took to close it (null if it never did). */
    fun idleCloseMs(
        host: String,
        port: Int,
        waitMs: Int,
    ): Long? {
        val started = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = waitMs
            return try {
                socket.getInputStream().read()
                (System.nanoTime() - started) / 1_000_000
            } catch (_: SocketTimeoutException) {
                null
            } catch (_: java.io.IOException) {
                (System.nanoTime() - started) / 1_000_000
            }
        }
    }

    private fun drain(
        input: InputStream,
        into: ByteArrayOutputStream,
    ): Boolean {
        val buffer = ByteArray(BUFFER)
        return try {
            while (true) {
                val n = input.read(buffer)
                if (n < 0) return true
                into.write(buffer, 0, n)
            }
            @Suppress("UNREACHABLE_CODE")
            true
        } catch (_: SocketTimeoutException) {
            false
        } catch (_: java.io.IOException) {
            true
        }
    }

    private fun parse(
        bytes: ByteArray,
        closed: Boolean,
        elapsedMs: Long,
    ): Reply {
        val headerEnd = indexOf(bytes, "\r\n\r\n".toByteArray()).takeIf { it >= 0 }
        val lfEnd = indexOf(bytes, "\n\n".toByteArray()).takeIf { it >= 0 }
        val (end, separator) =
            when {
                headerEnd != null -> headerEnd to 4
                lfEnd != null -> lfEnd to 2
                else -> return Reply(statusOf(bytes), emptyMap(), ByteArray(0), closed, elapsedMs)
            }
        val head = String(bytes, 0, end, Charsets.ISO_8859_1).lines()
        val status =
            head
                .firstOrNull()
                ?.split(' ')
                ?.getOrNull(1)
                ?.toIntOrNull()
        val headers =
            head
                .drop(1)
                .mapNotNull { line ->
                    val colon = line.indexOf(':')
                    if (colon <=
                        0
                    ) {
                        null
                    } else {
                        line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
                    }
                }.toMap()
        val body = bytes.copyOfRange(end + separator, bytes.size)
        return Reply(status, headers, dechunk(body, headers), closed, elapsedMs)
    }

    private fun statusOf(bytes: ByteArray): Int? =
        String(bytes, Charsets.ISO_8859_1)
            .lineSequence()
            .firstOrNull()
            ?.takeIf { it.startsWith("HTTP/") }
            ?.split(' ')
            ?.getOrNull(1)
            ?.toIntOrNull()

    private fun dechunk(
        body: ByteArray,
        headers: Map<String, String>,
    ): ByteArray {
        if (!headers["transfer-encoding"].orEmpty().contains("chunked", ignoreCase = true)) return body
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < body.size) {
            val lineEnd = indexOf(body, "\r\n".toByteArray(), i).takeIf { it >= 0 } ?: break
            val size =
                String(body, i, lineEnd - i, Charsets.ISO_8859_1).substringBefore(';').trim().toIntOrNull(16) ?: break
            if (size == 0) break
            val start = lineEnd + 2
            val stop = minOf(start + size, body.size)
            out.write(body, start, stop - start)
            i = stop + 2
        }
        return out.toByteArray()
    }

    private fun indexOf(
        haystack: ByteArray,
        needle: ByteArray,
        from: Int = 0,
    ): Int {
        outer@ for (i in from..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val BUFFER = 64 * 1024
}
