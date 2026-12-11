package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics

/** Fills a hovered item with color.text at [OrbinMetrics.HOVER_ALPHA]. The fill is not a baked hex. */
@Composable
fun Modifier.hoverFill(hovered: Boolean): Modifier {
    if (!hovered) return this
    val fill = LocalScheme.current.text.copy(alpha = OrbinMetrics.HOVER_ALPHA)
    return background(fill)
}

/**
 * Start-edge selection bar. Drawing it does not change the item's measured size.
 * In a right-to-left layout the bar sits on the start edge, which is the right edge.
 */
fun Modifier.startSelectionBar(
    selected: Boolean,
    color: Color,
): Modifier {
    if (!selected) return this
    return drawWithContent {
        drawContent()
        val bar = OrbinMetrics.SIDEBAR_INDICATOR.dp.toPx()
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar else 0f
        drawRect(color = color, topLeft = Offset(x, 0f), size = Size(bar, size.height))
    }
}

/** Sighted label for an icon-only button. The control already speaks [label]. */
@Composable
fun IconTooltip(label: String) {
    Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, TOOLTIP_LIFT),
        onDismissRequest = {},
    ) {
        val scheme = LocalScheme.current
        BasicText(
            text = label,
            modifier =
                Modifier
                    .testTag(ChromeTags.TOOLTIP)
                    .background(scheme.text, RoundedCornerShape(OrbinMetrics.BADGE_RADIUS.dp))
                    .padding(horizontal = OrbinMetrics.TIGHT.dp, vertical = OrbinMetrics.EDGE.dp)
                    .clearAndSetSemantics {},
            style = LocalTextRoles.current.caption.copy(color = scheme.ground),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val TOOLTIP_LIFT = -12
