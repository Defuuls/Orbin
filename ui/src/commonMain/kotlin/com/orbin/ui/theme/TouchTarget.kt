package com.orbin.ui.theme

import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.orbin.ui.tokens.OrbinMetrics

internal expect val platformTouchTarget: Int

/** Icons may draw smaller. The control that holds them still meets the platform minimum. */
@Composable
fun Modifier.touchTarget(): Modifier {
    val min = platformTouchTarget.dp
    return sizeIn(minWidth = min, minHeight = min)
}

internal fun touchTargetForPlatform(): Int = platformTouchTarget

internal object TouchTargets {
    val android = OrbinMetrics.TOUCH_ANDROID
    val ios = OrbinMetrics.TOUCH_IOS
}
