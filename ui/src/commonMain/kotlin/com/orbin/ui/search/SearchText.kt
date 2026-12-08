package com.orbin.ui.search

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection

private const val LTR_ISOLATE_START = '\u2066'
private const val LTR_ISOLATE_END = '\u2069'

private val embeddedLtr = Regex("""https?://\S+|>>\d+""")

// TODO(follow-up): delete and use the shared TextStyle.userText().
internal fun TextStyle.userText(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

// TODO(follow-up): delete and use the shared String.isolateLtr().
internal fun String.isolateLtr(): String {
    if (length >= 2 && first() == LTR_ISOLATE_START && last() == LTR_ISOLATE_END) return this
    return "$LTR_ISOLATE_START$this$LTR_ISOLATE_END"
}

// TODO(follow-up): delete and use the shared AnnotatedString LTR-isolate builder.
internal fun String.isolatingEmbeds(): AnnotatedString {
    val builder = AnnotatedString.Builder()
    builder.pushStyle(ParagraphStyle(textAlign = TextAlign.Start, textDirection = TextDirection.Content))
    var cursor = 0
    for (match in embeddedLtr.findAll(this)) {
        if (match.range.first > cursor) {
            builder.append(substring(cursor, match.range.first))
        }
        builder.append(match.value.isolateLtr())
        cursor = match.range.last + 1
    }
    if (cursor < length) builder.append(substring(cursor))
    builder.pop()
    return builder.toAnnotatedString()
}
