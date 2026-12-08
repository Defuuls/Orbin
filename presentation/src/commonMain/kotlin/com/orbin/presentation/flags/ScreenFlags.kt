package com.orbin.presentation.flags

/**
 * Per-destination switch for the shared screens. Each value stays off until that screen is
 * signed off, so the apps keep drawing the previous screen.
 */
object ScreenFlags {
    const val BOARDS: Boolean = false
    const val CATALOG: Boolean = false
}
