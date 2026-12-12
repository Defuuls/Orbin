package com.orbin.playback.android

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.orbin.playback.EngineReport
import com.orbin.playback.PlayerEngine

/**
 * One ExoPlayer, driven by the core. Main thread only.
 *
 * Every report is posted to the main thread, never delivered inside a call. The core ignores a
 * report from an engine it has not stored yet, and ExoPlayer can call its listeners synchronously
 * inside `prepare()` or `play()`, so delivering inline could lose a report and leave the surface in
 * Opening until the first-frame clock fires.
 */
@OptIn(UnstableApi::class)
class ExoEngine internal constructor(
    /** The Media3 player a screen draws into. See [mediaPlayer]. */
    val player: ExoPlayer,
    private val uri: Uri,
    private val scheduler: MainScheduler,
    private val bytes: ByteReports,
    private val wallClockMs: () -> Long,
    private val report: (EngineReport) -> Unit,
) : PlayerEngine {
    private val reports = EngineReports()
    private var closed = false
    private var ticking = false

    /** Publishes the playhead at least four times a second while playing (spec, Budgets guidance). */
    private val tick =
        object : Runnable {
            override fun run() {
                if (closed || !ticking) return
                report(EngineReport.Playhead(player.currentPosition))
                scheduler.post(PLAYHEAD_INTERVAL_MS, this)
            }
        }

    private val listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                send(reports.playbackState(playbackState, hasVideo()))
                if (playbackState == Player.STATE_READY) send(reports.duration(player.duration))
            }

            override fun onTimelineChanged(
                timeline: Timeline,
                reason: Int,
            ) = send(reports.duration(player.duration))

            override fun onRenderedFirstFrame() = send(reports.firstFrame())

            override fun onPlayerError(error: PlaybackException) =
                send(listOf(EngineReports.error(error, wallClockMs())))

            override fun onIsPlayingChanged(isPlaying: Boolean) = if (isPlaying) startTicking() else stopTicking()
        }

    init {
        player.addListener(listener)
    }

    override fun open(
        fromMs: Long,
        paused: Boolean,
    ) {
        if (closed) return
        player.setMediaItem(MediaItem.fromUri(uri), fromMs.coerceAtLeast(0))
        player.playWhenReady = !paused
        player.prepare()
    }

    override fun play() {
        if (closed) return
        player.play()
        send(reports.afterPlay())
    }

    override fun pause() {
        if (!closed) player.pause()
    }

    override fun seekTo(ms: Long) {
        if (!closed) player.seekTo(ms.coerceAtLeast(0))
    }

    override fun setVolume(volume: Float) {
        if (!closed) player.volume = volume.coerceIn(0f, 1f)
    }

    override fun setSpeed(speed: Float) {
        if (!closed) player.setPlaybackSpeed(speed)
    }

    override fun setLooping(loop: Boolean) {
        if (!closed) player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /**
     * Stop reporting and stop the player. Returns at once: `stop()` only sends a message to the
     * playback thread. The decoder teardown (`release()`) is the host's, deferred off this frame.
     * Returns false, and does nothing, when already closed.
     */
    internal fun close(): Boolean {
        if (closed) return false
        closed = true
        stopTicking()
        bytes.close()
        player.removeListener(listener)
        player.stop()
        return true
    }

    private fun hasVideo(): Boolean = player.currentTracks.containsType(C.TRACK_TYPE_VIDEO)

    private fun send(list: List<EngineReport>) {
        for (item in list) scheduler.post(0) { if (!closed) report(item) }
    }

    private fun startTicking() {
        if (closed || ticking) return
        ticking = true
        scheduler.post(0, tick)
    }

    private fun stopTicking() {
        if (!ticking) return
        ticking = false
        scheduler.cancel(tick)
        // Where it stopped, so a pause publishes its final position.
        if (!closed) send(listOf(EngineReport.Playhead(player.currentPosition)))
    }

    companion object {
        /** 5 polls a second; the spec asks for at least 4. */
        const val PLAYHEAD_INTERVAL_MS = 200L
    }
}

/**
 * A player that could not be built (a misconfigured device, no decoder at all). It plays nothing
 * and reports a player error when opened, so the reader sees Video unavailable and Retry instead
 * of a crash.
 */
internal class UnavailableEngine(
    private val scheduler: MainScheduler,
    private val report: (EngineReport) -> Unit,
) : PlayerEngine {
    private var closed = false

    override fun open(
        fromMs: Long,
        paused: Boolean,
    ) = scheduler.post(0) { if (!closed) report(EngineReport.PlayerError) }

    override fun play() = Unit

    override fun pause() = Unit

    override fun seekTo(ms: Long) = Unit

    override fun setVolume(volume: Float) = Unit

    override fun setSpeed(speed: Float) = Unit

    override fun setLooping(loop: Boolean) = Unit

    fun close() {
        closed = true
    }
}

/** The Media3 player to draw [this] engine into, or null when it has none (see [UnavailableEngine]). */
fun PlayerEngine.mediaPlayer(): Player? = (this as? ExoEngine)?.player
