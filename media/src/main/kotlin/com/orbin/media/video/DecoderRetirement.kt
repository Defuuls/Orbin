package com.orbin.media.video

import androidx.media3.common.Player
import java.util.ArrayDeque
import java.util.IdentityHashMap

/**
 * Stops a player on the caller, then releases its decoder on a later turn.
 * The queue is bounded. Overflow is released, never dropped, and never twice.
 */
internal class DecoderRetirement(
    private val maxQueued: Int = DEFAULT_BOUND,
    private val post: (block: () -> Unit) -> Unit,
) {
    private val waiting = ArrayDeque<() -> Unit>()
    private val finished = IdentityHashMap<() -> Unit, Boolean>()

    fun retire(
        stop: () -> Unit,
        release: () -> Unit,
    ) {
        runCatching(stop)
        val spill =
            synchronized(waiting) {
                val overflow = if (waiting.size >= maxQueued) waiting.removeFirst() else null
                waiting.addLast(release)
                overflow
            }
        if (spill != null) post { runOnce(spill) }
        post { drainOne() }
    }

    fun retirePlayer(player: Player) {
        retire(stop = { runCatching { player.stop() } }, release = { runCatching { player.release() } })
    }

    private fun drainOne() {
        val next = synchronized(waiting) { if (waiting.isEmpty()) null else waiting.removeFirst() } ?: return
        runOnce(next)
    }

    private fun runOnce(block: () -> Unit) {
        val first =
            synchronized(finished) {
                finished.put(block, true) == null
            }
        if (first) block()
    }

    companion object {
        const val DEFAULT_BOUND = 4
    }
}
