package com.orbin.playback.android

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import com.orbin.playback.EngineReport
import com.orbin.playback.RetryAfter

/**
 * Turns what one ExoPlayer says into the core's [EngineReport]s. Pure: it holds only what it has
 * already said, so repeats are not reported twice. One per player; a new player gets a new one.
 */
@OptIn(UnstableApi::class)
internal class EngineReports {
    private var lastState = Player.STATE_IDLE
    private var firstFrameSent = false
    private var durationSent: Long? = null

    /**
     * The player moved to [state]. [hasVideo] says whether the selected tracks include video: a clip
     * with no video track never renders a frame, so being ready to play is its "first frame".
     */
    fun playbackState(
        state: Int,
        hasVideo: Boolean,
    ): List<EngineReport> {
        val previous = lastState
        lastState = state
        return when (state) {
            Player.STATE_BUFFERING ->
                if (previous ==
                    Player.STATE_BUFFERING
                ) {
                    emptyList()
                } else {
                    listOf(EngineReport.WaitingOnData)
                }
            Player.STATE_READY ->
                buildList {
                    if (previous == Player.STATE_BUFFERING) add(EngineReport.BytesResumed)
                    if (!hasVideo) addAll(firstFrame())
                }
            Player.STATE_ENDED -> if (previous == Player.STATE_ENDED) emptyList() else listOf(EngineReport.MediaEnded)
            else -> emptyList()
        }
    }

    /** The first rendered frame of this player. Later ones (after a seek or a new surface) are not news. */
    fun firstFrame(): List<EngineReport> {
        if (firstFrameSent) return emptyList()
        firstFrameSent = true
        return listOf(EngineReport.FirstFrame)
    }

    /** The clip's length, once known and whenever it changes. */
    fun duration(ms: Long): List<EngineReport> {
        if (ms == C.TIME_UNSET || ms < 0 || ms == durationSent) return emptyList()
        durationSent = ms
        return listOf(EngineReport.Duration(ms))
    }

    /**
     * After the core asks to play: an engine that still has no data says so again, so the core
     * knows it is waiting rather than playing (the [EngineReport] contract).
     */
    fun afterPlay(): List<EngineReport> =
        if (lastState ==
            Player.STATE_BUFFERING
        ) {
            listOf(EngineReport.WaitingOnData)
        } else {
            emptyList()
        }

    companion object {
        /**
         * A player error as the reader sees it. An HTTP 429 anywhere in the cause chain is a rate
         * limit, with the server's `Retry-After` when it sent one. Everything else, including a
         * loopback 502, 404 or 416, is Video unavailable.
         */
        fun error(
            error: Throwable,
            nowEpochMs: Long,
        ): EngineReport {
            val http =
                generateSequence(error) {
                    it.cause
                }.take(MAX_CAUSES).filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
            if (http?.responseCode != HTTP_TOO_MANY_REQUESTS) return EngineReport.PlayerError
            return EngineReport.RateLimited(RetryAfter.parseMs(retryAfterHeader(http.headerFields), nowEpochMs))
        }

        /** The first `Retry-After` value; header names are matched without case, and the status line's null key is skipped. */
        private fun retryAfterHeader(headers: Map<out String?, List<String>>): String? =
            headers.entries
                .firstOrNull { (name, _) ->
                    name.equals(RETRY_AFTER, ignoreCase = true)
                }?.value
                ?.firstOrNull()

        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val RETRY_AFTER = "Retry-After"

        /** A cause chain longer than this is a cycle or nonsense; stop looking. */
        private const val MAX_CAUSES = 16
    }
}
