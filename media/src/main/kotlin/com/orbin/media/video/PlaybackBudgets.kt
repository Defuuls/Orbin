package com.orbin.media.video

import com.orbin.ui.tokens.OrbinMotion

/** Reader-visible copy. Timeouts and the handoff grace are named so tests can pin them. */
internal object PlaybackBudgets {
    const val COULDNT_PLAY = "Couldn't play"
    const val VIDEO_UNAVAILABLE = "Video unavailable"
    const val RATE_LIMITED = "Video rate limited. Try again later."

    /** Derived from the 300 ms swipe-to-first-frame budget. Not a ten-second watchdog. */
    const val FIRST_FRAME_TIMEOUT_MS = 300L

    /** Stall after the first frame. QA sets the production value; tests drive a clock. */
    const val STALL_TIMEOUT_MS = 2_000L

    /** A wanted player is taken only when the new request is clearly more important. */
    const val CLEAR_IMPORTANCE_MARGIN = 0.25f

    const val POOL_CEILING = 4

    /** Audible interest outranks any silent fraction. */
    const val AUDIBLE_RANK = 2f

    /**
     * The handoff grace is at least the viewer open token.
     * Reduced motion shortens the crossfade, not this grace.
     */
    fun handoffGraceMs(): Long = OrbinMotion.viewerOpen.toLong()
}

internal fun interestRank(
    audible: Boolean,
    shownFraction: Float,
): Float {
    val fraction = shownFraction.coerceIn(0f, 1f)
    return if (audible) PlaybackBudgets.AUDIBLE_RANK + fraction else fraction
}
