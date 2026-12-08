package com.orbin.media.video

/**
 * Observable playback for one source.
 *
 * A decoder fault is an internal failure until a later turn shows it. A first frame in that
 * window moves the playback to Playing. Once **Couldn't play** is on screen, a late frame
 * does not clear it. Only Retry does, and it asks for one fresh request.
 */
@Suppress("TooManyFunctions")
internal class PlaybackRuntime(
    initialMuted: Boolean,
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val freshRequest: () -> Unit,
) {
    var muted: Boolean = initialMuted
    var rate: Float = 1f
    var loop: Boolean = true
    var phase: Phase = Phase.IDLE
    var failed: Boolean = false
    var couldntPlayShowing: Boolean = false
    var hasFirstFrame: Boolean = false
    var userPaused: Boolean = false
    var positionMs: Long = 0
    var durationMs: Long = 0
    var scrubMs: Long? = null
    var message: String? = null
    var rememberedMs: Long = 0
    var playerHeld: Boolean = false
    var requestGeneration: Int = 0
    var loadingIndicator: Boolean = false
    var playingBeforeScrub: Boolean = false
    var scrubbing: Boolean = false

    private val interests = LinkedHashMap<Any, Interest>()
    private val seenOwners = HashSet<Any>()
    private var obtainCount: Int = 0
    private var cancelOpening: (() -> Unit)? = null
    private var cancelIndicator: (() -> Unit)? = null
    private var cancelStall: (() -> Unit)? = null
    private var cancelGrace: (() -> Unit)? = null
    private var stallArmed: Boolean = false

    fun obtain() {
        obtainCount += 1
    }

    fun want(
        owner: Any,
        audible: Boolean,
        shownFraction: Float,
    ): PlayerAsk {
        val newOwner = owner !in seenOwners
        seenOwners.add(owner)
        val wasInterested = owner in interests
        interests[owner] = Interest(audible, shownFraction)
        cancelGrace?.invoke()
        cancelGrace = null
        if (newOwner) userPaused = false
        if (phase == Phase.DESTROYED || phase == Phase.COULDNT_PLAY) return PlayerAsk.NONE
        if (!wasInterested && phase == Phase.SUSPENDED) {
            positionMs = rememberedMs
        }
        if (!playerHeld) return PlayerAsk.OPEN
        if (!userPaused && !scrubbing && phase != Phase.FAILED) {
            phase = if (hasFirstFrame) Phase.PLAYING else Phase.OPENING
        }
        return PlayerAsk.HOLD
    }

    fun unwant(owner: Any) {
        interests.remove(owner)
        if (interests.isNotEmpty() || phase == Phase.DESTROYED) return
        if (phase == Phase.COULDNT_PLAY) return
        rememberedMs = positionMs
        cancelGrace?.invoke()
        val grace = PlaybackBudgets.handoffGraceMs()
        cancelGrace =
            schedule(grace) {
                if (interests.isEmpty() && phase != Phase.DESTROYED) {
                    playerHeld = false
                    phase = Phase.SUSPENDED
                    cancelOpening?.invoke()
                    cancelStall?.invoke()
                }
            }
    }

    fun release(owner: Any): Boolean {
        if (!seenOwners.remove(owner) && obtainCount <= 0) return false
        interests.remove(owner)
        obtainCount = (obtainCount - 1).coerceAtLeast(0)
        if (obtainCount > 0 || interests.isNotEmpty()) return false
        destroy()
        return true
    }

    fun playerGranted() {
        if (phase == Phase.COULDNT_PLAY || phase == Phase.DESTROYED) return
        playerHeld = true
        if (phase != Phase.PLAYING && phase != Phase.PAUSED) {
            phase = Phase.OPENING
            armOpening()
        }
    }

    fun playerRefused() {
        if (playerHeld || phase == Phase.COULDNT_PLAY) return
        phase = Phase.WAITING
        cancelOpeningClocks()
    }

    fun firstFrame() {
        if (couldntPlayShowing) return
        hasFirstFrame = true
        failed = false
        message = null
        loadingIndicator = false
        cancelOpeningClocks()
        cancelStall?.invoke()
        cancelStall = null
        stallArmed = false
        phase =
            when {
                scrubbing || userPaused -> Phase.PAUSED
                else -> Phase.PLAYING
            }
    }

    /** Decoder fault that has not been shown to the reader yet. */
    fun internalFault() {
        if (couldntPlayShowing || phase == Phase.DESTROYED) return
        failed = true
        message = null
        phase = Phase.FAILED
    }

    /** Shows Video unavailable only while the internal fault is still the current state. */
    fun presentHiddenFault() {
        if (phase != Phase.FAILED || couldntPlayShowing || hasFirstFrame) return
        message = PlaybackBudgets.VIDEO_UNAVAILABLE
    }

    fun showCouldntPlay() {
        if (phase == Phase.DESTROYED) return
        couldntPlayShowing = true
        failed = true
        message = PlaybackBudgets.COULDNT_PLAY
        phase = Phase.COULDNT_PLAY
        playerHeld = false
        loadingIndicator = false
        cancelOpeningClocks()
        cancelStall?.invoke()
        cancelStall = null
    }

    fun bytesStopped() {
        if (phase == Phase.COULDNT_PLAY || phase == Phase.DESTROYED) return
        if (!hasFirstFrame) {
            if (phase == Phase.OPENING || phase == Phase.PLAYING) phase = Phase.BUFFERING
            return
        }
        phase = Phase.BUFFERING
        if (stallArmed) return
        stallArmed = true
        cancelStall?.invoke()
        cancelStall =
            schedule(PlaybackBudgets.stallTimeout) {
                if (stallArmed && hasFirstFrame && phase == Phase.BUFFERING) showCouldntPlay()
            }
    }

    fun bytesResumed() {
        if (!hasFirstFrame || couldntPlayShowing) return
        stallArmed = false
        cancelStall?.invoke()
        cancelStall = null
        if (!userPaused && !scrubbing) phase = Phase.PLAYING
    }

    /** Leaves Couldn't play or a shown failure with exactly one fresh request. */
    fun retry() {
        if (phase != Phase.COULDNT_PLAY && phase != Phase.FAILED && message == null) return
        freshRequest()
        couldntPlayShowing = false
        failed = false
        message = null
        hasFirstFrame = false
        stallArmed = false
        playerHeld = false
        positionMs = 0
        requestGeneration += 1
        phase = Phase.OPENING
        armOpening()
    }

    fun toggle() {
        if (phase == Phase.ENDED) {
            userPaused = false
            positionMs = 0
            phase = Phase.PLAYING
            return
        }
        if (userPaused || phase == Phase.PAUSED) {
            userPaused = false
            phase = if (hasFirstFrame) Phase.PLAYING else Phase.OPENING
        } else {
            userPaused = true
            phase = Phase.PAUSED
        }
    }

    fun beginScrub() {
        playingBeforeScrub = phase == Phase.PLAYING && !userPaused
        scrubbing = true
        phase = Phase.PAUSED
        scrubMs = positionMs
    }

    fun scrubTo(target: Long) {
        val clamped =
            if (durationMs > 0L) {
                target.coerceIn(0L, durationMs)
            } else {
                0L
            }
        scrubMs = clamped
    }

    fun endScrub() {
        val target = scrubMs
        scrubbing = false
        if (target != null) positionMs = target
        scrubMs = null
        phase =
            if (playingBeforeScrub && !userPaused) {
                Phase.PLAYING
            } else {
                Phase.PAUSED
            }
    }

    fun ended() {
        if (loop) {
            positionMs = 0
            phase = Phase.PLAYING
        } else {
            phase = Phase.ENDED
        }
    }

    fun evict() {
        playerHeld = false
        rememberedMs = positionMs
        if (phase != Phase.COULDNT_PLAY && phase != Phase.DESTROYED) phase = Phase.SUSPENDED
    }

    fun rank(): Float {
        val audible = interests.values.filter { it.audible }.maxOfOrNull { it.fraction }
        if (audible != null) return interestRank(audible = true, audible)
        val silent = interests.values.maxOfOrNull { it.fraction } ?: 0f
        return interestRank(audible = false, silent)
    }

    fun anyAudible(): Boolean = interests.values.any { it.audible }

    fun interested(): Boolean = interests.isNotEmpty()

    private fun armOpening() {
        cancelOpeningClocks()
        if (hasFirstFrame) return
        loadingIndicator = false
        cancelIndicator =
            schedule(PlaybackBudgets.loadingIndicatorDelay) {
                if (!hasFirstFrame && (phase == Phase.OPENING || phase == Phase.BUFFERING)) {
                    loadingIndicator = true
                }
            }
        cancelOpening =
            schedule(PlaybackBudgets.firstFrameTimeout) {
                if (!hasFirstFrame && (phase == Phase.OPENING || phase == Phase.BUFFERING)) {
                    showCouldntPlay()
                }
            }
    }

    private fun cancelOpeningClocks() {
        cancelIndicator?.invoke()
        cancelOpening?.invoke()
        cancelIndicator = null
        cancelOpening = null
    }

    private fun destroy() {
        phase = Phase.DESTROYED
        playerHeld = false
        interests.clear()
        cancelOpeningClocks()
        cancelStall?.invoke()
        cancelGrace?.invoke()
    }

    enum class Phase {
        IDLE,
        WAITING,
        OPENING,
        BUFFERING,
        PLAYING,
        PAUSED,
        ENDED,
        SUSPENDED,
        COULDNT_PLAY,
        FAILED,
        DESTROYED,
    }

    enum class PlayerAsk { OPEN, HOLD, NONE }

    private data class Interest(
        val audible: Boolean,
        val fraction: Float,
    )
}
