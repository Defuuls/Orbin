@file:Suppress("UnsafeOptInUsageError")

package com.orbin.media.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.util.ArrayDeque

/**
 * Process-wide pool. One player may advance. The total, active plus spare, is at most four.
 * Screens do not construct players themselves.
 */
object VideoPlayers {
    private val lock = Any()
    private val leases = mutableListOf<VideoLease>()
    private val waiting = ArrayDeque<WaitingSurface>()
    private var reserved = 0
    private val retirement =
        DecoderRetirement(post = { block ->
            val main = Handler(Looper.getMainLooper())
            main.post(block)
        })

    fun acquire(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory,
        priority: Float,
        muted: Boolean,
        onEvicted: () -> Unit,
    ): VideoLease? = acquire(context, mediaSourceFactory, priority, muted, onEvicted, onGranted = null)

    internal fun acquire(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory,
        priority: Float,
        muted: Boolean,
        onEvicted: () -> Unit,
        onGranted: ((VideoLease) -> Unit)?,
    ): VideoLease? {
        val rank = SurfaceRank.fromPriority(priority)
        val victim = reserve(rank, muted, context, mediaSourceFactory, onEvicted, onGranted) ?: return null
        val player =
            try {
                buildPlayer(context, mediaSourceFactory, muted)
            } catch (error: IllegalStateException) {
                undoReserve(victim)
                throw error
            }
        val lease = VideoLease(player, priority, wanted = true, onEvicted = onEvicted)
        synchronized(lock) {
            leases.add(lease)
            reserved--
        }
        val evicted = victim.lease
        if (evicted != null) deliverEviction(evicted)
        return lease
    }

    /** Pauses every other lease so only one playhead advances. */
    internal fun setAdvancing(
        lease: VideoLease,
        advancing: Boolean,
    ) {
        if (!advancing) {
            runCatching { lease.player.playWhenReady = false }
            return
        }
        val others = synchronized(lock) { leases.filter { it !== lease } }
        others.forEach { other -> runCatching { other.player.playWhenReady = false } }
        runCatching { lease.player.playWhenReady = true }
    }

    internal fun onRankChanged() {
        grantWaiting()
    }

    fun release(lease: VideoLease) {
        detach(lease)
    }

    fun defaultMediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        val http =
            DefaultHttpDataSource
                .Factory()
                .setAllowCrossProtocolRedirects(false)
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
    }

    internal fun cancelWait(onGranted: (VideoLease) -> Unit) {
        synchronized(lock) { waiting.removeAll { it.onGranted === onGranted } }
    }

    internal fun liveCount(): Int = synchronized(lock) { leases.size }

    private fun detach(lease: VideoLease) {
        val removed = synchronized(lock) { leases.remove(lease) }
        if (!removed) return
        retirement.retirePlayer(lease.player)
        grantWaiting()
    }

    private fun chooseVictim(request: SurfaceRank): VideoLease? {
        if (leases.isEmpty()) return null
        val least = leases.minWith(compareBy<VideoLease>({ it.wanted }, { it.rank.audible }, { it.rank.fraction }))
        val tied =
            leases.filter {
                it.wanted == least.wanted &&
                    it.rank.audible == least.rank.audible &&
                    it.rank.fraction == least.rank.fraction
            }
        val choice = tied.first()
        return choice.takeIf { canDisplace(request, choice.rank, choice.wanted) }
    }

    private fun deliverEviction(victim: VideoLease) {
        retirement.retirePlayer(victim.player)
        val notice =
            Runnable {
                victim.onEvicted()
                grantWaiting()
            }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            notice.run()
        } else {
            Handler(Looper.getMainLooper()).post(notice)
        }
    }

    private fun grantWaiting() {
        while (true) {
            val next =
                synchronized(lock) {
                    val candidate = waiting.firstOrNull() ?: return
                    if (occupied() >= PlaybackBudgets.POOL_CEILING && chooseVictim(candidate.rank) == null) {
                        return
                    }
                    waiting.removeFirst()
                    candidate
                }
            val lease =
                acquire(
                    context = next.context,
                    mediaSourceFactory = next.factory,
                    priority = next.rank.priority,
                    muted = next.muted,
                    onEvicted = next.onEvicted,
                    onGranted = null,
                )
            if (lease == null) {
                synchronized(lock) { waiting.addFirst(next) }
                return
            }
            deliverGrant(next, lease)
        }
    }

    private fun deliverGrant(
        waitingSurface: WaitingSurface,
        lease: VideoLease,
    ) {
        val notice = Runnable { waitingSurface.onGranted(lease) }
        if (Looper.myLooper() == Looper.getMainLooper()) notice.run() else Handler(Looper.getMainLooper()).post(notice)
    }

    private fun reserve(
        rank: SurfaceRank,
        muted: Boolean,
        context: Context,
        factory: DefaultMediaSourceFactory,
        onEvicted: () -> Unit,
        onGranted: ((VideoLease) -> Unit)?,
    ): Reservation? {
        synchronized(lock) {
            if (occupied() < PlaybackBudgets.POOL_CEILING) {
                reserved++
                return Reservation(lease = null)
            }
            val chosen = chooseVictim(rank)
            if (chosen == null) {
                if (onGranted != null) {
                    waiting.addLast(WaitingSurface(rank, muted, context, factory, onEvicted, onGranted))
                }
                return null
            }
            leases.remove(chosen)
            reserved++
            return Reservation(lease = chosen)
        }
    }

    private fun undoReserve(reservation: Reservation) {
        synchronized(lock) {
            reserved--
            reservation.lease?.let { leases.add(it) }
        }
    }

    private fun occupied(): Int = leases.size + reserved

    private fun buildPlayer(
        context: Context,
        mediaSourceFactory: DefaultMediaSourceFactory,
        muted: Boolean,
    ): ExoPlayer {
        val player =
            ExoPlayer
                .Builder(context)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
        player.setAudioAttributes(attributes, !muted)
        player.volume = if (muted) 0f else 1f
        return player
    }

    private data class Reservation(
        val lease: VideoLease?,
    )

    private data class WaitingSurface(
        val rank: SurfaceRank,
        val muted: Boolean,
        val context: Context,
        val factory: DefaultMediaSourceFactory,
        val onEvicted: () -> Unit,
        val onGranted: (VideoLease) -> Unit,
    )
}

class VideoLease internal constructor(
    val player: ExoPlayer,
    priority: Float,
    wanted: Boolean,
    internal val onEvicted: () -> Unit,
) {
    private var rankPriority: Float = priority
    var priority: Float
        get() = rankPriority
        set(value) {
            if (rankPriority == value) return
            rankPriority = value
            VideoPlayers.onRankChanged()
        }

    private var stillWanted: Boolean = wanted
    var wanted: Boolean
        get() = stillWanted
        set(value) {
            if (stillWanted == value) return
            stillWanted = value
            VideoPlayers.onRankChanged()
        }

    internal val rank: SurfaceRank
        get() = SurfaceRank.fromPriority(priority)

    fun release() {
        VideoPlayers.release(this)
    }
}
