package com.orbin.ui.text

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles

/**
 * Post text follows its own direction. A Latin post sits on the left in a right-to-left layout,
 * and an Arabic or Hebrew post sits on the right. Header rows and rails do not use this.
 */
fun TextStyle.userText(): TextStyle =
    copy(
        textDirection = TextDirection.Content,
        textAlign = TextAlign.Start,
    )

/** First-strong direction, start-aligned. [color] defaults to color.text. */
@Composable
fun OrbinUserText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextRoles.current.body,
    color: Color = LocalScheme.current.text,
) {
    BasicText(text = text, modifier = modifier, style = style.userText().copy(color = color))
}

/** First-strong direction, start-aligned. [color] defaults to color.text. */
@Composable
fun OrbinUserText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextRoles.current.body,
    color: Color = LocalScheme.current.text,
) {
    BasicText(text = text, modifier = modifier, style = style.userText().copy(color = color))
}

private const val LTR_ISOLATE = "\u2066"
private const val POP_ISOLATE = "\u2069"

/** Wrap [this] so it reads left to right inside a Hebrew or Arabic paragraph. */
fun String.isolateLtr(): String = LTR_ISOLATE + this + POP_ISOLATE

/** Append [text] as one left-to-right isolate. URLs, >>N links, dates, times, and counts. */
fun AnnotatedString.Builder.appendLtrIsolated(text: String) {
    append(LTR_ISOLATE)
    append(text)
    append(POP_ISOLATE)
}

private val embeddedLtr =
    Regex(
        "https?://[^\\s$LTR_ISOLATE$POP_ISOLATE]+|>>>/[A-Za-z0-9]+/\\d+|>>\\d+",
        RegexOption.IGNORE_CASE,
    )

/** Sentence punctuation that never belongs to the URL. ')' is decided by [withoutTrailingUrlPunctuation]. */
private const val URL_TRAILING_PUNCTUATION = ".,;:!?]}'\""

/**
 * Isolate each URL, each >>N quote link, and each cross-board >>>/board/N link inside user text.
 * The scheme match ignores case. The surrounding sentence stays as written.
 * Each new match is wrapped with [isolateLtr]. A run already inside U+2066…U+2069 is left as written.
 * Trailing .,;:!?]}"' stays outside the isolate. A trailing ')' stays outside only while
 * the URL has more ')' than '('. A balanced ')' such as Foo_(bar) stays inside.
 */
fun String.isolateEmbeds(): String {
    val source = this
    return buildString {
        var cursor = 0
        for (match in embeddedLtr.findAll(source)) {
            if (match.range.first > cursor) {
                append(source.substring(cursor, match.range.first))
            }
            val raw = match.value
            if (source.isolateDepthAt(match.range.first) > 0) {
                append(raw)
            } else {
                val kept = raw.withoutTrailingUrlPunctuation()
                append(kept.isolateLtr())
                if (kept.length < raw.length) append(raw.substring(kept.length))
            }
            cursor = match.range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}

/** How many LTR isolates are still open before [index]. */
private fun String.isolateDepthAt(index: Int): Int {
    var depth = 0
    for (cursor in 0 until index) {
        when (this[cursor]) {
            LTR_ISOLATE[0] -> depth++
            POP_ISOLATE[0] -> if (depth > 0) depth--
        }
    }
    return depth
}

private fun String.withoutTrailingUrlPunctuation(): String {
    if (!startsWith("http", ignoreCase = true)) return this
    var end = length
    while (end > 0) {
        val tail = this[end - 1]
        val unmatchedClose = tail == ')' && countOccurrences(')', end) > countOccurrences('(', end)
        if (tail in URL_TRAILING_PUNCTUATION || unmatchedClose) {
            end--
        } else {
            break
        }
    }
    return substring(0, end)
}

private fun String.countOccurrences(
    char: Char,
    end: Int,
): Int {
    var count = 0
    for (index in 0 until end) {
        if (this[index] == char) count++
    }
    return count
}
