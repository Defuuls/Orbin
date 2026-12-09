package com.orbin.ui.keyboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics

/**
 * True when [keyboardFocusRing] is drawing. Tests read this. It is not a colour.
 */
val KeyboardRingKey = SemanticsPropertyKey<Boolean>("KeyboardRing")

var SemanticsPropertyReceiver.keyboardRing by KeyboardRingKey

/**
 * Violet focus ring in [OrbinMetrics.FOCUS_RING], drawn outside the element the way the grid
 * selection outline is: [drawBehind] does not grow the slot. The ring is painted only while the
 * keyboard is the input mode. A pointer or a touch clears that mode, and the gutter keeps the
 * stroke inside the screen edge.
 */
@Composable
fun Modifier.keyboardFocusRing(selected: Boolean): Modifier {
    val shared = LocalKeyboardMode.current
    var localKey by remember { mutableStateOf(false) }
    val show = selected && (localKey || shared.keyboard)
    val mark = LocalScheme.current.accent.mark
    val gutter = if (show) Modifier.padding(OrbinMetrics.TIGHT.dp) else Modifier
    return this
        .then(gutter)
        .pointerInput(shared) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                localKey = false
                shared.touch()
            }
        }.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) localKey = true
            false
        }.semantics { keyboardRing = show }
        .drawBehind {
            if (!show) return@drawBehind
            val outside = OrbinMetrics.EDGE.dp.toPx()
            val stroke = OrbinMetrics.FOCUS_RING.dp.toPx()
            val center = outside - stroke / 2f
            val corner = outside + center
            drawRoundRect(
                color = mark,
                topLeft = Offset(-center, -center),
                size = Size(size.width + center * 2f, size.height + center * 2f),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = stroke),
            )
        }
}
