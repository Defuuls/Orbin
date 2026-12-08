package com.orbin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Latin stays on the left. Hebrew and Arabic stay on the right. */
internal fun String.glyphAlign(): TextAlign = if (any { it in '\u0590'..'\u08FF' }) TextAlign.Right else TextAlign.Left

/** Where a field's wrap-width value sits: absolute left for Latin, absolute right for Hebrew. */
@Composable
internal fun fieldContentAlignment(text: String): Alignment {
    val onTheRight = text.glyphAlign() == TextAlign.Right
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return if (onTheRight == rtl) Alignment.CenterStart else Alignment.CenterEnd
}

private const val ALPHA_SHIFT = 24

/** Painted glyph bounds. Selection paths and [TextLayoutResult.getBoundingBox] are the line box. */
internal fun TextLayoutResult.glyphInk(): Rect {
    val width = size.width.coerceAtLeast(1)
    val height = size.height.coerceAtLeast(1)
    val bitmap = ImageBitmap(width, height, ImageBitmapConfig.Argb8888)
    multiParagraph.paint(Canvas(bitmap), Color.Black)
    val pixels = IntArray(width * height)
    bitmap.readPixels(pixels)
    var top = height
    var bottom = -1
    var left = width
    var right = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if ((pixels[row + x] ushr ALPHA_SHIFT) == 0) continue
            if (y < top) top = y
            if (y > bottom) bottom = y
            if (x < left) left = x
            if (x > right) right = x
        }
    }
    if (bottom < top) return Rect(0f, 0f, width.toFloat(), height.toFloat())
    return Rect(left.toFloat(), top.toFloat(), (right + 1).toFloat(), (bottom + 1).toFloat())
}

/**
 * Padding that makes a centred parent line up the ink. A positive bottom pad lifts ink that sits
 * below the line box; a positive top pad drops ink that sits above it.
 */
@Composable
internal fun rememberInkPads(): Triple<Dp, Dp, (TextLayoutResult) -> Unit> {
    val density = LocalDensity.current
    var top by remember { mutableStateOf(0.dp) }
    var bottom by remember { mutableStateOf(0.dp) }
    val onLayout: (TextLayoutResult) -> Unit = { layout ->
        val ink = layout.glyphInk()
        val lineMid = (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
        val inkMid = (ink.top + ink.bottom) / 2f
        val delta = inkMid - lineMid
        val pad = with(density) { (kotlin.math.abs(delta) * 2f).toDp() }
        val newTop = if (delta < 0f) pad else 0.dp
        val newBottom = if (delta > 0f) pad else 0.dp
        if (top != newTop) top = newTop
        if (bottom != newBottom) bottom = newBottom
    }
    return Triple(top, bottom, onLayout)
}

/** How far to move a line box so its ink, not the line box, is what a parent centres. */
@Composable
internal fun rememberInkShift(): Pair<Dp, (TextLayoutResult) -> Unit> {
    val density = LocalDensity.current
    var shift by remember { mutableStateOf(0.dp) }
    val onLayout: (TextLayoutResult) -> Unit = { layout ->
        val ink = layout.glyphInk()
        val lineMid = (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
        val inkMid = (ink.top + ink.bottom) / 2f
        val next = with(density) { (lineMid - inkMid).toDp() }
        if (shift != next) shift = next
    }
    return shift to onLayout
}
