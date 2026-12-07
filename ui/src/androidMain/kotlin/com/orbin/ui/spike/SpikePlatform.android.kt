package com.orbin.ui.spike

import android.os.Debug
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

private const val FALLBACK_HZ = 60f
private const val BYTES_PER_KIB = 1024L

@Composable
internal actual fun rememberRefreshHz(): Float {
    val view = LocalView.current
    return remember(view) { view.display?.refreshRate ?: FALLBACK_HZ }
}

/** Proportional set size: what Android's own memory tools report for the app. */
internal actual fun currentMemoryBytes(): Long = Debug.getPss() * BYTES_PER_KIB
