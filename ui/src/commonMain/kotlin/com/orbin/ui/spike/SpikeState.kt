package com.orbin.ui.spike

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.collections.immutable.ImmutableList

/** The spike's screens. It opens on the feed, so the open-to-content time is a real one. */
sealed interface SpikeScreen {
    data object Feed : SpikeScreen

    data class Thread(
        val id: Long,
        val title: String,
    ) : SpikeScreen

    @Immutable
    data class Viewer(
        val media: ImmutableList<SpikeMedia>,
        val start: Int,
    ) : SpikeScreen

    data object Immersive : SpikeScreen

    data object Menu : SpikeScreen

    data object Report : SpikeScreen
}

/**
 * Navigation and loaded data. Plain state rather than a navigation library: the spike measures
 * drawing and playback, and a library would be something else to rip out afterwards.
 */
@Stable
class SpikeState(
    private val live: SpikeSource?,
    private val fixtures: SpikeSource = FixtureSpikeSource(),
) {
    private val stack = mutableStateListOf<SpikeScreen>(SpikeScreen.Feed)
    private val catalogs = HashMap<String, ImmutableList<SpikeThread>>()
    private val posts = HashMap<Pair<String, Long>, ImmutableList<SpikePost>>()

    /** Live when the host has a board, else the fixtures. */
    var source: SpikeSource by mutableStateOf(live ?: fixtures)
        private set

    val current: SpikeScreen get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    val hasLive: Boolean get() = live != null

    fun open(screen: SpikeScreen) {
        if (screen != current) stack += screen
    }

    /** Pops one screen; false at the root, where the host should close the spike. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /** Switches between the live board and the fixtures and starts again from the feed. */
    fun useLive(useLive: Boolean) {
        source = if (useLive && live != null) live else fixtures
        stack.clear()
        stack += SpikeScreen.Feed
    }

    /** The catalog, fetched once per source so going back to the feed does not refetch. */
    suspend fun catalog(): ImmutableList<SpikeThread> {
        val from = source
        return catalogs.getOrPut(from.label) { from.catalog() }
    }

    suspend fun posts(threadId: Long): ImmutableList<SpikePost> {
        val from = source
        return posts.getOrPut(from.label to threadId) { from.posts(threadId) }
    }
}
