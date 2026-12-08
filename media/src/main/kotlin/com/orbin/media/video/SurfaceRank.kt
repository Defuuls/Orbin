package com.orbin.media.video

/** How much a surface wants the one player it can be given. */
internal data class SurfaceRank(
    val audible: Boolean,
    val fraction: Float,
) {
    val priority: Float
        get() = if (audible) PlaybackBudgets.AUDIBLE_RANK else fraction.coerceIn(0f, 1f)

    companion object {
        fun fromPriority(priority: Float): SurfaceRank =
            if (priority > 1f) {
                SurfaceRank(audible = true, fraction = 1f)
            } else {
                SurfaceRank(audible = false, fraction = priority.coerceIn(0f, 1f))
            }
    }
}

/**
 * Whether [request] may take a player [holder] still has.
 * Silent comparison is multiplicative: request fraction >= [PlaybackBudgets.SILENT_TAKEOVER_RATIO] x holder.
 */
internal fun canDisplace(
    request: SurfaceRank,
    holder: SurfaceRank,
    holderWanted: Boolean,
): Boolean {
    val audibleBeatsSilent = request.audible && !holder.audible
    val silentLosesToAudible = !request.audible && holder.audible
    val bothAudible = request.audible && holder.audible
    val visibleBeatsEmpty = holder.fraction <= 0f && request.fraction > 0f
    val ratioMet = request.fraction >= PlaybackBudgets.SILENT_TAKEOVER_RATIO * holder.fraction
    val tied = request.fraction == holder.fraction
    val silentWins = visibleBeatsEmpty || ratioMet || tied
    return when {
        !holderWanted || audibleBeatsSilent || bothAudible -> true
        silentLosesToAudible -> false
        else -> silentWins
    }
}
