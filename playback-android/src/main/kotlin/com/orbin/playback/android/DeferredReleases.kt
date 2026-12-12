package com.orbin.playback.android

import com.orbin.playback.PlaybackSpec

/**
 * Decoder teardown, kept off the frame that removed the surface (spec, Threading and lifecycle).
 * Each teardown runs in its own main-thread message, one after another, so even eight releases in
 * one frame (T11) cost that frame nothing.
 *
 * Pending teardowns are bounded at [capacity]. The pool never holds more than four players, so the
 * queue cannot really fill; if it ever does, the oldest teardown runs at once rather than letting
 * the queue grow. Main thread only.
 */
internal class DeferredReleases(
    private val scheduler: MainScheduler,
    private val capacity: Int = CAPACITY,
) {
    init {
        require(capacity > 0) { "capacity must be positive, was $capacity" }
    }

    private val pending = ArrayDeque<Runnable>()
    private var scheduled = false
    private val runNext =
        Runnable {
            scheduled = false
            pending.removeFirstOrNull()?.run()
            scheduleIfPending()
        }

    val pendingCount: Int get() = pending.size

    fun enqueue(teardown: Runnable) {
        if (pending.size == capacity) pending.removeFirst().run()
        pending.addLast(teardown)
        scheduleIfPending()
    }

    private fun scheduleIfPending() {
        if (scheduled || pending.isEmpty()) return
        scheduled = true
        scheduler.post(0, runNext)
    }

    companion object {
        /** Twice the specification's ceiling of four live players. */
        const val CAPACITY = 2 * PlaybackSpec.MAX_PLAYERS
    }
}
