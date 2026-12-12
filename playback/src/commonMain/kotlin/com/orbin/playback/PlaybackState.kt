package com.orbin.playback

/** Where one shared playback is, as the specification's state diagram names it. */
enum class Phase {
    Idle,

    /** Interested, but the pool refused a player. Not a failure; the still image stays. */
    Waiting,

    /** Granted a player, opening the source. The first-frame clock runs from here. */
    Opening,
    Buffering,
    Playing,
    Paused,
    Ended,

    /** The decoder was released (end of the grace, or eviction). The playhead is remembered. */
    Suspended,

    /** No first frame in time, or a stall after it. Only Retry leaves. */
    CouldntPlay,

    /** Any other player error, or a loopback 502, 404 or 416. Only Retry leaves. */
    Unavailable,

    /** The origin answered 429. Reloads itself at most three times behind a countdown. */
    RateLimited,
}

/** The message a reader sees, if any. */
enum class Failure {
    CouldntPlay,
    Unavailable,
    RateLimited,
}

/**
 * The state of one shared playback. Immutable; [PlaybackMachine.reduce] makes the next one.
 *
 * [firstFrameShown] is what callers observe: once shown it stays shown for the life of the
 * playback. [attemptHasFrame] is the current attempt's own first frame, which decides the clocks.
 */
data class PlaybackState(
    val phase: Phase = Phase.Idle,
    val firstFrameShown: Boolean = false,
    val attemptHasFrame: Boolean = false,
    val userPaused: Boolean = false,
    val playheadMs: Long = 0,
    /** Set while a scrub is in progress: whether playback was running when it began. */
    val scrubWasPlaying: Boolean? = null,
    val rateLimitReloads: Int = 0,
    /** The clip's length once the engine knows it. */
    val durationMs: Long? = null,
    /** Where the finger is during a scrub, clamped inside the clip. Null when not scrubbing. */
    val scrubTargetMs: Long? = null,
    /** True after [PlaybackSpec.loadingIndicatorDelay] of waiting on data. Display only, never a failure. */
    val loadingIndicator: Boolean = false,
    /** The countdown the reader sees while rate limited, or null when no automatic reload is scheduled. */
    val rateLimitWaitMs: Long? = null,
) {
    val failure: Failure?
        get() =
            when (phase) {
                Phase.CouldntPlay -> Failure.CouldntPlay
                Phase.Unavailable -> Failure.Unavailable
                Phase.RateLimited -> Failure.RateLimited
                else -> null
            }

    val isFailed: Boolean get() = failure != null

    /** The playhead may advance. */
    val isPlaying: Boolean get() = phase == Phase.Playing

    val isWaitingOnData: Boolean get() = phase == Phase.Opening || phase == Phase.Buffering

    val holdsPlayer: Boolean
        get() = phase in PLAYER_PHASES

    private companion object {
        val PLAYER_PHASES = setOf(Phase.Opening, Phase.Buffering, Phase.Playing, Phase.Paused, Phase.Ended)
    }
}
