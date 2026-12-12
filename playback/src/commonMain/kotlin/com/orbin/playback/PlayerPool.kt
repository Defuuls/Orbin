package com.orbin.playback

/**
 * How much a playback wants a player. A surface that may be heard outranks any silent surface;
 * silent surfaces rank by how much of the video is on screen.
 */
data class Importance(
    val audible: Boolean,
    val shownFraction: Float,
) {
    init {
        require(shownFraction in 0f..1f) { "shownFraction must be in 0..1, was $shownFraction" }
    }

    /** True when a request of this importance may take a player that [holder] still wants. */
    fun clearlyBeats(holder: Importance): Boolean =
        when {
            audible && !holder.audible -> true
            !audible && holder.audible -> false
            audible && holder.audible -> false
            holder.shownFraction == 0f -> shownFraction > 0f
            else -> shownFraction >= PlaybackSpec.SILENT_TAKEOVER_RATIO * holder.shownFraction
        }

    /** Total order for picking the least important holder and the most important waiter. */
    internal val rank: Float get() = if (audible) 2f + shownFraction else shownFraction

    companion object {
        val NONE = Importance(audible = false, shownFraction = 0f)
    }
}

/** What changed in the pool after a call. Every change is reported, so the caller can tell each playback. */
sealed interface PoolChange<K> {
    data class Granted<K>(
        val key: K,
    ) : PoolChange<K>

    /** [key] lost its player to a more important request. Delivered before the matching [Granted]. */
    data class Evicted<K>(
        val key: K,
    ) : PoolChange<K>

    data class Refused<K>(
        val key: K,
    ) : PoolChange<K>
}

/**
 * The process-wide player pool's arbitration, from the specification's Player pool section.
 * It decides who holds a player; it does not create or touch players itself.
 *
 * A key is one playback. A key holds at most one player. A refused key that is still interested
 * waits, and receives the next player that is released or no longer wanted, most important first.
 */
class PlayerPool<K : Any>(
    val ceiling: Int = PlaybackSpec.PLAYERS,
) {
    init {
        require(
            ceiling in 1..PlaybackSpec.MAX_PLAYERS,
        ) { "ceiling must be 1..${PlaybackSpec.MAX_PLAYERS}, was $ceiling" }
    }

    private class Holder(
        var importance: Importance,
        var wanted: Boolean,
    )

    private val holders = LinkedHashMap<Any, Holder>()
    private val waiting = LinkedHashMap<Any, Importance>()

    val holderCount: Int get() = holders.size

    fun holds(key: K): Boolean = key in holders

    fun isWaiting(key: K): Boolean = key in waiting

    /** Asks for a player for [key]. A key that already holds one only updates its importance. */
    fun request(
        key: K,
        importance: Importance,
    ): List<PoolChange<K>> {
        holders[key]?.let {
            it.importance = importance
            it.wanted = true
            return emptyList()
        }
        if (holders.size < ceiling) return grant(key, importance)
        val unwanted = holders.entries.firstOrNull { !it.value.wanted }
        val victim =
            unwanted
                ?: holders.entries.minBy { it.value.importance.rank }.takeIf {
                    importance.clearlyBeats(
                        it.value.importance,
                    )
                }
        if (victim == null) {
            waiting[key] = importance
            return listOf(PoolChange.Refused(key))
        }
        @Suppress("UNCHECKED_CAST")
        val evicted = victim.key as K
        holders.remove(evicted)
        return listOf(PoolChange.Evicted(evicted)) + grant(key, importance)
    }

    /** Updates how much [key] wants its player, or its place in the queue. Never takes a player by itself. */
    fun update(
        key: K,
        importance: Importance,
    ) {
        holders[key]?.importance = importance
        if (key in waiting) waiting[key] = importance
    }

    /**
     * [key] is no longer wanted by any surface. It keeps its player (for the handoff grace) unless
     * someone is waiting, in which case the most important waiter takes it now.
     */
    fun unwant(key: K): List<PoolChange<K>> {
        waiting.remove(key)
        val holder = holders[key] ?: return emptyList()
        holder.wanted = false
        if (waiting.isEmpty()) return emptyList()
        holders.remove(key)
        return listOf(PoolChange.Evicted(key)) + grantNextWaiter()
    }

    /** [key] gave its player back, or stopped waiting. The next waiter, if any, receives the slot. */
    fun release(key: K): List<PoolChange<K>> {
        waiting.remove(key)
        if (holders.remove(key) == null) return emptyList()
        return grantNextWaiter()
    }

    private fun grant(
        key: K,
        importance: Importance,
    ): List<PoolChange<K>> {
        waiting.remove(key)
        holders[key] = Holder(importance, wanted = true)
        return listOf(PoolChange.Granted(key))
    }

    private fun grantNextWaiter(): List<PoolChange<K>> {
        if (holders.size >= ceiling) return emptyList()
        val next = waiting.entries.maxByOrNull { it.value.rank } ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        return grant(next.key as K, next.value)
    }
}
