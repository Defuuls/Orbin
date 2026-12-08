package com.orbin.ui.firstrun

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.orbin.ui.text.appendLtrIsolated

private val ltrRun = Regex("""https?://\S+|>>\d+|\d+""")

/**
 * User text, with each URL, >>N link, and count kept left to right.
 * The surrounding words keep their own direction.
 */
internal fun isolateEmbeddedLtr(text: String): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        for (match in ltrRun.findAll(text)) {
            append(text.substring(index, match.range.first))
            appendLtrIsolated(match.value)
            index = match.range.last + 1
        }
        if (index < text.length) append(text.substring(index))
    }
