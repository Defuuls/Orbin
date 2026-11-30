package com.orbin.feature.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.orbin.core.model.SwipeToReturnSensitivity
import kotlin.math.roundToInt

private const val SWIPE_EDGE_DP = 32
private const val DIM_MAX_ALPHA = 0.45f

/**
 * Lets the reader swipe a thread from the left edge to go back. Sensitivity is the
 * fraction of the screen the finger has to cover; [dim] darkens the thread as it moves.
 */
@Composable
internal fun SwipeToReturnHost(
    enabled: Boolean,
    dim: Boolean,
    sensitivity: SwipeToReturnSensitivity,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled || onBack == null) {
        Box(modifier) { content() }
        return
    }
    val density = LocalDensity.current
    val edgePx = with(density) { SWIPE_EDGE_DP.dp.toPx() }
    var offsetPx by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(sensitivity, onBack) {
                widthPx = size.width.toFloat()
                var dragging = false
                detectHorizontalDragGestures(
                    onDragStart = { start -> dragging = start.x <= edgePx },
                    onHorizontalDrag = { change, amount ->
                        if (!dragging) return@detectHorizontalDragGestures
                        change.consume()
                        offsetPx = (offsetPx + amount).coerceAtLeast(0f)
                    },
                    onDragCancel = {
                        dragging = false
                        offsetPx = 0f
                    },
                    onDragEnd = {
                        val threshold = widthPx * sensitivity.thresholdFraction
                        if (offsetPx >= threshold) onBack()
                        dragging = false
                        offsetPx = 0f
                    },
                )
            },
    ) {
        Box(Modifier.fillMaxSize().offset { IntOffset(offsetPx.roundToInt(), 0) }) {
            content()
        }
        if (dim && offsetPx > 0f && widthPx > 0f) {
            val alpha = (offsetPx / widthPx * DIM_MAX_ALPHA).coerceIn(0f, DIM_MAX_ALPHA)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = alpha)))
        }
    }
}
