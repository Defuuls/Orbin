package com.orbin.ui.spike

import androidx.compose.runtime.Composable

/** The display's refresh rate in Hz, which sets the frame budget. */
@Composable
internal expect fun rememberRefreshHz(): Float

/** The app's memory footprint in bytes as the platform counts it; slow, so call it off the main thread. */
internal expect fun currentMemoryBytes(): Long
