package com.orbin.playback.android.cache

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The spec's limits on the loopback server's own retries (Local serving, "What a loopback client
 * sees"). An origin that closes early or fails in a way that is not a rate limit is retried at most
 * four more times, with the total waiting bounded to about 15 s. A 429 is never retried here, and an
 * origin that never sends headers ends the download within about 10 s.
 */
object ServerRetries {
    const val MAX_RETRIES = 4

    /** The wait before each retry. Their sum, 13 s, stays inside the spec's "about 15 s". */
    val waits: List<Duration> = listOf(1.seconds, 2.seconds, 4.seconds, 6.seconds)

    /** Spec: "no more than about 15 s" of waiting in total. */
    val maxTotalWait: Duration = 15.seconds

    /** Spec: "If the origin never sends headers, the client receives 502 within about 10 s." */
    val headersTimeout: Duration = 10.seconds

    init {
        check(waits.size == MAX_RETRIES)
        check(waits.fold(Duration.ZERO, Duration::plus) <= maxTotalWait)
    }
}
