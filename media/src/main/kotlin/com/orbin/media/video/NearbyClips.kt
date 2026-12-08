package com.orbin.media.video

import com.orbin.core.model.CardAutoplayMode
import com.orbin.core.model.allowsOnNetwork

/** A clip the reader might reach. Spoilers and non-playable items are never prepared. */
internal data class ClipCandidate(
    val url: String,
    val playable: Boolean,
    val spoiler: Boolean,
)

/**
 * Prepares only the clip on screen and, when allowed, the next playable non-spoiler clip.
 * The clip after that is left alone. A warm that is no longer next is cleared.
 */
internal class NearbyClips(
    private val prepare: (String) -> Unit,
    private val warmPrefix: (String) -> Unit,
    private val clearWarm: () -> Unit,
) {
    private var warmedUrl: String? = null

    fun settle(
        clips: List<ClipCandidate>,
        index: Int,
        preloadNext: Boolean,
        metered: Boolean,
        dataSaver: Boolean,
        unmeteredOnly: Boolean,
        pageSettled: Boolean,
    ): Set<String> {
        val current = clips.getOrNull(index)?.takeIf { it.playable && !it.spoiler }
        val allowNext = pageSettled && preloadNext && !blocksNext(metered, dataSaver, unmeteredOnly)
        val next =
            if (allowNext) {
                clips.drop(index + 1).firstOrNull { it.playable && !it.spoiler }
            } else {
                null
            }
        if (next == null || next.url != warmedUrl) {
            clearWarm()
            warmedUrl = null
        }
        current?.let { prepare(it.url) }
        if (next != null) {
            prepare(next.url)
            if (warmedUrl != next.url) {
                warmPrefix(next.url)
                warmedUrl = next.url
            }
        }
        return listOfNotNull(current?.url, next?.url).toSet()
    }

    fun autoplayAllowed(
        mode: CardAutoplayMode,
        metered: Boolean,
        dataSaver: Boolean,
        spoiler: Boolean,
    ): Boolean = !spoiler && mode.allowsOnNetwork(isMetered = metered, isDataSaver = dataSaver)

    private fun blocksNext(
        metered: Boolean,
        dataSaver: Boolean,
        unmeteredOnly: Boolean,
    ): Boolean = dataSaver || (unmeteredOnly && metered)
}
