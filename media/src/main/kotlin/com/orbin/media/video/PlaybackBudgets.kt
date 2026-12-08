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
     * From the takeover rule in the video playback spec (player pool): a silent request
     * takes a silent player a surface still wants only when its on-screen fraction is at
     * least this many times the holder's. Twice is wide enough that similarly visible
     * tiles do not flicker the decoder between them. Compare with multiplication
     * (`request >= holder * silentTakeoverRatio`); a holder at 0 yields to anything visible
     * and is not used as a divisor.
     */
    val silentTakeoverRatio = 2.0

    /**
     * The handoff grace is at least the viewer open token.
     * Reduced motion shortens the crossfade, not this grace.
     */
    fun handoffGraceMs(): Long = OrbinMotion.viewerOpen.toLong()
}

/**
 * Silent rank is the on-screen fraction, at most [PlaybackBudgets.SILENT_FRACTION_CEILING].
 * Heard rank sits a full fraction-span above that ceiling, so every heard request outranks
 * every silent one. Inside one class, takeover uses [PlaybackBudgets.silentTakeoverRatio].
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

/** On-screen fraction stored in [interestRank]. */
internal fun shownFractionOf(priority: Float): Float {
    val ceiling = PlaybackBudgets.SILENT_FRACTION_CEILING
    return if (priorityMayBeHeard(priority)) priority - ceiling - ceiling else priority
}

/**
 * Whether a silent request covers enough more of the screen than a silent holder.
 * A holder at 0 is taken by any visible request. The comparison multiplies, so 0 is never a divisor.
 */
internal fun silentFractionTakes(
    requestShown: Float,
    holderShown: Float,
): Boolean {
    if (holderShown <= 0f) return requestShown > 0f
    return requestShown >= holderShown * PlaybackBudgets.silentTakeoverRatio
}
