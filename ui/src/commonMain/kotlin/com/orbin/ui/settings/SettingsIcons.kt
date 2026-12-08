@file:Suppress("MagicNumber")

package com.orbin.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** The two glyphs Settings draws itself until shared chrome lands. */
internal object SettingsIcons {
    val Back = icon("Back") { chevron() }

    val Search =
        icon("Search") {
            moveTo(10f, 4f)
            curveTo(6.7f, 4f, 4f, 6.7f, 4f, 10f)
            curveTo(4f, 13.3f, 6.7f, 16f, 10f, 16f)
            curveTo(11.4f, 16f, 12.7f, 15.5f, 13.7f, 14.7f)
            lineTo(18f, 19f)
            lineTo(19.4f, 17.6f)
            lineTo(15.1f, 13.3f)
            curveTo(15.9f, 12.3f, 16.4f, 11.2f, 16.4f, 10f)
            curveTo(16.4f, 6.7f, 13.7f, 4f, 10.4f, 4f)
            close()
            moveTo(10f, 6f)
            curveTo(12.2f, 6f, 14f, 7.8f, 14f, 10f)
            curveTo(14f, 12.2f, 12.2f, 14f, 10f, 14f)
            curveTo(7.8f, 14f, 6f, 12.2f, 6f, 10f)
            curveTo(6f, 7.8f, 7.8f, 6f, 10f, 6f)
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
