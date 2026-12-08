package com.orbin.media.video

internal fun interface ClockTask {
    fun cancel()
}

internal interface TaskClock {
    fun schedule(
        delayMs: Long,
        block: () -> Unit,
    ): ClockTask
}

/**
 * Observable playback rules for one source: interest, handoff, fail clocks, and scrubbing.
 * A visible failure message stays until [retry].
 */
@Suppress("TooManyFunctions")
internal class PlaybackMachine(
    initialMuted: Boolean,
    private val clock: TaskClock,
) {
    var muted: Boolean = initialMuted
    var speed: Float = PlaybackBudgets.NORMAL_SPEED
    var loop: Boolean = true
    var phase: PlaybackPhase = PlaybackPhase.Idle
    var message: String? = null
    var hasFirstFrame: Boolean = false
    var showLoading: Boolean = false
    var playing: Boolean = false
    var buffering: Boolean = false
    var positionMs: Long = 0L
    var durationMs: Long = 0L
    var scrubMs: Long? = null
    var rememberedMs: Long = 0L
    var inForeground: Boolean = true

    private val interests = linkedMapOf<Any, Interest>()
    private val seen = mutableSetOf<Any>()
    private var grace: ClockTask? = null
    private var firstFrameClock: ClockTask? = null
    private var stallClock: ClockTask? = null
    private var loadingClock: ClockTask? = null
    private var scrubWasPlaying: Boolean = false
    private var userPaused: Boolean = false

    val failed: Boolean
        get() = message != null

    val priority: Float
        get() = rank().priority

    val volume: Float
        get() = if (interests.values.any { it.audible }) FULL_VOLUME else SILENT_VOLUME

    val pipPermitted: Boolean
        get() = interests.values.any { it.audible } && inForeground && message == null

    fun rank(): SurfaceRank {
        val audible = interests.values.any { it.audible }
        val fraction = interests.values.maxOfOrNull { it.fraction } ?: 0f
        return SurfaceRank(audible, fraction)
    }

    fun want(
        owner: Any,
        audible: Boolean,
        fraction: Float,
        playerHeld: Boolean,
    ): Boolean {
        val firstSight = seen.add(owner)
        interests[owner] = Interest(audible, fraction.coerceIn(0f, 1f))
        grace?.cancel()
        grace = null
        if (firstSight) userPaused = false
        if (userPaused || message != null) {
            playing = false
            if (message == null) phase = PlaybackPhase.Paused
            return false
        }
        if (playerHeld && hasFirstFrame && phase != PlaybackPhase.Ended) {
            playing = inForeground
            phase = PlaybackPhase.Playing
            return true
        }
        playing = inForeground
        phase = PlaybackPhase.Opening
        return true
    }

    fun unwant(owner: Any) {
        interests.remove(owner)
        if (interests.isNotEmpty()) return
        grace?.cancel()
        grace = clock.schedule(PlaybackBudgets.handoffGraceMs) { suspendDecoder() }
    }

    fun grantPlayer() {
        if (message != null) return
        phase = PlaybackPhase.Opening
        armOpeningClocks()
    }

    fun poolRefused() {
        phase = PlaybackPhase.Waiting
        playing = false
        buffering = false
        cancelFailClocks()
    }

    fun evicted() {
        playing = false
        buffering = false
        rememberedMs = displayedPosition()
        cancelFailClocks()
        if (interests.isNotEmpty() && message == null) phase = PlaybackPhase.Waiting
    }

    fun onFirstFrame() {
        hasFirstFrame = true
        cancelOpeningClocks()
        showLoading = false
        if (message != null) return
        buffering = false
        phase = if (userPaused || !playing) PlaybackPhase.Paused else PlaybackPhase.Playing
        if (!userPaused && inForeground) playing = true
    }

    fun onBuffering(active: Boolean) {
        if (message != null) return
        buffering = active
        if (active &&
            (phase == PlaybackPhase.Opening || phase == PlaybackPhase.Playing)
        ) {
            phase = PlaybackPhase.Buffering
        }
        val bufferedFrame = !active && hasFirstFrame && phase == PlaybackPhase.Buffering
        if (bufferedFrame && !userPaused) {
            phase = PlaybackPhase.Playing
            playing = inForeground
            stallClock?.cancel()
        }
        if (active && hasFirstFrame) armStall()
        if (active) armLoading()
    }

    fun onUnavailable() {
        message = VIDEO_UNAVAILABLE
        phase = PlaybackPhase.Unavailable
        playing = false
        buffering = false
        cancelFailClocks()
    }

    fun onEnded() {
        if (loop || message != null) return
        phase = PlaybackPhase.Ended
        playing = false
        if (durationMs > 0L) positionMs = durationMs
    }

    fun retry() {
        message = null
        showLoading = false
        playing = !userPaused && inForeground
        buffering = false
        phase = PlaybackPhase.Opening
        armOpeningClocks()
    }

    fun showCouldntPlay() {
        message = COULDNT_PLAY
        phase = PlaybackPhase.CouldntPlay
        playing = false
        buffering = false
        cancelFailClocks()
    }

    fun toggle(): ToggleAction {
        if (playing) {
            userPaused = true
            playing = false
            phase = PlaybackPhase.Paused
            return ToggleAction.PAUSE
        }
        userPaused = false
        val restart = phase == PlaybackPhase.Ended
        if (restart) positionMs = 0L
        playing = true
        phase = PlaybackPhase.Playing
        return if (restart) ToggleAction.RESTART else ToggleAction.PLAY
    }

    fun startScrub() {
        scrubWasPlaying = playing && !userPaused
        playing = false
        scrubMs = displayedPosition()
    }

    fun scrubTo(targetMs: Long) {
        scrubMs = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else 0L
    }

    fun endScrub(): Long {
        val target = scrubMs ?: displayedPosition()
        scrubMs = null
        positionMs = target
        val resume = scrubWasPlaying && !userPaused
        playing = resume && inForeground
        phase = if (playing) PlaybackPhase.Playing else PlaybackPhase.Paused
        return target
    }

    fun tick(
        position: Long,
        duration: Long,
    ) {
        if (duration > 0L) durationMs = duration
        if (scrubMs == null && playing) positionMs = position.coerceAtLeast(0L)
    }

    fun setForeground(active: Boolean) {
        val keepViewer = !active && pipPermitted
        inForeground = active
        if (!active && !keepViewer) {
            playing = false
            return
        }
        val canResume = active && !userPaused && message == null && hasFirstFrame
        if (canResume && interests.isNotEmpty()) {
            playing = true
            phase = PlaybackPhase.Playing
        }
    }

    fun discard() {
        grace?.cancel()
        cancelFailClocks()
        interests.clear()
        playing = false
        buffering = false
    }

    private fun suspendDecoder() {
        if (interests.isNotEmpty()) return
        rememberedMs = displayedPosition()
        phase = PlaybackPhase.Suspended
        playing = false
        buffering = false
        showLoading = false
        cancelFailClocks()
    }

    private fun displayedPosition(): Long = scrubMs ?: positionMs

    private fun armOpeningClocks() {
        cancelFailClocks()
        if (hasFirstFrame) return
        firstFrameClock =
            clock.schedule(PlaybackBudgets.FIRST_FRAME_TIMEOUT_MS) {
                if (!hasFirstFrame && phase != PlaybackPhase.Waiting && message == null) {
                    message = COULDNT_PLAY
                    phase = PlaybackPhase.CouldntPlay
                    playing = false
                    buffering = false
                }
            }
        armLoading()
    }

    private fun armStall() {
        stallClock?.cancel()
        stallClock =
            clock.schedule(PlaybackBudgets.STALL_TIMEOUT_MS) {
                if (hasFirstFrame && buffering && message == null) {
                    message = COULDNT_PLAY
                    phase = PlaybackPhase.CouldntPlay
                    playing = false
                }
            }
    }

    private fun armLoading() {
        loadingClock?.cancel()
        loadingClock =
            clock.schedule(PlaybackBudgets.LOADING_INDICATOR_DELAY_MS) {
                val stillWaiting = buffering || !hasFirstFrame
                val timedPhase = phase != PlaybackPhase.Waiting
                if (message == null && stillWaiting && timedPhase) {
                    showLoading = true
                }
            }
    }

    private fun cancelOpeningClocks() {
        firstFrameClock?.cancel()
        loadingClock?.cancel()
        stallClock?.cancel()
    }

    private fun cancelFailClocks() {
        firstFrameClock?.cancel()
        stallClock?.cancel()
        loadingClock?.cancel()
    }

    private data class Interest(
        val audible: Boolean,
        val fraction: Float,
    )

    companion object {
        const val FULL_VOLUME = 1f
        const val SILENT_VOLUME = 0f
    }
}

internal enum class ToggleAction {
    PLAY,
    PAUSE,
    RESTART,
}
