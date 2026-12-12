package com.orbin.presentation.flags

/**
 * The only redesign flag type. One switch per Phase 2 screen. A screen stays on its existing
 * UI until its flag is turned on here. [SETTINGS] is on: that screen is the redesigned one, and
 * the whole app paints Violet. [LIBRARY] is on: Library is the redesigned screen.
 * [ONBOARDING] is on: a new install opens the redesigned first run.
 * [SEARCH] is on: Search is the redesigned screen. [BOARDS] is on: Boards is the redesigned
 * screen. [CATALOG] is on: the catalog is the redesigned screen. [MEDIA_VIEWER] is on: the
 * media viewer is the redesigned screen. [IMMERSIVE] is on: the immersive card scroll is
 * available from the feed. [FEED] is on: the Home feed is the redesigned screen. Only [THREAD]
 * stays off.
 */
object ScreenFlags {
    const val FEED = true
    const val THREAD = false
    const val MEDIA_VIEWER = true
    const val IMMERSIVE = true
    const val BOARDS = true
    const val CATALOG = true
    const val SEARCH = true
    const val LIBRARY = true
    const val SETTINGS = true
    const val ONBOARDING = true
}
