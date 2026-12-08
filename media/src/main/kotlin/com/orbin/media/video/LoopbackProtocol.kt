package com.orbin.media.video

import java.io.InputStream
import java.io.OutputStream

private const val REQUEST_PARTS = 3

internal object LoopbackCodes {
    const val OK = 200
    const val PARTIAL = 206
    const val BAD_REQUEST = 400
    const val NOT_FOUND = 404
    const val METHOD_NOT_ALLOWED = 405
    const val RANGE_NOT_SATISFIABLE = 416
    const val TOO_MANY_REQUESTS = 429
    const val HEADERS_TOO_LARGE = 431
    const val BAD_GATEWAY = 502
    const val READ_CHUNK = 8 * 1024
}

internal sealed interface ParsedRequest {
    data object Unreadable : ParsedRequest

    data object TooLarge : ParsedRequest

    data class Ready(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
    ) : ParsedRequest
}

internal sealed interface ByteRequest {
    data object Entire : ByteRequest

    data class From(
        val start: Long,
    ) : ByteRequest

    data class Closed(
        val start: Long,
        val endInclusive: Long,
    ) : ByteRequest

    data class Suffix(
        val length: Long,
    ) : ByteRequest

    data object Rejected : ByteRequest
}

@Suppress("ReturnCount")
internal fun readClientRequest(input: InputStream): ParsedRequest {
    val line =
        try {
            readLimitedLine(input, PlaybackBudgets.MAX_REQUEST_LINE_BYTES)
        } catch (_: java.io.IOException) {
            return ParsedRequest.Unreadable
        }
    when (line) {
        is LimitedLine.Overflow -> return ParsedRequest.TooLarge
        is LimitedLine.Eof -> return ParsedRequest.Unreadable
        is LimitedLine.Text -> Unit
    }
    val text = line.value
    if (parseRequestLine(text) == null) return ParsedRequest.Unreadable
    val headers = linkedMapOf<String, String>()
    var headerCount = 0
    while (true) {
        val header =
            try {
                readLimitedLine(input, PlaybackBudgets.MAX_REQUEST_LINE_BYTES)
            } catch (_: java.io.IOException) {
                return ParsedRequest.Unreadable
            }
        when (header) {
            is LimitedLine.Overflow -> return ParsedRequest.TooLarge
            is LimitedLine.Eof -> return ParsedRequest.Unreadable
            is LimitedLine.Text -> {
                if (header.value.isEmpty()) break
                headerCount++
                if (headerCount > PlaybackBudgets.MAX_HEADER_LINES) return ParsedRequest.TooLarge
                val name =
                    header.value
                        .substringBefore(':')
                        .trim()
                        .lowercase()
                val value = header.value.substringAfter(':', "").trim()
                if (name.isNotEmpty() && !headers.containsKey(name)) headers[name] = value
            }
        }
    }
    val parts = parseRequestLine(text) ?: return ParsedRequest.Unreadable
    return ParsedRequest.Ready(method = parts.first, path = parts.second, headers = headers)
}

internal fun parseRequestLine(line: String): Pair<String, String>? {
    val parts = line.split(' ')
    if (parts.size != REQUEST_PARTS) return null
    if (!parts[2].startsWith("HTTP/", ignoreCase = true)) return null
    if (parts[0].isEmpty() || parts[1].isEmpty()) return null
    return parts[0] to parts[1]
}

@Suppress("ReturnCount")
internal fun parseByteRequest(header: String?): ByteRequest {
    if (header.isNullOrBlank()) return ByteRequest.Entire
    val first = header.substringBefore(',').trim()
    if (!first.startsWith("bytes=", ignoreCase = true)) return ByteRequest.Rejected
    val spec = first.substringAfter('=').trim()
    if (spec.startsWith("-")) {
        val length = spec.drop(1).toLongOrNull() ?: return ByteRequest.Rejected
        if (length <= 0L) return ByteRequest.Rejected
        return ByteRequest.Suffix(length)
    }
    val start = spec.substringBefore('-').toLongOrNull() ?: return ByteRequest.Rejected
    if (start < 0L) return ByteRequest.Rejected
    val endText = spec.substringAfter('-', "")
    if (endText.isEmpty()) return ByteRequest.From(start)
    val end = endText.toLongOrNull() ?: return ByteRequest.Rejected
    if (end < start) return ByteRequest.Rejected
    return ByteRequest.Closed(start, end)
}

internal fun OutputStream.sendStatus(
    status: Int,
    headers: List<Pair<String, String>> = emptyList(),
    body: ByteArray = ByteArray(0),
) {
    val head =
        buildString {
            append("HTTP/1.1 ")
                .append(status)
                .append(' ')
                .append(reasonPhrase(status))
                .append("\r\n")
            headers.forEach { (name, value) ->
                append(name).append(": ").append(value).append("\r\n")
            }
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
    write(head.toByteArray(Charsets.ISO_8859_1))
    if (body.isNotEmpty()) write(body)
    flush()
}

internal fun OutputStream.sendHead(
    status: Int,
    headers: List<Pair<String, String>>,
) {
    val head =
        buildString {
            append("HTTP/1.1 ")
                .append(status)
                .append(' ')
                .append(reasonPhrase(status))
                .append("\r\n")
            headers.forEach { (name, value) ->
                append(name).append(": ").append(value).append("\r\n")
            }
            append("Connection: close\r\n\r\n")
        }
    write(head.toByteArray(Charsets.ISO_8859_1))
    flush()
}

internal fun reasonPhrase(status: Int): String =
    when (status) {
        LoopbackCodes.OK -> "OK"
        LoopbackCodes.PARTIAL -> "Partial Content"
        LoopbackCodes.BAD_REQUEST -> "Bad Request"
        LoopbackCodes.NOT_FOUND -> "Not Found"
        LoopbackCodes.METHOD_NOT_ALLOWED -> "Method Not Allowed"
        LoopbackCodes.RANGE_NOT_SATISFIABLE -> "Range Not Satisfiable"
        LoopbackCodes.TOO_MANY_REQUESTS -> "Too Many Requests"
        LoopbackCodes.HEADERS_TOO_LARGE -> "Request Header Fields Too Large"
        else -> "Bad Gateway"
    }

private sealed interface LimitedLine {
    data class Text(
        val value: String,
    ) : LimitedLine

    data object Overflow : LimitedLine

    data object Eof : LimitedLine
}

@Suppress("ReturnCount")
private fun readLimitedLine(
    input: InputStream,
    maxBytes: Int,
): LimitedLine {
    var count = 0
    val buffer = ByteArray(maxBytes)
    while (true) {
        val read = input.read()
        if (read < 0) return if (count == 0) LimitedLine.Eof else LimitedLine.Text(decodeLine(buffer, count))
        if (read == '\n'.code) return LimitedLine.Text(decodeLine(buffer, count))
        if (read == '\r'.code) {
            val next = input.read()
            if (next == '\n'.code || next < 0) return LimitedLine.Text(decodeLine(buffer, count))
            if (count >= maxBytes) return LimitedLine.Overflow
            buffer[count] = '\r'.code.toByte()
            count++
            if (count >= maxBytes) return LimitedLine.Overflow
            buffer[count] = next.toByte()
            count++
            continue
        }
        if (count >= maxBytes) return LimitedLine.Overflow
        buffer[count] = read.toByte()
        count++
    }
}

private fun decodeLine(
    buffer: ByteArray,
    count: Int,
): String {
    val end = if (count > 0 && buffer[count - 1] == '\r'.code.toByte()) count - 1 else count
    return String(buffer, 0, end, Charsets.ISO_8859_1)
}
