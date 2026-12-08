package com.orbin.presentation.flags

/**
 * Per-destination switch for the new screens. Each stays off until that screen is released, so the
 * existing screen remains what readers see.
 */
object ScreenFlags {
    /**
     * Library (Watched, Saved, History, Downloads). Off: the current screens stay.
     * Do not flip this in the screen PR.
     */
    const val LIBRARY: Boolean = false
}
