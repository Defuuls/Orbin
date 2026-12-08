package com.orbin.ui.boards

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.orbin.ui.text.appendLtrIsolated

/**
 * Local stand-in for the shared `String.isolateEmbeds()` landing in #1109.
 * Delete this and call the shared helper once that is on main.
 */
internal fun String.isolateEmbeds(): AnnotatedString {
    val source = this
    return buildAnnotatedString {
        var cursor = 0
        for (match in EMBED.findAll(source)) {
            if (source.insideIsolate(match.range.first)) continue
            val kept = match.value.withoutTrailingUrlPunctuation()
            if (kept.isEmpty()) continue
            val start = match.range.first
            if (start > cursor) append(source.substring(cursor, start))
            appendLtrIsolated(kept)
            cursor = start + kept.length
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}

private fun String.insideIsolate(index: Int): Boolean {
    var depth = 0
    for (i in 0 until index) {
        when (this[i]) {
            LTR_START -> depth++
            LTR_END -> if (depth > 0) depth--
        }
    }
    return depth > 0
}

/** Drop sentence punctuation that the URL regex swallowed. A ')' stays while parentheses are balanced. */
private fun String.withoutTrailingUrlPunctuation(): String {
    if (startsWith(">>")) return this
    var end = length
    while (end > 0) {
        val mark = this[end - 1]
        val drop =
            when (mark) {
                '.', ',', ';', ':', '!', '?', ']', '}', '"', '\'' -> true
                ')' -> {
                    val head = substring(0, end)
                    head.count { it == ')' } > head.count { it == '(' }
                }
                else -> false
            }
        if (!drop) break
        end--
    }
    return substring(0, end)
}

private const val LTR_START = '\u2066'
private const val LTR_END = '\u2069'
private val EMBED = Regex("""(?i)https?://\S+|>>\d+""")
