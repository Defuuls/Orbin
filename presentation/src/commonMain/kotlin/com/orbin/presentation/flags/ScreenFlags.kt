package com.orbin.presentation.flags

/**
 * The only redesign flag type. One switch per Phase 2 screen, all off until that screen is
 * released, so the existing screen stays what readers see.
 */
object ScreenFlags {
    const val FEED = false
    const val THREAD = false
    const val MEDIA_VIEWER = false
    const val IMMERSIVE = false
    const val BOARDS = false
    const val CATALOG = false
    const val SEARCH = false
    const val LIBRARY = false
    const val SETTINGS = false
    const val ONBOARDING = false
}
