@file:Suppress("MagicNumber")

package com.orbin.ui.chrome

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Original 24-grid icons drawn for this design system. They are not imported from an icon
 * library. [HomeEmpty] is the 28 dp glyph used inside [StateIcon].
 */
object OrbinIcons {
    val Back = icon("Back", autoMirror = true) { chevron(left = true) }

    /**
     * Open ring. The head is an open chevron: two 2 dp round-cap strokes, each 5 dp, at 90°,
     * sitting on the end of the arc. There is no filled wedge.
     */
    val Refresh =
        vector("Refresh") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(16.5f, 14.8f)
                arcTo(5.7f, 5.7f, 0f, true, true, 16f, 8f)
                moveTo(16f, 8f)
                lineTo(16f, 3f)
                moveTo(16f, 8f)
                lineTo(11f, 8f)
            }
        }

    val Overflow =
        icon("Overflow") {
            dot(12f, 5f)
            dot(12f, 12f)
            dot(12f, 19f)
        }

    val Layout =
        icon("Layout") {
            square(4f, 4f, 7f)
            square(13f, 4f, 7f)
            square(4f, 13f, 7f)
            square(13f, 13f, 7f)
        }

    val Sort =
        icon("Sort") {
            bar(4f, 6f, 16f)
            bar(4f, 11f, 12f)
            bar(4f, 16f, 8f)
        }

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

    val Clear =
        icon("Clear") {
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

    /**
     * Almond eye, pupil, and a slash. Each eye stroke stops 2 dp short of the slash so the
     * shapes stay separate. Stroke width 2 on the 24 grid is 1.33 at 16 dp.
     */
    val EyeOff =
        stroked("EyeOff") {
            stroke {
                moveTo(2f, 12f)
                curveTo(3.11f, 10.45f, 4.21f, 9.16f, 5.31f, 8.13f)
            }
            stroke {
                moveTo(8.57f, 5.83f)
                curveTo(13.04f, 3.68f, 17.52f, 5.73f, 22f, 12f)
            }
            stroke {
                moveTo(2f, 12f)
                curveTo(6.48f, 18.27f, 10.96f, 20.32f, 15.43f, 18.17f)
            }
            stroke {
                moveTo(18.69f, 15.87f)
                curveTo(19.79f, 14.84f, 20.89f, 13.55f, 22f, 12f)
            }
            stroke {
                moveTo(14.98f, 12.36f)
                curveTo(15.21f, 10.43f, 13.57f, 8.79f, 11.64f, 9.02f)
            }
            stroke {
                moveTo(9.02f, 11.64f)
                curveTo(8.79f, 13.57f, 10.43f, 15.21f, 12.36f, 14.98f)
            }
            stroke {
                moveTo(4f, 4f)
                lineTo(20f, 20f)
            }
        }

    val Home = icon("Home") { house() }

    val Boards = icon("Boards") { boards() }

    val Library =
        icon("Library") {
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

    val Settings =
        icon("Settings") {
            bar(4f, 7f, 16f)
            bar(4f, 12f, 16f)
            bar(4f, 17f, 16f)
            knob(8f, 7f)
            knob(15f, 12f)
            knob(11f, 17f)
        }

    val Collapse = icon("Collapse") { chevron(left = false) }

    /** Up chevron, the Collapse mark turned upward. */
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

    /**
     * The share tray: an open box with an arrow leaving through the top.
     * An arrow leaving the corner of a closed box is the external-link mark, not this one.
     */
    val Share =
        icon("Share") {
            moveTo(12f, 3f)
            lineTo(16.5f, 7.5f)
            lineTo(13.1f, 7.5f)
            lineTo(13.1f, 14f)
            lineTo(10.9f, 14f)
            lineTo(10.9f, 7.5f)
            lineTo(7.5f, 7.5f)
            close()
            moveTo(5f, 10f)
            lineTo(7f, 10f)
            lineTo(7f, 18.5f)
            lineTo(17f, 18.5f)
            lineTo(17f, 10f)
            lineTo(19f, 10f)
            lineTo(19f, 20.5f)
            lineTo(5f, 20.5f)
            close()
        }

    /**
     * Arrow leaving the corner of a closed box. This is open-in-browser and links.
     * [Share] is the open tray, not this mark.
     */
    val OpenExternal =
        icon("OpenExternal") {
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

    /** Framed picture: a sun and a mountain. The same mark as the Card row in the layout sheet. */
    val Image =
        icon("Image", evenOdd = true) {
            frame(3.5f, 4.5f, 17f, 15f, 1.8f)
            circle(9f, 9.5f, 1.6f)
            moveTo(7.4f, 17.6f)
            lineTo(15.5f, 10.5f)
            lineTo(18.6f, 15.4f)
            lineTo(18.6f, 17.6f)
            close()
        }

    /**
     * Outlined speech bubble with a tail at the bottom left. The stroke matches the Image frame,
     * so the mark stays open at 24 dp and at 16 dp.
     */
    val Chat =
        icon("Chat", evenOdd = true) {
            val stroke = 1.8f
            moveTo(5.3f, 3.5f)
            lineTo(18.7f, 3.5f)
            lineTo(20.5f, 5.3f)
            lineTo(20.5f, 13.7f)
            lineTo(18.7f, 15.5f)
            lineTo(10.2f, 15.5f)
            lineTo(6.2f, 20.2f)
            lineTo(7.2f, 15.5f)
            lineTo(5.3f, 15.5f)
            lineTo(3.5f, 13.7f)
            lineTo(3.5f, 5.3f)
            close()
            moveTo(3.5f + stroke, 3.5f + stroke)
            lineTo(3.5f + stroke, 15.5f - stroke)
            lineTo(20.5f - stroke, 15.5f - stroke)
            lineTo(20.5f - stroke, 3.5f + stroke)
            close()
        }

    /**
     * Outlined cloud and a diagonal slash. Both strokes are 2 dp, and the outline stops 2 dp
     * short of the slash where they would meet.
     */
    val NoConnection =
        vector("NoConnection") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Butt,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.25f, 16.81f)
                lineTo(11.09f, 16.91f)
                lineTo(11.93f, 16.96f)
                lineTo(12.77f, 16.95f)
                lineTo(13.61f, 16.89f)
                lineTo(14.44f, 16.75f)
                lineTo(15.25f, 16.51f)
                lineTo(16.03f, 16.18f)
                lineTo(16.77f, 15.79f)
                lineTo(17.49f, 15.34f)
                lineTo(18.17f, 14.85f)
                lineTo(18.82f, 14.32f)
                lineTo(19.38f, 13.69f)
                lineTo(19.59f, 12.90f)
                lineTo(19.23f, 12.14f)
                lineTo(18.69f, 11.50f)
                lineTo(18.09f, 10.91f)
                lineTo(17.32f, 10.60f)
                lineTo(16.60f, 10.21f)
                moveTo(14.31f, 7.86f)
                lineTo(13.68f, 8.39f)
                lineTo(13.14f, 7.84f)
                lineTo(12.73f, 7.12f)
                lineTo(12.06f, 6.62f)
                lineTo(11.33f, 6.21f)
                lineTo(10.52f, 6.00f)
                lineTo(9.73f, 6.22f)
                lineTo(9.03f, 6.69f)
                lineTo(8.46f, 7.29f)
                lineTo(8.46f, 8.09f)
                lineTo(8.80f, 8.86f)
                lineTo(8.38f, 9.40f)
                lineTo(7.54f, 9.46f)
                lineTo(6.76f, 9.73f)
                lineTo(6.05f, 10.17f)
                lineTo(5.42f, 10.72f)
                lineTo(4.97f, 11.43f)
                lineTo(4.71f, 12.22f)
                lineTo(4.60f, 13.05f)
                lineTo(4.76f, 13.86f)
                lineTo(5.20f, 14.57f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(3.07f, 21.34f)
                lineTo(1.73f, 19.86f)
                lineTo(20.93f, 2.66f)
                lineTo(22.27f, 4.14f)
                close()
            }
        }

    val Check =
        icon("Check") {
            moveTo(5f, 12.5f)
            lineTo(7f, 10.5f)
            lineTo(10f, 13.5f)
            lineTo(17f, 6.5f)
            lineTo(19f, 8.5f)
            lineTo(10f, 17.5f)
            close()
        }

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

    /** Shown at 28 dp inside the empty-home [StateIcon]. */
    val HomeEmpty =
        icon("HomeEmpty", size = 28.dp) { house() }
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.boards() {
    roundRect(4f, 4f, 16f, 6f)
    roundRect(4f, 12f, 16f, 6f)
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.house() {
    moveTo(4f, 11f)
    lineTo(12f, 4f)
    lineTo(20f, 11f)
    lineTo(20f, 20f)
    lineTo(14f, 20f)
    lineTo(14f, 14f)
    lineTo(10f, 14f)
    lineTo(10f, 20f)
    lineTo(4f, 20f)
    close()
}

private fun vector(
    name: String,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    block: ImageVector.Builder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = size,
            defaultHeight = size,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block)
        .build()

private fun icon(
    name: String,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    evenOdd: Boolean = false,
    autoMirror: Boolean = false,
    block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = size,
            defaultHeight = size,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                pathBuilder = block,
            )
        }.build()

private fun stroked(
    name: String,
    block: ImageVector.Builder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block)
        .build()

private fun ImageVector.Builder.stroke(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        pathBuilder = block,
    )
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.frame(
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

private fun androidx.compose.ui.graphics.vector.PathBuilder.circle(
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

private fun androidx.compose.ui.graphics.vector.PathBuilder.knob(
    cx: Float,
    cy: Float,
) {
    moveTo(cx, cy - 2.2f)
    curveTo(cx + 1.2f, cy - 2.2f, cx + 2.2f, cy - 1.2f, cx + 2.2f, cy)
    curveTo(cx + 2.2f, cy + 1.2f, cx + 1.2f, cy + 2.2f, cx, cy + 2.2f)
    curveTo(cx - 1.2f, cy + 2.2f, cx - 2.2f, cy + 1.2f, cx - 2.2f, cy)
    curveTo(cx - 2.2f, cy - 1.2f, cx - 1.2f, cy - 2.2f, cx, cy - 2.2f)
    close()
}
