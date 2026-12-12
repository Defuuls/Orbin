package com.orbin.presentation.flags

/**
 * The only redesign flag type. One switch per Phase 2 screen. All ten redesigned screens are now
 * on (`FEED`, `THREAD`, `MEDIA_VIEWER`, `IMMERSIVE`, `BOARDS`, `CATALOG`, `SEARCH`, `LIBRARY`,
 * `SETTINGS`, and `ONBOARDING`). The previous screens stay in the app as fallback until Phase 4
 * deletes them after hardware verification.
 */
object ScreenFlags {
    const val FEED = true
    const val THREAD = true
    const val MEDIA_VIEWER = true
    const val IMMERSIVE = true
    const val BOARDS = true
    const val CATALOG = true
    const val SEARCH = true
    const val LIBRARY = true
    const val SETTINGS = true
    const val ONBOARDING = true
}
