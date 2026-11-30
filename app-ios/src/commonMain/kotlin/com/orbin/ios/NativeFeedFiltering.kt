package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.UserContentFilters
import com.orbin.core.model.isPermanentlyFiltered

/**
 * Whether the native reader may list [board], with the rules the Orbin Plus board list uses: a board
 * matching the permanent filter never shows, and an NSFW board hides while NSFW content is hidden.
 */
internal fun nativeShowsBoard(
    board: Board,
    settings: AppSettings,
): Boolean = !board.isPermanentlyFiltered() && !(settings.nsfwContentHidden && board.isNsfw)

/**
 * The threads of [board] the native feed may show, with the same rules as the Orbin Plus catalog
 * and feed: nothing from a filtered board, or from an NSFW or unknown board while NSFW content is
 * hidden, and no thread matching the permanent filter, the user's thread filters, or, when sticky
 * threads are off, a sticky.
 */
internal fun nativeFeedThreads(
    board: Board?,
    threads: List<CatalogThread>,
    settings: AppSettings,
): List<CatalogThread> {
    if (board?.isPermanentlyFiltered() == true) return emptyList()
    if (settings.nsfwContentHidden && board?.isNsfw != false) return emptyList()
    val filters = UserContentFilters(threadPatterns = settings.hiddenThreadPatterns)
    return threads.filter { thread ->
        (settings.showStickyThreads || !thread.stats.isSticky) &&
            !PermanentContentFilter.matchesAny(listOf(thread.originalPost.subject)) &&
            !filters.hidesThread(thread)
    }
}
