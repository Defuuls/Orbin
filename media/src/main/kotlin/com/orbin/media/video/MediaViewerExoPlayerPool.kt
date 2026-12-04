package com.orbin.media.video

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.orbin.core.model.MediaViewerPlayerPool
import com.orbin.core.model.MediaViewerSlotRole
import com.orbin.core.model.mediaViewerPoolChange

/**
 * Android ExoPlayer pool for the fullscreen vertical media viewer, backed by
 * [MediaViewerPlayerPool] (max 3 players: [MediaViewerSlotRole.CURRENT],
 * [MediaViewerSlotRole.NEXT], and [MediaViewerSlotRole.PREVIOUS]).
 *
 * Only `CURRENT` plays; neighbours prepare once the pager has settled; and [release] retires all
 * held players via [OffFrameRelease.Main].
 */
@Suppress("UnsafeOptInUsageError")
class MediaViewerExoPlayerPool internal constructor(
    private val core: MediaViewerPlayerPoolCore<ExoPlayer>,
) {
    constructor(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory = VideoPlayers.defaultMediaSourceFactory(context),
        muted: Boolean = false,
        repeatMode: Int = Player.REPEAT_MODE_ONE,
    ) : this(
        MediaViewerPlayerPoolCore(
            createPlayer = {
                ExoPlayer
                    .Builder(context.applicationContext)
                    .setMediaSourceFactory(mediaSourceFactory)
                    .setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .setUsage(C.USAGE_MEDIA)
                            .build(),
                        !muted,
                    ).build()
                    .apply { this.repeatMode = repeatMode }
            },
            bindMedia = { player, url ->
                player.setMediaItem(MediaItem.fromUri(url))
            },
            preparePlayer = { it.prepare() },
            playPlayer = { it.play() },
            pausePlayer = { it.pause() },
            stopPlayer = { it.stop() },
            releasePlayer = { OffFrameRelease.Main.retire(it) },
        ),
    )

    fun update(
        current: Int,
        urls: List<String?>,
        settled: Boolean,
    ) {
        core.update(current = current, urls = urls, settled = settled)
    }

    fun playerFor(index: Int): ExoPlayer? = core.playerFor(index)

    fun activeIndices(): Set<Int> = core.activeIndices()

    fun release() {
        core.release()
    }
}

/**
 * Generic pool state machine wrapping [MediaViewerPlayerPool] and [mediaViewerPoolChange] so pool
 * reuse, bounded capacity, play/pause, and settled neighbour preparation can be unit-tested
 * without instantiating real [ExoPlayer]s.
 */
internal class MediaViewerPlayerPoolCore<P : Any>(
    private val createPlayer: () -> P,
    private val bindMedia: (P, String) -> Unit,
    private val preparePlayer: (P) -> Unit,
    private val playPlayer: (P) -> Unit,
    private val pausePlayer: (P) -> Unit,
    private val stopPlayer: (P) -> Unit,
    private val releasePlayer: (P) -> Unit,
) {
    private class Entry<P>(
        val player: P,
        var url: String?,
        var prepared: Boolean = false,
    )

    private val entries = linkedMapOf<Int, Entry<P>>()
    private var released = false

    val size: Int get() = entries.size

    fun playerFor(index: Int): P? = entries[index]?.player

    fun activeIndices(): Set<Int> = entries.keys.toSet()

    fun update(
        current: Int,
        urls: List<String?>,
        settled: Boolean,
    ) {
        if (released) return
        val slots = MediaViewerPlayerPool.slots(current = current, itemCount = urls.size)
        val change = mediaViewerPoolChange(held = entries.keys, current = current, itemCount = urls.size)

        // Reuse players leaving the window for indices entering it.
        for ((fromIndex, toIndex) in change.reuse) {
            val moved = entries.remove(fromIndex) ?: continue
            stopPlayer(moved.player)
            moved.url = null
            moved.prepared = false
            entries[toIndex] = moved
        }

        // Free any remaining players no longer in the window.
        for (freeIndex in change.free) {
            val removed = entries.remove(freeIndex) ?: continue
            releasePlayer(removed.player)
        }

        // Acquire players for any remaining new slots (capped by MediaViewerPlayerPool.MAX_PLAYERS).
        for (acquireIndex in change.acquire.drop(change.reuse.size)) {
            if (entries.size >= MediaViewerPlayerPool.MAX_PLAYERS) break
            entries[acquireIndex] = Entry(player = createPlayer(), url = null, prepared = false)
        }

        // Bind, prepare, and play/pause according to slot role and settled state.
        for (slot in slots) {
            val entry = entries[slot.index] ?: continue
            val targetUrl = urls.getOrNull(slot.index)
            if (targetUrl == null) {
                pausePlayer(entry.player)
                continue
            }
            if (entry.url != targetUrl) {
                stopPlayer(entry.player)
                bindMedia(entry.player, targetUrl)
                entry.url = targetUrl
                entry.prepared = false
            }
            if (slot.prepares(settled) && !entry.prepared) {
                preparePlayer(entry.player)
                entry.prepared = true
            }
            if (slot.plays) {
                playPlayer(entry.player)
            } else {
                pausePlayer(entry.player)
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        entries.values.forEach { releasePlayer(it.player) }
        entries.clear()
    }
}
