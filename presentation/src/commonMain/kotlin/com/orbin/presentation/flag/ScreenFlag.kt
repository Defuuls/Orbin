package com.orbin.presentation.flag

/**
 * One switch per destination. Off keeps the screen the apps already ship.
 * Phase 4 removes this. Do not turn a destination on in this object.
 */
enum class AppScreen {
    FEED,
    THREAD,
    MEDIA,
    IMMERSIVE,
    BOARDS,
    SEARCH,
    LIBRARY,
    SETTINGS,
    FIRST_RUN,
}

object ScreenFlag {
    /** Empty until a later phase turns a destination on. Phase 4 deletes this object. */
    private val enabledScreens: Set<AppScreen> = emptySet()

    fun enabled(screen: AppScreen): Boolean = screen in enabledScreens
}
