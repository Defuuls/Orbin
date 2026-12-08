@file:Suppress("MagicNumber")

package com.orbin.ui.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Icons this screen draws until the shared set lands. They stay in the library package so they
 * do not occupy the shared chrome paths.
 */
internal object LibraryIcons {
    val Back = icon("LibraryBack") { chevron() }

    val Refresh =
        icon("LibraryRefresh") {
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

    val Overflow =
        icon("LibraryOverflow") {
            dot(12f, 5f)
            dot(12f, 12f)
            dot(12f, 19f)
        }

    val Sort =
        icon("LibrarySort") {
            bar(4f, 6f, 16f)
            bar(4f, 11f, 12f)
            bar(4f, 16f, 8f)
        }

    val Clear =
        icon("LibraryClear") {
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

    val EyeOff =
        icon("LibraryEyeOff") {
            moveTo(3f, 7f)
            lineTo(4.4f, 5.6f)
            lineTo(18.4f, 19.6f)
            lineTo(17f, 21f)
            lineTo(14.2f, 18.2f)
            curveTo(13.5f, 18.4f, 12.8f, 18.5f, 12f, 18.5f)
            curveTo(7f, 18.5f, 3.2f, 15.4f, 2f, 12f)
            curveTo(2.6f, 10.3f, 3.7f, 8.8f, 5.1f, 7.6f)
            close()
            moveTo(12f, 8f)
            curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
            curveTo(16f, 12.6f, 15.9f, 13.1f, 15.6f, 13.6f)
            lineTo(10.4f, 8.4f)
            curveTo(10.9f, 8.1f, 11.4f, 8f, 12f, 8f)
            close()
        }

    val Check =
        icon("LibraryCheck") {
            moveTo(5f, 12.5f)
            lineTo(7f, 10.5f)
            lineTo(10f, 13.5f)
            lineTo(17f, 6.5f)
            lineTo(19f, 8.5f)
            lineTo(10f, 17.5f)
            close()
        }

    val Library =
        icon("LibraryMark") {
            moveTo(6f, 4f)
            lineTo(10f, 4f)
            lineTo(10f, 20f)
            lineTo(6f, 20f)
            close()
            moveTo(12f, 6f)
            lineTo(18f, 4f)
            lineTo(18f, 18f)
            lineTo(12f, 20f)
            close()
        }
}

private fun icon(
    name: String,
    block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathBuilder = block)
        }.build()

private fun androidx.compose.ui.graphics.vector.PathBuilder.chevron() {
    moveTo(15f, 5f)
    lineTo(8f, 12f)
    lineTo(15f, 19f)
    lineTo(13.2f, 19f)
    lineTo(6.2f, 12f)
    lineTo(13.2f, 5f)
    close()
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.dot(
    cx: Float,
    cy: Float,
) {
    moveTo(cx, cy - 1.6f)
    curveTo(cx + 0.9f, cy - 1.6f, cx + 1.6f, cy - 0.9f, cx + 1.6f, cy)
    curveTo(cx + 1.6f, cy + 0.9f, cx + 0.9f, cy + 1.6f, cx, cy + 1.6f)
    curveTo(cx - 0.9f, cy + 1.6f, cx - 1.6f, cy + 0.9f, cx - 1.6f, cy)
    curveTo(cx - 1.6f, cy - 0.9f, cx - 0.9f, cy - 1.6f, cx, cy - 1.6f)
    close()
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.bar(
    x: Float,
    y: Float,
    width: Float,
) {
    moveTo(x, y - 1f)
    lineTo(x + width, y - 1f)
    lineTo(x + width, y + 1f)
    lineTo(x, y + 1f)
    close()
}
