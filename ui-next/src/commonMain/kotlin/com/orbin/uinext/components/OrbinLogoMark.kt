@file:Suppress("MagicNumber")

package com.orbin.uinext.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * The Orbin mark on the icon ground: a pointy-top hexagon, an outer ring, and a
 * filled core, in violetIcon (`#8B5CF6`) on ground (`#0E0B24`).
 * Same silhouette as `docs/assets/orbin-mark.svg` and the Android themed icon.
 */
@Composable
fun OrbinLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = MarkGround,
            cornerRadius = CornerRadius(size.width * MARK_CORNER, size.height * MARK_CORNER),
        )
        val side = minOf(size.width, size.height) * MARK_SCALE
        val scale = minOf(side / MARK_INK_WIDTH, side / MARK_INK_HEIGHT)
        val originX = (size.width - MARK_INK_WIDTH * scale) / 2f - MARK_INK_LEFT * scale
        val originY = (size.height - MARK_INK_HEIGHT * scale) / 2f - MARK_INK_TOP * scale

        fun px(value: Float) = value * scale + originX

        fun py(value: Float) = value * scale + originY

        drawPath(
            path = hexagon(::px, ::py),
            color = VioletIcon,
            style = Stroke(width = HEX_STROKE * scale, join = StrokeJoin.Round),
        )
        val center = Offset(px(CENTER), py(CENTER))
        drawCircle(
            color = VioletIcon,
            radius = RING_RADIUS * scale,
            center = center,
            style = Stroke(width = RING_STROKE * scale),
        )
        drawCircle(
            color = VioletIcon,
            radius = CORE_RADIUS * scale,
            center = center,
        )
    }
}

private fun hexagon(
    px: (Float) -> Float,
    py: (Float) -> Float,
): Path =
    Path().apply {
        moveTo(px(54f), py(33.4f))
        lineTo(px(71.84f), py(43.7f))
        lineTo(px(71.84f), py(64.3f))
        lineTo(px(54f), py(74.6f))
        lineTo(px(36.16f), py(64.3f))
        lineTo(px(36.16f), py(43.7f))
        close()
    }

// Ink bounds of the themed-icon silhouette, including the stroke.
private const val MARK_INK_LEFT = 34.86f
private const val MARK_INK_TOP = 32.1f
private const val MARK_INK_WIDTH = 38.28f
private const val MARK_INK_HEIGHT = 43.8f
private const val CENTER = 54f
private const val HEX_STROKE = 2.6f
private const val RING_STROKE = 2.4f
private const val RING_RADIUS = 13f
private const val CORE_RADIUS = 7f
private const val MARK_CORNER = 0.22f
private const val MARK_SCALE = 0.72f

/** `color.ground` dark, the icon tile. */
private val MarkGround = Color(0xFF0E0B24)

/** `color.accentMark`: icons, not the button fill. */
private val VioletIcon = Color(0xFF8B5CF6)
