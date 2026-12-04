@file:Suppress("MagicNumber")

package com.orbin.uinext.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/**
 * In-app Midnight Electric Orbin mark (`>>` quote chevrons + interlocking play spark)
 * matching `docs/assets/orbin-icon-mark.svg`.
 */
@Composable
fun OrbinLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sx = w / LOGO_CANVAS_SIZE
        val sy = h / LOGO_CANVAS_SIZE

        drawRoundRect(
            color = LogoMidnightNavy,
            cornerRadius = CornerRadius(w * LOGO_CORNER_RATIO, h * LOGO_CORNER_RATIO),
        )

        drawPath(path = leftChevronPath(sx, sy), color = LogoElectricBlue)
        drawPath(path = rightChevronPath(sx, sy), color = LogoElectricBlue)
        drawPath(path = sparkPath(sx, sy), color = LogoSparkCyan)
    }
}

private fun leftChevronPath(
    sx: Float,
    sy: Float,
): Path =
    Path().apply {
        moveTo(192f * sx, 262f * sy)
        lineTo(294f * sx, 262f * sy)
        lineTo(508f * sx, 512f * sy)
        lineTo(294f * sx, 762f * sy)
        lineTo(192f * sx, 762f * sy)
        lineTo(406f * sx, 512f * sy)
        close()
    }

private fun rightChevronPath(
    sx: Float,
    sy: Float,
): Path =
    Path().apply {
        moveTo(358f * sx, 262f * sy)
        lineTo(460f * sx, 262f * sy)
        lineTo(674f * sx, 512f * sy)
        lineTo(460f * sx, 762f * sy)
        lineTo(358f * sx, 762f * sy)
        lineTo(572f * sx, 512f * sy)
        close()
    }

private fun sparkPath(
    sx: Float,
    sy: Float,
): Path =
    Path().apply {
        moveTo(652f * sx, 384f * sy)
        lineTo(832f * sx, 512f * sy)
        lineTo(652f * sx, 640f * sy)
        lineTo(702f * sx, 512f * sy)
        close()
    }

private const val LOGO_CANVAS_SIZE = 1024f
private const val LOGO_CORNER_RATIO = 0.22f

private val LogoMidnightNavy = Color(0xFF0B1021)
private val LogoElectricBlue = Color(0xFF229BFF)
private val LogoSparkCyan = Color(0xFF67E8F9)
