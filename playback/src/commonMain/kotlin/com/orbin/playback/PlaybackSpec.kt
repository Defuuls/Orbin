package com.orbin.playback

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Every number the playback specification fixes, in one place. Tests assert the literal values
 * from the specification rather than these names, so an accidental change here fails a test.
 */
object PlaybackSpec {
    /** No first frame this long after entering Opening shows Couldn't play. */
    val firstFrameTimeout: Duration = 3.seconds

    /** No new bytes this long after the first frame shows Couldn't play. */
    val stallTimeout: Duration = 5.seconds

    /** A loading indicator may appear after this long. Display only, never a failure. */
    val loadingIndicatorDelay: Duration = 300.milliseconds

    /** `OrbinMotion.viewerOpen`. The handoff grace is at least this long, with or without reduced motion. */
    val handoffGrace: Duration = 220.milliseconds

    /** A silent request takes a silent holder only at this multiple of the holder's shown fraction. */
    const val SILENT_TAKEOVER_RATIO = 2f

    /** The specification's hard ceiling on live players, active plus pooled. */
    const val MAX_PLAYERS = 4

    /** The ceiling that ships: the current video and the prepared next one (performance review). */
    const val PLAYERS = 2

    /** The in-memory warm for the next clip is a single prefix of at most this many bytes. */
    const val PREFIX_WARM_MAX_BYTES = 1L * 1024 * 1024

    /** A 429 reloads itself at most this many times, behind a visible countdown. */
    const val RATE_LIMIT_RELOADS = 3

    /** Each 429 wait is at least this long, and at least the server's Retry-After. */
    val rateLimitMinimumWait: Duration = 5.seconds

    /** Up to this much jitter is added to each 429 wait. */
    val rateLimitJitter: Duration = 3.seconds
}
