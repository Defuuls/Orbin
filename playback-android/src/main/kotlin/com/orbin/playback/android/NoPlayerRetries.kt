package com.orbin.playback.android

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * The player itself never retries a failed load. Media3's default retries most load errors with a
 * growing delay, which would break three rules in the spec: nothing reloads itself; a 429 must
 * reach the reader as a countdown, not after hidden retries that also hammer the CDN; and the
 * reader sees the failure by the end of the first-frame or stall clock. Retries belong to the
 * loopback server (at most four, within about 15 s) and to the core's visible 429 countdown.
 */
@OptIn(UnstableApi::class)
internal object NoPlayerRetries : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long = C.TIME_UNSET
}
