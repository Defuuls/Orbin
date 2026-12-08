package com.orbin.media.video

import com.orbin.ui.tokens.OrbinMotion

/** Reader-visible copy. Timeouts and the handoff grace are named so tests can pin them. */
@Suppress("MayBeConst")
internal object PlaybackBudgets {
    const val COULDNT_PLAY = "Couldn't play"
    const val VIDEO_UNAVAILABLE = "Video unavailable"
    const val RATE_LIMITED = "Video rate limited. Try again later."

    /**
     * Display only. The swipe budget: a loading indicator may appear once opening has lasted
     * this long. It does not fail playback.
     */
    val loadingIndicatorDelay = 300L

    /** Couldn't play, measured from entering Opening and kept running through Buffering. */
    val firstFrameTimeout = 3_000L

    /** Couldn't play after the first frame, measured from the last byte. */
    val stallTimeout = 5_000L

    const val POOL_CEILING = 4

    /**
     * A silent surface contributes only its on-screen fraction, and the spec bounds that
     * fraction to 0..1. Heard interest is stored strictly above this ceiling.
     */
    const val SILENT_FRACTION_CEILING = 1f

    /**
     * The handoff grace is at least the viewer open token.
     * Reduced motion shortens the crossfade, not this grace.
     */
    fun handoffGraceMs(): Long = OrbinMotion.viewerOpen.toLong()
}

/**
 * Silent rank is the on-screen fraction, at most [PlaybackBudgets.SILENT_FRACTION_CEILING].
 * Heard rank sits a full fraction-span above that ceiling, so every heard request outranks
 * every silent one. A larger fraction inside one class is not a higher class.
 */
internal fun interestRank(
    audible: Boolean,
    shownFraction: Float,
): Float {
    val fraction = shownFraction.coerceIn(0f, PlaybackBudgets.SILENT_FRACTION_CEILING)
    val ceiling = PlaybackBudgets.SILENT_FRACTION_CEILING
    return if (audible) ceiling + ceiling + fraction else fraction
}

/** Heard interest is strictly above every silent fraction. */
internal fun priorityMayBeHeard(priority: Float): Boolean = priority > PlaybackBudgets.SILENT_FRACTION_CEILING
