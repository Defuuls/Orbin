package com.orbin.media.image

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlin.math.abs
import kotlin.math.exp

/** Dragging this far (in px per unit of e) changes the zoom by a factor of e. */
internal const val ONE_FINGER_ZOOM_DRAG_PX = 240f

/** The zoom factor for a vertical drag of [dy] px during a one-finger zoom: down zooms in. */
internal fun oneFingerZoomFactor(dy: Float): Float = exp(dy / ONE_FINGER_ZOOM_DRAG_PX)

/**
 * Where to translate so [anchor] stays put when a layer that scales around [center] is zoomed by
 * [zoom], starting from [offset].
 */
internal fun zoomAroundOffset(
    offset: Offset,
    anchor: Offset,
    center: Offset,
    zoom: Float,
): Offset = (anchor - center) * (1f - zoom) + offset * zoom

/**
 * Taps, double taps and long presses, plus one-finger zoom: double tap and keep the finger down,
 * then drag down to zoom in and up to zoom out. A second tap released without dragging is an
 * ordinary double tap. Drags that start from a single press are left to the pager and the
 * pinch-and-pan handling, and cancel the tap.
 */
internal suspend fun PointerInputScope.detectTapsAndOneFingerZoom(
    onTap: (() -> Unit)?,
    onDoubleTap: (Offset) -> Unit,
    onLongPress: (() -> Unit)?,
    onZoom: (zoom: Float, anchor: Offset) -> Unit,
) = awaitEachGesture {
    awaitFirstDown()
    val firstUp =
        try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
        } catch (_: PointerEventTimeoutCancellationException) {
            if (onLongPress != null) {
                onLongPress()
                // The press that triggered it is spent: swallow it until the finger lifts.
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
            return@awaitEachGesture
        } ?: return@awaitEachGesture
    firstUp.consume()

    val second =
        withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
            ?: run {
                onTap?.invoke()
                return@awaitEachGesture
            }
    var zooming = false
    var lastY = second.position.y
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == second.id } ?: break
        if (!change.pressed) {
            change.consume()
            break
        }
        if (!zooming && abs(change.position.y - second.position.y) > viewConfiguration.touchSlop) {
            zooming = true
            lastY = change.position.y
        }
        if (zooming) {
            onZoom(oneFingerZoomFactor(change.position.y - lastY), second.position)
            lastY = change.position.y
            change.consume()
        }
    }
    if (!zooming) onDoubleTap(second.position)
}
