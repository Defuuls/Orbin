package com.orbin.ui.feed

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow

// TODO(follow-up): delete this file. Call sites already use userText(), isolateLtr(), and withLtrEmbeds().

/** TODO(follow-up): replace with shared `TextStyle.userText()`. */
internal fun TextStyle.userText(): TextStyle = copy(textDirection = TextDirection.Content, textAlign = TextAlign.Start)

/** TODO(follow-up): replace with shared `String.isolateLtr()`. */
internal fun String.isolateLtr(): String = "\u2066$this\u2069"

private val EMBED = Regex("""https?://\S+|>>\d+""")

/**
 * TODO(follow-up): replace with the shared AnnotatedString LTR-isolate builder.
 * A URL or >>N is isolated on its own. The paragraph is not forced left to right.
 */
internal fun String.withLtrEmbeds(): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var cursor = 0
    EMBED.findAll(this).forEach { match ->
        if (match.range.first > cursor) {
            builder.append(substring(cursor, match.range.first))
        }
        builder.append(match.value.isolateLtr())
        cursor = match.range.last + 1
    }
    if (cursor < length) builder.append(substring(cursor))
    return builder.toAnnotatedString()
}

/** TODO(follow-up): inline as BasicText once [TextStyle.userText] and [String.withLtrEmbeds] are shared. */
@Composable
internal fun UserParagraph(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    tag: String? = null,
) {
    var usesContent by remember(text) { mutableStateOf(false) }
    var paragraphRtl by remember(text) { mutableStateOf(false) }
    BasicText(
        text = text.withLtrEmbeds(),
        modifier =
            modifier
                .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .semantics {
                    set(FeedUsesContentDirection, usesContent)
                    set(FeedParagraphRtl, paragraphRtl)
                },
        style = style.userText(),
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { result ->
            usesContent = result.layoutInput.style.textDirection == TextDirection.Content
            paragraphRtl = result.getParagraphDirection(0) == ResolvedTextDirection.Rtl
        },
    )
}
