package com.orbin.media.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * One shared playback for a source. Surfaces express interest; they do not own the decoder.
 * A late first frame recovers an internal fault that is not on screen yet. It does not dismiss
 * **Couldn't play**. Retry is the only way out of that notice, and it starts one fresh request.
 */
class MediaVideo private constructor(
    val source: String,
    initialMuted: Boolean,
) {
    private var afterClock: () -> Unit = {}
    private val runtime =
        PlaybackRuntime(
            initialMuted = initialMuted,
            schedule = { delay, action ->
                clock.schedule(delay) {
                    action()
                    afterClock()
                }
            },
            freshRequest = { freshRequests(source) },
        )
    private var lease: VideoLease? = null
    private var clock: PlaybackClock = clockFactory()
    private val presentQueue = ArrayDeque<() -> Unit>()

    init {
        afterClock = {
            if (
                runtime.phase == PlaybackRuntime.Phase.SUSPENDED ||
                runtime.phase == PlaybackRuntime.Phase.COULDNT_PLAY
            ) {
                dropPlayer()
            }
            publish()
        }
    }

    private val playingFlow = MutableStateFlow(false)
    private val bufferingFlow = MutableStateFlow(false)
    private val firstFrameFlow = MutableStateFlow(false)
    private val failedFlow = MutableStateFlow(false)
    private val positionFlow = MutableStateFlow(0L)
    private val durationFlow = MutableStateFlow(0L)
    private val scrubFlow = MutableStateFlow<Long?>(null)
    private val playerFlow = MutableStateFlow<Player?>(null)
    private val messageFlow = MutableStateFlow<String?>(null)
    private val loadingFlow = MutableStateFlow(false)

    var muted: Boolean
        get() = runtime.muted
        set(value) {
            runtime.muted = value
            applyTransport()
        }

    var rate: Float
        get() = runtime.rate
        set(value) {
            runtime.rate = value
            applyTransport()
        }

    var loop: Boolean
        get() = runtime.loop
        set(value) {
            runtime.loop = value
            applyTransport()
        }

    val isPlaying: StateFlow<Boolean> = playingFlow
    val isBuffering: StateFlow<Boolean> = bufferingFlow
    val hasFirstFrame: StateFlow<Boolean> = firstFrameFlow
    val failed: StateFlow<Boolean> = failedFlow
    val positionMs: StateFlow<Long> = positionFlow
    val durationMs: StateFlow<Long> = durationFlow
    val scrubPositionMs: StateFlow<Long?> = scrubFlow
    val player: StateFlow<Player?> = playerFlow
    val readerMessage: StateFlow<String?> = messageFlow
    val loadingIndicator: StateFlow<Boolean> = loadingFlow
    val currentPlayer: Player? get() = lease?.player
    val priority: Float get() = runtime.rank()
    val requestGeneration: Int get() = runtime.requestGeneration

    fun want(
        context: Context,
        owner: Any,
        audible: Boolean = false,
        shownFraction: Float = 1f,
    ) {
        slotContext = context
        when (runtime.want(owner, audible, shownFraction)) {
            PlaybackRuntime.PlayerAsk.OPEN -> openPlayer(context)
            PlaybackRuntime.PlayerAsk.HOLD -> applyTransport()
            PlaybackRuntime.PlayerAsk.NONE -> Unit
        }
        publish()
    }

    fun unwant(owner: Any) {
        runtime.positionMs = lease?.player?.currentPosition ?: runtime.positionMs
        runtime.unwant(owner)
        publish()
    }

    fun togglePlay(context: Context) {
        runtime.toggle()
        if (runtime.phase == PlaybackRuntime.Phase.PLAYING || runtime.phase == PlaybackRuntime.Phase.OPENING) {
            if (lease == null) openPlayer(context)
        }
        applyTransport()
        publish()
    }

    fun startScrub() {
        runtime.positionMs = lease?.player?.currentPosition ?: runtime.positionMs
        runtime.beginScrub()
        applyTransport()
        publish()
    }

    fun scrubTo(targetMs: Long) {
        runtime.durationMs = lease?.player?.duration?.takeIf { it > 0L } ?: runtime.durationMs
        runtime.scrubTo(targetMs)
        publish()
    }

    fun endScrub() {
        runtime.endScrub()
        lease?.player?.seekTo(runtime.positionMs)
        applyTransport()
        publish()
    }

    fun prefetch(context: Context) {
        if (!source.startsWith("http://") && !source.startsWith("https://")) return
        prefetchAction(context, source)
    }

    fun release(owner: Any) {
        if (!runtime.release(owner)) {
            publish()
            return
        }
        dropPlayer()
        publish()
        forget(source, this)
    }

    /** Leaves a visible failure by cancelling in-flight work and starting one fresh request. */
    fun retry(context: Context) {
        val generation = runtime.requestGeneration
        runtime.retry()
        if (runtime.requestGeneration == generation) return
        dropPlayer()
        if (runtime.phase == PlaybackRuntime.Phase.OPENING) openPlayer(context)
        publish()
    }

    internal fun noteDecoderFault() {
        runtime.internalFault()
        publish()
        enqueuePresent()
    }

    internal fun noteFirstFrame() {
        runtime.firstFrame()
        applyTransport()
        publish()
    }

    internal fun noteBytesStopped() {
        runtime.bytesStopped()
        publish()
    }

    internal fun drainPresentQueue() {
        while (presentQueue.isNotEmpty()) presentQueue.removeFirst().invoke()
    }

    private fun enqueuePresent() {
        presentQueue.add {
            runtime.presentHiddenFault()
            publish()
        }
    }

    private fun openPlayer(context: Context) {
        if (lease != null) {
            runtime.playerGranted()
            applyTransport()
            return
        }
        val granted =
            VideoPlayers.acquire(
                context = context,
                mediaSourceFactory = VideoPlayers.defaultMediaSourceFactory(context),
                priority = runtime.rank(),
                muted = muted,
                onEvicted = {
                    lease = null
                    runtime.evict()
                    publish()
                },
            )
        if (granted == null) {
            runtime.playerRefused()
            VideoPlayers.listen(::onSlotFreed)
            return
        }
        lease = granted
        granted.player.addListener(listener)
        runtime.playerGranted()
        applyTransport()
    }

    private fun onSlotFreed() {
        if (runtime.phase != PlaybackRuntime.Phase.WAITING) return
        val host = slotContext ?: return
        openPlayer(host)
        publish()
    }

    private var slotContext: Context? = null

    private fun dropPlayer() {
        val held = lease ?: return
        held.player.removeListener(listener)
        lease = null
        VideoPlayers.release(held)
    }

    private fun applyTransport() {
        val held = lease ?: return
        val playing = runtime.phase == PlaybackRuntime.Phase.PLAYING
        if (playing) VideoPlayers.claimActive(held)
        held.player.playWhenReady = playing
        held.player.volume = if (runtime.anyAudible()) 1f else 0f
        held.priority = runtime.rank()
    }

    private val listener =
        object : Player.Listener {
            override fun onRenderedFirstFrame() = noteFirstFrame()

            override fun onPlayerError(error: PlaybackException) = noteDecoderFault()

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> runtime.bytesStopped()
                    Player.STATE_READY -> runtime.bytesResumed()
                    Player.STATE_ENDED -> runtime.ended()
                }
                publish()
            }
        }

    private fun publish() {
        playingFlow.value = runtime.phase == PlaybackRuntime.Phase.PLAYING
        bufferingFlow.value = runtime.phase == PlaybackRuntime.Phase.BUFFERING
        firstFrameFlow.value = runtime.hasFirstFrame
        failedFlow.value = runtime.failed
        positionFlow.value = runtime.positionMs
        durationFlow.value = runtime.durationMs
        scrubFlow.value = runtime.scrubMs
        playerFlow.value = lease?.player
        messageFlow.value = runtime.message
        loadingFlow.value = runtime.loadingIndicator
    }

    companion object {
        private val all = HashMap<String, MediaVideo>()
        internal var clockFactory: () -> PlaybackClock = { HandlerPlaybackClock() }
        internal var freshRequests: (String) -> Unit = {}
        internal var prefetchAction: (Context, String) -> Unit = { _, _ -> }

        fun obtain(
            source: String,
            muted: Boolean = true,
        ): MediaVideo {
            val existing = all[source]
            if (existing != null) {
                existing.runtime.obtain()
                return existing
            }
            val created = MediaVideo(source, muted)
            created.runtime.obtain()
            all[source] = created
            return created
        }

        internal fun resetForTests() {
            all.clear()
        }

        private fun forget(
            source: String,
            video: MediaVideo,
        ) {
            if (all[source] === video) all.remove(source)
        }
    }
}

internal fun interface PlaybackClock {
    fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): () -> Unit
}

private class HandlerPlaybackClock : PlaybackClock {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(
        delayMs: Long,
        action: () -> Unit,
    ): () -> Unit {
        val runnable = Runnable { action() }
        handler.postDelayed(runnable, delayMs)
        return { handler.removeCallbacks(runnable) }
    }
}
