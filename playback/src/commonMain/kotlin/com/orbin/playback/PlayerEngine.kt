package com.orbin.playback

/**
 * One real player (ExoPlayer, AVPlayer), as the shared core drives it. Every call is made on the
 * main thread and must return at once.
 */
interface PlayerEngine {
    /** Open the source, starting at [fromMs]. When [paused] is true it loads and shows a frame without playing. */
    fun open(
        fromMs: Long,
        paused: Boolean,
    )

    fun play()

    fun pause()

    fun seekTo(ms: Long)

    /** 0 is silent, 1 is full volume. */
    fun setVolume(volume: Float)

    fun setSpeed(speed: Float)

    fun setLooping(loop: Boolean)
}

/**
 * Makes and disposes players for the platform. The core decides when; the host decides how.
 *
 * [S] is the platform's source type (a URL string on both platforms today).
 */
interface EngineHost<S> {
    /**
     * Make a player for [source]. [requestsAudioFocus] is the mute at the moment of creation: only an
     * unmuted player asks the system for focus. The player sends what it observes to [report], on the
     * main thread; reports from a player the core has let go are ignored.
     */
    fun create(
        source: S,
        requestsAudioFocus: Boolean,
        report: (EngineReport) -> Unit,
    ): PlayerEngine

    /**
     * Stop [engine] and give it back. Returns at once: decoder teardown runs off the frame that
     * removed the surface, and pending teardowns are bounded.
     */
    fun release(engine: PlayerEngine)

    /** Cancel any local-server retry still in flight for [source], so the next open is one fresh request. */
    fun cancelServerRetries(source: S)
}
