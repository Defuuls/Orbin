package com.orbin.ui.onboarding

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.orbin.ui.text.appendLtrIsolated

private val trailingMarks = setOf('.', ',', ';', ':', '!', '?', ']', '}', '"', '\'')

/** A URL, a >>N link, or a count that is not glued to a word. */
private val ltrRun = Regex("""https?://\S+|>>\d+|(?<![\p{L}\p{N}_])\d+(?![\p{L}\p{N}_])""")

/**
 * User text, with each URL, >>N link, and standalone count kept left to right.
 * Trailing punctuation stays outside the isolate. Digits inside a word stay with the word.
 * This becomes the shared isolateEmbeds() when that helper lands.
 */
internal fun isolateEmbeddedLtr(text: String): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        for (match in ltrRun.findAll(text)) {
            val (core, tail) = peelTrailing(match.value)
            if (core.isEmpty()) continue
            append(text.substring(index, match.range.first))
            appendLtrIsolated(core)
            append(tail)
            index = match.range.last + 1
        }
        if (index < text.length) append(text.substring(index))
    }

private fun peelTrailing(raw: String): Pair<String, String> {
    var end = raw.length
    while (end > 0 && raw[end - 1] in trailingMarks) end--
    return raw.substring(0, end) to raw.substring(end)
}
