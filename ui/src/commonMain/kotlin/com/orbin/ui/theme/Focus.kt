package com.orbin.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.orbin.ui.tokens.OrbinMetrics

/** Violet icon ring, 1.5 dp, on every theme. */
@Composable
fun Modifier.accentFocus(active: Boolean): Modifier {
    if (!active) return this
    val scheme = LocalScheme.current
    return border(BorderStroke(OrbinMetrics.FOCUS_RING.dp, scheme.accent.mark))
}
