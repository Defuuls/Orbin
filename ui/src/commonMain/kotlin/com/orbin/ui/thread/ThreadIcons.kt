@file:Suppress("MagicNumber")

package com.orbin.ui.thread

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

/**
 * Stand-in marks for this screen until the shared chrome icons land.
 * Reply actions and Previous are tinted by the caller, which passes [color.text].
 */
internal object ThreadIcons {
    val Back = icon("Back") { chevron(left = true) }
    val Refresh =
        icon("Refresh") {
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
        icon("Overflow") {
            dot(12f, 5f)
            dot(12f, 12f)
            dot(12f, 19f)
        }
    val Collapse = icon("Collapse") { chevron(left = false) }
    val Previous =
        icon("Previous") {
            moveTo(8f, 15f)
            lineTo(12f, 11f)
            lineTo(16f, 15f)
            lineTo(17.4f, 13.6f)
            lineTo(12f, 8.2f)
            lineTo(6.6f, 13.6f)
            close()
        }
    val Share =
        icon("Share") {
            moveTo(14f, 4f)
            lineTo(20f, 4f)
            lineTo(20f, 10f)
            lineTo(18f, 10f)
            lineTo(18f, 7.4f)
            lineTo(11f, 14.4f)
            lineTo(9.6f, 13f)
            lineTo(16.6f, 6f)
            lineTo(14f, 6f)
            close()
            moveTo(6f, 6f)
            lineTo(12f, 6f)
            lineTo(12f, 8f)
            lineTo(8f, 8f)
            lineTo(8f, 16f)
            lineTo(16f, 16f)
            lineTo(16f, 12f)
            lineTo(18f, 12f)
            lineTo(18f, 18f)
            lineTo(6f, 18f)
            close()
        }
    val OpenExternal =
        icon("OpenExternal") {
            moveTo(14f, 5f)
            lineTo(19f, 5f)
            lineTo(19f, 10f)
            lineTo(17f, 10f)
            lineTo(17f, 8.4f)
            lineTo(11f, 14.4f)
            lineTo(9.6f, 13f)
            lineTo(15.6f, 7f)
            lineTo(14f, 7f)
            close()
            square(5f, 9f, 10f)
        }
    val Image = icon("Image") { square(4f, 6f, 16f) }
    val Copy =
        icon("Copy") {
            roundRect(7f, 7f, 12f, 12f)
            moveTo(5f, 15f)
            lineTo(5f, 5f)
            lineTo(15f, 5f)
            lineTo(15f, 7f)
            lineTo(7f, 7f)
            lineTo(7f, 15f)
            close()
        }
    val Watch =
        icon("Watch") {
            moveTo(2f, 12f)
            curveTo(4f, 7f, 8f, 5f, 12f, 5f)
            curveTo(16f, 5f, 20f, 7f, 22f, 12f)
            curveTo(20f, 17f, 16f, 19f, 12f, 19f)
            curveTo(8f, 19f, 4f, 17f, 2f, 12f)
            close()
            moveTo(12f, 9f)
            curveTo(10.3f, 9f, 9f, 10.3f, 9f, 12f)
            curveTo(9f, 13.7f, 10.3f, 15f, 12f, 15f)
            curveTo(13.7f, 15f, 15f, 13.7f, 15f, 12f)
            curveTo(15f, 10.3f, 13.7f, 9f, 12f, 9f)
            close()
        }
    val Save =
        icon("Save") {
            moveTo(7f, 3f)
            lineTo(17f, 3f)
            lineTo(17f, 21f)
            lineTo(12f, 17f)
            lineTo(7f, 21f)
            close()
        }
    val EyeOff =
        icon("EyeOff") {
            moveTo(3f, 7f)
            lineTo(4.4f, 5.6f)
            lineTo(18.4f, 19.6f)
            lineTo(17f, 21f)
            lineTo(14.2f, 18.2f)
            curveTo(13.5f, 18.4f, 12.8f, 18.5f, 12f, 18.5f)
            curveTo(7f, 18.5f, 3.2f, 15.4f, 2f, 12f)
            curveTo(2.6f, 10.3f, 3.7f, 8.8f, 5.1f, 7.6f)
            close()
        }
}

@Composable
internal fun ThreadIconButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .touchTarget()
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(OrbinMetrics.ICON_DEFAULT.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

private fun icon(
    name: String,
    block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply { path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black), pathBuilder = block) }
        .build()

private fun androidx.compose.ui.graphics.vector.PathBuilder.chevron(left: Boolean) {
    if (left) {
        moveTo(15f, 5f)
        lineTo(8f, 12f)
        lineTo(15f, 19f)
        lineTo(13.2f, 19f)
        lineTo(6.2f, 12f)
        lineTo(13.2f, 5f)
        close()
    } else {
        moveTo(8f, 9f)
        lineTo(12f, 13f)
        lineTo(16f, 9f)
        lineTo(17.4f, 10.4f)
        lineTo(12f, 15.8f)
        lineTo(6.6f, 10.4f)
        close()
    }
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

private fun androidx.compose.ui.graphics.vector.PathBuilder.square(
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

private fun androidx.compose.ui.graphics.vector.PathBuilder.roundRect(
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
