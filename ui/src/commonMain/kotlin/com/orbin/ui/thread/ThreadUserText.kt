package com.orbin.ui.thread

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection

// TODO(follow-up): delete and call the shared TextStyle.userText().
internal fun TextStyle.userText(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

// TODO(follow-up): delete and call the shared String.isolateLtr().
internal fun String.isolateLtr(): String = "$LTR_ISOLATE$this$POP_DIRECTIONAL_ISOLATE"

// TODO(follow-up): delete and call the shared AnnotatedString LTR-isolate builder.
internal inline fun AnnotatedString.Builder.isolateLtr(block: AnnotatedString.Builder.() -> Unit) {
    append(LTR_ISOLATE)
    block()
    append(POP_DIRECTIONAL_ISOLATE)
}

private const val LTR_ISOLATE = "\u2066"
private const val POP_DIRECTIONAL_ISOLATE = "\u2069"
