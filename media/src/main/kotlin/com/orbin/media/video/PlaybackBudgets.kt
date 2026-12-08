package com.orbin.media.video

import com.orbin.ui.tokens.OrbinMotion

/**
 * Clocks and ceilings from the video playback specification.
 * Motion durations come from [OrbinMotion]; this file does not restate them.
 */
internal object PlaybackBudgets {
    const val LOADING_INDICATOR_DELAY_MS = 300L
    const val FIRST_FRAME_TIMEOUT_MS = 3_000L
    const val STALL_TIMEOUT_MS = 5_000L
    const val SILENT_TAKEOVER_RATIO = 2f
    const val POOL_CEILING = 4
    const val PLAYHEAD_POLL_MS = 200L
    const val NORMAL_SPEED = 1f
    const val AUDIBLE_RANK = 2f
    const val DEFAULT_CACHE_BYTES = 300L * 1024L * 1024L
    const val PREFIX_WARM_BYTES = 1024 * 1024
    const val BACKGROUND_DOWNLOADS = 2
    const val WAITING_PREFETCHES = 6
    const val HEADER_WAIT_MS = 10_000L
    const val RETRY_BUDGET_MS = 15_000L
    const val EXTRA_ORIGIN_RETRIES = 4
    const val IDLE_CONNECTION_MS = 5_000
    const val MAX_REQUEST_LINE_BYTES = 8 * 1024
    const val MAX_HEADER_LINES = 64
    const val MAX_CLIENTS = 16
    const val TOKEN_BYTES = 16
    const val LOOP_UNDER_MS = 30_000L

    /** Handoff grace. Reduced motion does not shorten it. */
    val handoffGraceMs: Long
        get() = OrbinMotion.viewerOpen.toLong()
}
