package com.orbin.feature.thread

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
 * Lets the reader swipe a thread from the left edge to go back, or swipe horizontally across
 * the screen to transition to the previous or next thread. Sensitivity is the fraction of the
 * screen the finger has to cover; [dim] darkens the thread as it moves.
 */
@Composable
internal fun SwipeToReturnHost(
    enabled: Boolean,
    dim: Boolean,
    sensitivity: SwipeToReturnSensitivity,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onPrevThread: (() -> Unit)? = null,
    onNextThread: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val canSwipeBack = enabled && onBack != null
    val hasThreadNavigation = onPrevThread != null || onNextThread != null
    if (!canSwipeBack && !hasThreadNavigation) {
        Box(modifier) { content() }
        return
    }
    val density = LocalDensity.current
    val edgePx = with(density) { SWIPE_EDGE_DP.dp.toPx() }
    var offsetPx by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnPrevThread by rememberUpdatedState(onPrevThread)
    val currentOnNextThread by rememberUpdatedState(onNextThread)
    Box(
        modifier
            .fillMaxSize()
            .pointerInput(enabled, sensitivity) {
                offsetPx = 0f
                widthPx = size.width.toFloat()
                var isEdgeDrag = false
                var isThreadDrag = false
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        if (enabled && currentOnBack != null && start.x <= edgePx) {
                            isEdgeDrag = true
                        } else if (currentOnPrevThread != null || currentOnNextThread != null) {
                            isThreadDrag = true
                        }
                    },
                    onHorizontalDrag = { change, amount ->
                        if (isEdgeDrag) {
                            change.consume()
                            offsetPx = (offsetPx + amount).coerceAtLeast(0f)
                        } else if (isThreadDrag) {
                            change.consume()
                            offsetPx += amount
                        }
                    },
                    onDragCancel = {
                        isEdgeDrag = false
                        isThreadDrag = false
                        offsetPx = 0f
                    },
                    onDragEnd = {
                        val threshold = widthPx * sensitivity.thresholdFraction
                        if (isEdgeDrag) {
                            if (offsetPx >= threshold) currentOnBack?.invoke()
                        } else if (isThreadDrag) {
                            if (offsetPx <= -threshold) {
                                currentOnNextThread?.invoke()
                            } else if (offsetPx >= threshold) {
                                currentOnPrevThread?.invoke()
                            }
                        }
                        isEdgeDrag = false
                        isThreadDrag = false
                        offsetPx = 0f
                    },
                )
            },
    ) {
        Box(Modifier.fillMaxSize().offset { IntOffset(offsetPx.roundToInt(), 0) }) {
            content()
        }
        if (dim) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    if (offsetPx > 0f && widthPx > 0f) {
                        val alpha = (offsetPx / widthPx * DIM_MAX_ALPHA).coerceIn(0f, DIM_MAX_ALPHA)
                        drawRect(Color.Black, alpha = alpha)
                    }
                },
            )
        }
    }
}
