@file:Suppress("MagicNumber")

package com.orbin.ui.feed

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedLayout

/** Glyphs the feed draws until the shared chrome set is on main. */
internal object FeedGlyph {
    val image: ImageVector =
        glyph("FeedImage", evenOdd = true) {
            frame(3.5f, 4.5f, 17f, 15f, 1.8f)
            circle(9f, 9.5f, 1.6f)
            moveTo(7.4f, 17.6f)
            lineTo(15.5f, 10.5f)
            lineTo(18.6f, 15.4f)
            lineTo(18.6f, 17.6f)
            close()
        }

    /** Stacked rows. Compact uses this. */
    val rows: ImageVector =
        glyph("FeedRows") {
            roundRect(4f, 4f, 16f, 6f)
            roundRect(4f, 12f, 16f, 6f)
        }

    /** Four tiles. Grid uses this. */
    val grid: ImageVector =
        glyph("FeedGrid") {
            square(4f, 4f, 7f)
            square(13f, 4f, 7f)
            square(4f, 13f, 7f)
            square(13f, 13f, 7f)
        }

    val refresh: ImageVector =
        glyph("FeedRefresh") {
            moveTo(12f, 5f)
            curveTo(8.1f, 5f, 5f, 8.1f, 5f, 12f)
            lineTo(7.2f, 12f)
            curveTo(7.2f, 9.3f, 9.3f, 7.2f, 12f, 7.2f)
            curveTo(14.7f, 7.2f, 16.8f, 9.3f, 16.8f, 12f)
            curveTo(16.8f, 14.7f, 14.7f, 16.8f, 12f, 16.8f)
            lineTo(12f, 19f)
            curveTo(15.9f, 19f, 19f, 15.9f, 19f, 12f)
            curveTo(19f, 8.1f, 15.9f, 5f, 12f, 5f)
            close()
            moveTo(4f, 13f)
            lineTo(8f, 17f)
            lineTo(8f, 9f)
            close()
        }

    val clear: ImageVector =
        glyph("FeedClear") {
            moveTo(6f, 5f)
            lineTo(5f, 6f)
            lineTo(11f, 12f)
            lineTo(5f, 18f)
            lineTo(6f, 19f)
            lineTo(12f, 13f)
            lineTo(18f, 19f)
            lineTo(19f, 18f)
            lineTo(13f, 12f)
            lineTo(19f, 6f)
            lineTo(18f, 5f)
            lineTo(12f, 11f)
            close()
        }

    val check: ImageVector =
        glyph("FeedCheck") {
            moveTo(5f, 12.5f)
            lineTo(7f, 10.5f)
            lineTo(10f, 13.5f)
            lineTo(17f, 6.5f)
            lineTo(19f, 8.5f)
            lineTo(10f, 17.5f)
            close()
        }

    val reply: ImageVector =
        glyph("FeedReply") {
            moveTo(4f, 4f)
            lineTo(20f, 4f)
            lineTo(20f, 15f)
            lineTo(12f, 15f)
            lineTo(8f, 20f)
            lineTo(8f, 15f)
            lineTo(4f, 15f)
            close()
        }
}

/** Card is a picture, Compact is stacked rows, Grid is the 2×2 tile. */
internal fun sheetIcon(layout: FeedLayout): ImageVector =
    when (layout) {
        FeedLayout.Card -> FeedGlyph.image
        FeedLayout.Compact -> FeedGlyph.rows
        FeedLayout.Grid -> FeedGlyph.grid
    }

internal fun ltrIsolate(value: String): String = "\u2066$value\u2069"

private fun glyph(
    name: String,
    evenOdd: Boolean = false,
    block: PathBuilder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                pathBuilder = block,
            )
        }.build()

private fun PathBuilder.square(
    x: Float,
    y: Float,
    side: Float,
) {
    moveTo(x, y)
    lineTo(x + side, y)
    lineTo(x + side, y + side)
    lineTo(x, y + side)
    close()
}

private fun PathBuilder.roundRect(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
) {
    moveTo(x + 1f, y)
    lineTo(x + width - 1f, y)
    lineTo(x + width, y + 1f)
    lineTo(x + width, y + height - 1f)
    lineTo(x + width - 1f, y + height)
    lineTo(x + 1f, y + height)
    lineTo(x, y + height - 1f)
    lineTo(x, y + 1f)
    close()
}

private fun PathBuilder.frame(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    stroke: Float,
) {
    moveTo(x, y)
    lineTo(x + width, y)
    lineTo(x + width, y + height)
    lineTo(x, y + height)
    close()
    moveTo(x + stroke, y + stroke)
    lineTo(x + stroke, y + height - stroke)
    lineTo(x + width - stroke, y + height - stroke)
    lineTo(x + width - stroke, y + stroke)
    close()
}

private fun PathBuilder.circle(
    cx: Float,
    cy: Float,
    radius: Float,
) {
    moveTo(cx, cy - radius)
    curveTo(cx + radius * 0.55f, cy - radius, cx + radius, cy - radius * 0.55f, cx + radius, cy)
    curveTo(cx + radius, cy + radius * 0.55f, cx + radius * 0.55f, cy + radius, cx, cy + radius)
    curveTo(cx - radius * 0.55f, cy + radius, cx - radius, cy + radius * 0.55f, cx - radius, cy)
    curveTo(cx - radius, cy - radius * 0.55f, cx - radius * 0.55f, cy - radius, cx, cy - radius)
    close()
}
