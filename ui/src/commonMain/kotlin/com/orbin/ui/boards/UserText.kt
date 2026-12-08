package com.orbin.ui.boards

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection

// TODO(follow-up): delete this file and import the shared TextStyle.userText(),
// String.isolateLtr(), and the shared AnnotatedString LTR-isolate builder.

internal fun TextStyle.userText(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

internal fun String.isolateLtr(): String {
    if (isEmpty() || (first() == LTR_START && last() == LTR_END)) return this
    return "$LTR_START$this$LTR_END"
}

/** Paragraph stays Content. Only a URL or a >>N span is isolated. */
internal fun String.isolateEmbeds(): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var cursor = 0
    for (match in EMBED.findAll(this)) {
        if (match.range.first > cursor) builder.append(substring(cursor, match.range.first))
        builder.append(match.value.isolateLtr())
        cursor = match.range.last + 1
    }
    if (cursor < length) builder.append(substring(cursor))
    return builder.toAnnotatedString()
}

private const val LTR_START = '\u2066'
private const val LTR_END = '\u2069'
private val EMBED = Regex("""https?://\S+|>>\d+""")
