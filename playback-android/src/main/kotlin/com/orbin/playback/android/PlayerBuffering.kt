package com.orbin.playback.android

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/**
 * How much each player buffers. The spec's guidance: start once a short stretch is buffered, do not
 * hold a long stretch ahead, and resume after a rebuffer without waiting for the whole file. Media3's
 * defaults (about 50 s ahead, 2.5 s before starting) work against that and against the flat-memory
 * budget, so these are tighter. The PR7 device run (CH-17) decides the final values.
 */
@OptIn(UnstableApi::class)
object PlayerBuffering {
    /** Start playing once this much is buffered. */
    const val START_MS = 500

    /** After a rebuffer, resume once this much is buffered again. */
    const val RESUME_AFTER_REBUFFER_MS = 1_000

    /** Keep loading until at least this much is buffered (unless the byte cap is reached first). */
    const val MIN_AHEAD_MS = 5_000

    /** Never buffer more than this far ahead. */
    const val MAX_AHEAD_MS = 15_000

    /** Hard cap on one player's buffered media. It wins over [MIN_AHEAD_MS], so memory stays flat. */
    const val MAX_BYTES = 8 * 1024 * 1024

    /** A fresh load control for one player. Players do not share one. */
    fun loadControl(): LoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMsForStreaming(MIN_AHEAD_MS, MAX_AHEAD_MS, START_MS, RESUME_AFTER_REBUFFER_MS)
            .setBufferDurationsMsForLocalPlayback(MIN_AHEAD_MS, MAX_AHEAD_MS, START_MS, RESUME_AFTER_REBUFFER_MS)
            .setTargetBufferBytes(MAX_BYTES)
            .setPrioritizeTimeOverSizeThresholdsForStreaming(false)
            .setPrioritizeTimeOverSizeThresholdsForLocalPlayback(false)
            .build()
}
