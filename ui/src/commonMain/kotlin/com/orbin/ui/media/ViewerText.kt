package com.orbin.ui.media

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.userText

internal const val VIEWER_ELLIPSIS = "\u2026"

/**
 * Shorten [text] to [maxChars] including the ellipsis, then isolate embeds.
 * Isolating after the cut keeps the closing U+2069 when the ellipsis lands inside a URL.
 */
fun truncateThenIsolate(
    text: String,
    maxChars: Int,
): String = truncateEnd(text, maxChars).isolateEmbeds()

fun truncateEnd(
    text: String,
    maxChars: Int,
): String {
    if (maxChars <= 0) return ""
    if (text.length <= maxChars) return text
    if (maxChars == 1) return VIEWER_ELLIPSIS
    return text.take(maxChars - 1).trimEnd() + VIEWER_ELLIPSIS
}

/** Largest [truncateEnd] count whose measured width fits [maxWidthPx]. */
fun maxCharsFitting(
    text: String,
    maxWidthPx: Float,
    measure: (String) -> Float,
): Int {
    if (text.isEmpty() || measure(text) <= maxWidthPx) return text.length
    var low = 1
    var high = text.length
    var best = 1
    while (low <= high) {
        val mid = (low + high) / 2
        if (measure(truncateEnd(text, mid)) <= maxWidthPx) {
            best = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return best
}

/** The viewer's own line. Measure, truncate, then isolate. [OrbinUserText] is not used. */
@Composable
internal fun ViewerFittedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val drawn = style.userText()
    BoxWithConstraints(modifier) {
        val maxPx = constraints.maxWidth.toFloat()
        val shown =
            remember(text, drawn, maxPx) {
                if (maxPx <= 0f) {
                    text.isolateEmbeds()
                } else {
                    truncateThenIsolate(
                        text,
                        maxCharsFitting(text, maxPx, measure = { sample ->
                            measurer
                                .measure(
                                    sample,
                                    style = drawn,
                                    softWrap = false,
                                    maxLines = 1,
                                    constraints = Constraints(maxWidth = Constraints.Infinity),
                                ).size.width
                                .toFloat()
                        }),
                    )
                }
            }
        BasicText(
            text = shown,
            modifier = Modifier.fillMaxWidth(),
            style = drawn.copy(color = color),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
