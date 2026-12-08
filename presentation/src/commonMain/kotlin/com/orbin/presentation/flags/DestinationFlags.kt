package com.orbin.presentation.flags

/**
 * Per-destination switch for the shared screens. Each flag stays off until that screen is released,
 * so the existing screen keeps drawing. Do not turn a flag on in the screen's own pull request.
 */
object DestinationFlags {
    const val FEED: Boolean = false
}
