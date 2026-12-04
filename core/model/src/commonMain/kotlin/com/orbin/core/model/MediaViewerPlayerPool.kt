package com.orbin.core.model

/** What one pooled player is for. */
enum class MediaViewerSlotRole {
    /** The file on screen. The only slot allowed to play. */
    CURRENT,

    /** The file below the one on screen. */
    NEXT,

    /** The file above the one on screen. */
    PREVIOUS,
}

/** One player in the pool, bound to the file at [index]. */
data class MediaViewerPoolSlot(
    val index: Int,
    val role: MediaViewerSlotRole,
) {
    /** Only the file on screen plays. */
    val plays: Boolean get() = role == MediaViewerSlotRole.CURRENT

    /** Neighbours only load once the viewer has settled, so a fast swipe does not fetch every file. */
    fun prepares(settled: Boolean): Boolean = plays || settled
}

/**
 * The three-player pool shared by the Android and iOS vertical media viewers.
 *
 * The pool holds at most three players: the file on screen, the one above and the one below.
 * Players are reused as the reader swipes: a slot that stays inside the window keeps its player,
 * a slot leaving the window is released (or handed to the file entering it), and nothing more than
 * one file away is kept.
 */
object MediaViewerPlayerPool {
    const val MAX_PLAYERS = 3

    /** The files the pool keeps a player for, current first, then the next file, then the previous one. */
    fun slots(
        current: Int,
        itemCount: Int,
    ): List<MediaViewerPoolSlot> {
        if (itemCount <= 0 || current !in 0 until itemCount) return emptyList()
        return buildList {
            add(MediaViewerPoolSlot(current, MediaViewerSlotRole.CURRENT))
            if (current + 1 < itemCount) add(MediaViewerPoolSlot(current + 1, MediaViewerSlotRole.NEXT))
            if (current - 1 >= 0) add(MediaViewerPoolSlot(current - 1, MediaViewerSlotRole.PREVIOUS))
        }
    }
}

/**
 * How the pool changes when the viewer moves from a window that held players for [held] to the
 * window around [current].
 */
data class MediaViewerPoolChange(
    /** Files whose player stays bound to them. */
    val keep: List<Int>,
    /** Files entering the window that need a player. */
    val acquire: List<Int>,
    /** Files leaving the window, more than one file away from the current one. */
    val release: List<Int>,
) {
    /**
     * Players moving straight from a file that left the window to one that entered it, so the pool
     * reuses its players instead of creating new ones. Pair is (from index, to index).
     */
    val reuse: List<Pair<Int, Int>> get() = release.zip(acquire)

    /** Players that are no longer needed and are stopped and freed. */
    val free: List<Int> get() = release.drop(reuse.size)

    val size: Int get() = keep.size + acquire.size
}

/** Works out which players to keep, prepare and free when the viewer is on [current]. */
fun mediaViewerPoolChange(
    held: Collection<Int>,
    current: Int,
    itemCount: Int,
): MediaViewerPoolChange {
    val wanted = MediaViewerPlayerPool.slots(current, itemCount).map { it.index }
    val heldSet = held.toSet()
    return MediaViewerPoolChange(
        keep = wanted.filter { it in heldSet },
        acquire = wanted.filter { it !in heldSet },
        release = held.distinct().filter { it !in wanted },
    )
}
