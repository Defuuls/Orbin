package com.orbin.ui.icon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

enum class OrbinGlyph {
    Back,
    Refresh,
    Overflow,
    Previous,
    Collapse,
    Copy,
    Watch,
    Save,
    EyeOff,
    Share,
    Link,
    Image,
}

@Composable
fun GlyphButton(
    glyph: OrbinGlyph,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val color = LocalScheme.current.text
    Box(
        modifier
            .testTag(tag)
            .size(OrbinMetrics.ICON_BUTTON.dp)
            .touchTarget()
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
            ).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, color, Modifier.size(OrbinMetrics.ICON_DEFAULT.dp))
    }
}

@Composable
fun Glyph(
    glyph: OrbinGlyph,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) { drawGlyph(glyph, color) }
}

private fun DrawScope.drawGlyph(
    glyph: OrbinGlyph,
    color: Color,
) {
    val stroke = Stroke(width = size.minDimension * STROKE, cap = StrokeCap.Round)
    when (glyph) {
        OrbinGlyph.Back -> chevron(color, stroke, left = true)
        OrbinGlyph.Previous -> chevron(color, stroke, left = false, up = true)
        OrbinGlyph.Collapse -> chevron(color, stroke, left = false, up = false)
        OrbinGlyph.Refresh -> refresh(color, stroke)
        OrbinGlyph.Overflow -> dots(color)
        OrbinGlyph.Copy -> copy(color, stroke)
        OrbinGlyph.Watch -> eye(color, stroke, slashed = false)
        OrbinGlyph.EyeOff -> eye(color, stroke, slashed = true)
        OrbinGlyph.Save -> bookmark(color)
        OrbinGlyph.Share -> share(color, stroke)
        OrbinGlyph.Link -> link(color, stroke)
        OrbinGlyph.Image -> image(color, stroke)
    }
}

private fun DrawScope.chevron(
    color: Color,
    stroke: Stroke,
    left: Boolean,
    up: Boolean = false,
) {
    val mid = center
    val reach = size.minDimension * CHEVRON
    val points =
        when {
            up ->
                listOf(
                    Offset(mid.x - reach, mid.y + reach * HALF),
                    Offset(mid.x, mid.y - reach * HALF),
                    Offset(mid.x + reach, mid.y + reach * HALF),
                )
            left ->
                listOf(
                    Offset(mid.x + reach * HALF, mid.y - reach),
                    Offset(mid.x - reach * HALF, mid.y),
                    Offset(mid.x + reach * HALF, mid.y + reach),
                )
            else ->
                listOf(
                    Offset(mid.x - reach, mid.y - reach * HALF),
                    Offset(mid.x, mid.y + reach * HALF),
                    Offset(mid.x + reach, mid.y - reach * HALF),
                )
        }
    drawLine(color, points[0], points[1], stroke.width, StrokeCap.Round)
    drawLine(color, points[1], points[2], stroke.width, StrokeCap.Round)
}

private fun DrawScope.refresh(
    color: Color,
    stroke: Stroke,
) {
    drawArc(
        color = color,
        startAngle = START_ARC,
        sweepAngle = SWEEP,
        useCenter = false,
        style = stroke,
    )
    val tip = Offset(size.width * TIP_X, size.height * TIP_Y)
    drawLine(color, tip, Offset(tip.x - size.width * ARROW, tip.y), stroke.width, StrokeCap.Round)
    drawLine(color, tip, Offset(tip.x, tip.y + size.height * ARROW), stroke.width, StrokeCap.Round)
}

private fun DrawScope.dots(color: Color) {
    val radius = size.minDimension * DOT
    listOf(QUARTER, HALF, THREE).forEach { fraction ->
        drawCircle(color, radius, Offset(size.width * HALF, size.height * fraction))
    }
}

private fun DrawScope.copy(
    color: Color,
    stroke: Stroke,
) {
    val inset = size.minDimension * INSET
    drawRect(
        color,
        topLeft = Offset(inset, inset * COPY_OFFSET),
        size =
            androidx.compose.ui.geometry.Size(
                size.width - inset * COPY_SHRINK,
                size.height - inset * COPY_SHRINK,
            ),
        style = stroke,
    )
    drawRect(
        color,
        topLeft = Offset(inset * COPY_OFFSET, inset),
        size =
            androidx.compose.ui.geometry.Size(
                size.width - inset * COPY_SHRINK,
                size.height - inset * COPY_SHRINK,
            ),
        style = stroke,
    )
}

private fun DrawScope.eye(
    color: Color,
    stroke: Stroke,
    slashed: Boolean,
) {
    drawCircle(color, radius = size.minDimension * EYE, center = center, style = stroke)
    drawCircle(color, radius = size.minDimension * PUPIL, center = center)
    if (slashed) {
        drawLine(
            color,
            Offset(size.width * SLASH_START, size.height * SLASH_END),
            Offset(
                size.width * SLASH_END,
                size.height * SLASH_START,
            ),
            stroke.width,
            StrokeCap.Round,
        )
    }
}

private fun DrawScope.share(
    color: Color,
    stroke: Stroke,
) {
    val inset = size.minDimension * INSET
    drawLine(
        color,
        Offset(inset, size.height - inset),
        Offset(size.width - inset, inset),
        stroke.width,
        StrokeCap.Round,
    )
    drawLine(color, Offset(size.width * HALF, inset), Offset(size.width - inset, inset), stroke.width, StrokeCap.Round)
    drawLine(
        color,
        Offset(size.width - inset, inset),
        Offset(size.width - inset, size.height * HALF),
        stroke.width,
        StrokeCap.Round,
    )
}

private fun DrawScope.link(
    color: Color,
    stroke: Stroke,
) {
    val ring = size.minDimension * DOT * LINK_SCALE
    drawCircle(color, ring, Offset(size.width * QUARTER, size.height * THREE), style = stroke)
    drawCircle(color, ring, Offset(size.width * THREE, size.height * QUARTER), style = stroke)
    drawLine(
        color,
        Offset(size.width * QUARTER, size.height * THREE),
        Offset(size.width * THREE, size.height * QUARTER),
        stroke.width,
        StrokeCap.Round,
    )
}

private fun DrawScope.image(
    color: Color,
    stroke: Stroke,
) {
    val inset = size.minDimension * INSET
    drawRect(
        color,
        topLeft = Offset(inset, inset),
        size =
            androidx.compose.ui.geometry
                .Size(size.width - inset * LINK_SCALE, size.height - inset * LINK_SCALE),
        style = stroke,
    )
}

private fun DrawScope.bookmark(color: Color) {
    val path =
        Path().apply {
            moveTo(size.width * BOOK_LEFT, size.height * BOOK_TOP)
            lineTo(size.width * BOOK_RIGHT, size.height * BOOK_TOP)
            lineTo(size.width * BOOK_RIGHT, size.height * BOOK_BOTTOM)
            lineTo(size.width * HALF, size.height * BOOK_NOTCH)
            lineTo(size.width * BOOK_LEFT, size.height * BOOK_BOTTOM)
            close()
        }
    drawPath(path, color)
}

private const val STROKE = 0.12f
private const val CHEVRON = 0.28f
private const val HALF = 0.5f
private const val START_ARC = 40f
private const val SWEEP = 280f
private const val TIP_X = 0.72f
private const val TIP_Y = 0.22f
private const val ARROW = 0.16f
private const val DOT = 0.08f
private const val QUARTER = 0.28f
private const val THREE = 0.72f
private const val INSET = 0.18f
private const val COPY_OFFSET = 2
private const val COPY_SHRINK = 3
private const val LINK_SCALE = 2
private const val EYE = 0.28f
private const val PUPIL = 0.08f
private const val SLASH_START = 0.22f
private const val SLASH_END = 0.78f
private const val BOOK_LEFT = 0.28f
private const val BOOK_RIGHT = 0.72f
private const val BOOK_TOP = 0.16f
private const val BOOK_BOTTOM = 0.88f
private const val BOOK_NOTCH = 0.68f
