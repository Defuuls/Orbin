package com.orbin.ui.settings

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.text.TextLayoutResult

private const val ALPHA_SHIFT = 24
private const val INK_ALPHA = 128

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
            if ((pixels[row + x] ushr ALPHA_SHIFT) < INK_ALPHA) continue
            if (y < top) top = y
            if (y > bottom) bottom = y
            if (x < left) left = x
            if (x > right) right = x
        }
    }
    check(bottom >= top) { "Text drew no ink" }
    return Rect(left.toFloat(), top.toFloat(), (right + 1).toFloat(), (bottom + 1).toFloat())
}
