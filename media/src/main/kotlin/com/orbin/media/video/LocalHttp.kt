@file:Suppress("ReturnCount", "MagicNumber")

package com.orbin.media.video

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/** A request line of this many bytes is still accepted. One byte more is refused. */
internal const val MAX_REQUEST_LINE_BYTES = 8 * 1024

/** Header lines above this count are refused. The count is the lines themselves. */
internal const val MAX_REQUEST_HEADERS = 64

private const val CR = '\r'.code
private const val LF = '\n'.code

/**
 * One loopback request, or a refusal to keep reading it.
 * A closed socket and a line that is not a request are both absent.
 */
internal sealed class LocalRequest {
    data object TooLarge : LocalRequest()

    data class Parsed(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
    ) : LocalRequest() {
        /** The id segment when [path] is exactly `token/id`, otherwise nothing. */
        fun streamId(token: String): String? {
            val parts = path.split('/')
            if (parts.size != 2) return null
            if (parts[0] != token || parts[1].isEmpty()) return null
            return parts[1]
        }
    }
}

/** Reads a single HTTP/1 request. Stops at the size ceiling and does not keep the surplus. */
internal fun readLocalRequest(input: InputStream): LocalRequest? {
    val line = readLimitedLine(input, MAX_REQUEST_LINE_BYTES) ?: return null
    if (line.tooLong) return LocalRequest.TooLarge
    val parsed = parseRequestLine(line.text) ?: return null
    val headers = LinkedHashMap<String, String>()
    var headerCount = 0
    while (true) {
        val header = readLimitedLine(input, MAX_REQUEST_LINE_BYTES) ?: return null
        if (header.tooLong) return LocalRequest.TooLarge
        if (header.text.isEmpty()) break
        headerCount += 1
        if (headerCount > MAX_REQUEST_HEADERS) return LocalRequest.TooLarge
        val split = header.text.indexOf(':')
        if (split <= 0) continue
        val name =
            header.text
                .substring(0, split)
                .trim()
                .lowercase()
        val value = header.text.substring(split + 1).trim()
        if (name.isNotEmpty()) headers.putIfAbsent(name, value)
    }
    return LocalRequest.Parsed(parsed.first, parsed.second, headers)
}

private fun parseRequestLine(line: String): Pair<String, String>? {
    val parts = line.split(' ')
    if (parts.size != 3) return null
    val version = parts[2]
    if (version != "HTTP/1.1" && version != "HTTP/1.0") return null
    val method = parts[0]
    if (method.isEmpty() || method.any { !it.isLetter() }) return null
    val rawPath = parts[1]
    if (!rawPath.startsWith('/')) return null
    val path = rawPath.substringBefore('?').substringBefore('#').trimStart('/')
    return method.uppercase() to path
}

private data class LimitedLine(
    val text: String,
    val tooLong: Boolean,
)

/**
 * One line, CR LF or LF, whose content is at most [maxBytes].
 * A newline exactly at the ceiling is still that line. The next byte makes it too long.
 */
private fun readLimitedLine(
    input: InputStream,
    maxBytes: Int,
): LimitedLine? {
    val buffer = ByteArrayOutputStream()
    while (true) {
        val next = input.read()
        if (next < 0) {
            if (buffer.size() == 0) return null
            val raw = buffer.toByteArray()
            return LimitedLine(String(raw, StandardCharsets.ISO_8859_1), tooLong = false)
        }
        if (next == LF) {
            val raw = buffer.toByteArray()
            val end = if (raw.isNotEmpty() && raw.last().toInt() == CR) raw.size - 1 else raw.size
            val text = String(raw, 0, end, StandardCharsets.ISO_8859_1)
            return LimitedLine(text, tooLong = false)
        }
        if (next == CR) {
            val following = input.read()
            if (following < 0 || following == LF) {
                val text = String(buffer.toByteArray(), StandardCharsets.ISO_8859_1)
                return LimitedLine(text, tooLong = false)
            }
            if (buffer.size() >= maxBytes) return LimitedLine("", tooLong = true)
            buffer.write(CR)
            if (buffer.size() >= maxBytes) return LimitedLine("", tooLong = true)
            buffer.write(following)
            continue
        }
        if (buffer.size() >= maxBytes) return LimitedLine("", tooLong = true)
        buffer.write(next)
    }
}
