package com.orbin.ui.immersive

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.sqrt

/**
 * Two-finger pinch reports a zoom factor. One finger is left alone so the pager can swipe.
 */
internal fun Modifier.immersivePinch(
    enabled: Boolean,
    onZoom: (Float) -> Unit,
): Modifier {
    if (!enabled) return this
    return pointerInput(onZoom) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var previous = 0f
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val distance = span(pressed[0].position, pressed[1].position)
                    if (previous > 0f && distance > 0f) onZoom(distance / previous)
                    previous = distance
                    pressed.forEach { it.consume() }
                } else {
                    previous = 0f
                }
                if (event.changes.none { it.pressed }) break
            }
        }
    }
}

private fun span(
    start: Offset,
    end: Offset,
): Float {
    val dx = start.x - end.x
    val dy = start.y - end.y
    return sqrt(dx * dx + dy * dy)
}
