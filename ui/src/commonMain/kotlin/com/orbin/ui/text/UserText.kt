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

private val embeddedLtr = Regex("""https?://\S+|>>\d+""")

/**
 * Isolate each URL and each >>N quote link inside user text.
 * The surrounding sentence stays as written. Each match is wrapped with [isolateLtr].
 */
fun String.isolateEmbeds(): String {
    val source = this
    return buildString {
        var cursor = 0
        for (match in embeddedLtr.findAll(source)) {
            if (match.range.first > cursor) {
                append(source.substring(cursor, match.range.first))
            }
            append(match.value.isolateLtr())
            cursor = match.range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}
