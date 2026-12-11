package com.orbin.playback

/** One page of a pager or feed, as preload sees it. */
data class PreloadItem<K>(
    val key: K,
    val isVideo: Boolean,
    val isSpoiler: Boolean,
)

/** What the reader's settings and network allow. */
data class PreloadPolicy(
    /** The effective App, Site or Board preload setting. */
    val preloadNext: Boolean,
    /** Metered network or data saver: only the current item loads. */
    val constrainedNetwork: Boolean,
)

/**
 * The prepare set from the specification's Preloading section: the video on screen, and the next
 * video. Nothing further ahead. A spoiler is never prepared. The next video is not warmed until the
 * current page has settled, and not at all on a constrained network or with preload off.
 */
object PreloadPlan {
    fun prepared(
        items: List<PreloadItem<*>>,
        currentIndex: Int,
        settled: Boolean,
        policy: PreloadPolicy,
    ): Set<Any?> {
        val current = items.getOrNull(currentIndex) ?: return emptySet()
        val prepared = mutableSetOf<Any?>()
        if (current.isVideo && !current.isSpoiler) prepared += current.key
        if (!settled || !policy.preloadNext || policy.constrainedNetwork) return prepared
        val next = items.drop(currentIndex + 1).firstOrNull { it.isVideo } ?: return prepared
        // A spoiler next to the current clip is not prepared, and the video after it is "after next".
        if (!next.isSpoiler) prepared += next.key
        return prepared
    }
}
