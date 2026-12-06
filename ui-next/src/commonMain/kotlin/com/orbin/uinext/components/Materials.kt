package com.orbin.uinext.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape

/**
 * Elevated flat matte surface — one tonal step above [next.raised].
 *
 * Used for bottom sheets, modal containers, and navigation bars. Still fully opaque;
 * the tonal lift comes from [next.elevated] (M3 surfaceContainer) rather than from blur.
 */
@Composable
fun Modifier.nextElevatedSurface(shape: Shape): Modifier =
    this
        .clip(shape)
        .background(next.elevated)
