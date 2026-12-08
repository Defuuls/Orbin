package com.orbin.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.accentGradient

/** Gradient ring for focus. AMOLED keeps a thinner edge and does not add a second halo. */
@Composable
fun Modifier.accentFocus(active: Boolean): Modifier {
    if (!active) return this
    val scheme = LocalScheme.current
    val width = if (scheme.amoled) OrbinMetrics.FOCUS_EDGE.dp else OrbinMetrics.FOCUS_RING.dp
    return border(BorderStroke(width, accentGradient(scheme)))
}
