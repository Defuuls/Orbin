package com.orbin.presentation.flags

/**
 * Per-destination switch for the shared screens. Each flag stays off until that screen is released,
 * so the existing screen keeps drawing. Do not turn a flag on in the screen's own pull request.
 *
 * Feed moves to ScreenFlags.FEED once that type from #1104 is on main. Until then [FEED] is the switch.
 */
object DestinationFlags {
    const val FEED: Boolean = false
}
