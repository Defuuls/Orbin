package com.orbin.ui.boards

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import com.orbin.ui.text.appendLtrIsolated

/** User paragraph. Only a URL or a >>N span is handed to [appendLtrIsolated]. */
internal fun String.isolateEmbeds(): AnnotatedString {
    val source = this
    return buildAnnotatedString {
        var cursor = 0
        for (match in EMBED.findAll(source)) {
            if (match.range.first > cursor) append(source.substring(cursor, match.range.first))
            appendLtrIsolated(match.value)
            cursor = match.range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }
}

private val EMBED = Regex("""https?://\S+|>>\d+""")
