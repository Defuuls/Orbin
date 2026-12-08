package com.orbin.presentation.flags

/**
 * Per-destination switch for the shared screens. Each value stays off until that screen's
 * release, so the previous screen remains the one readers see.
 */
object ScreenFlags {
    const val THREAD = false
}

/** Whether the shared Thread screen is the one the hosts should show. */
fun threadScreenEnabled(): Boolean = ScreenFlags.THREAD
