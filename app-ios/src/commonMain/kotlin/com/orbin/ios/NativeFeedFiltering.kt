package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.UserContentFilters
import com.orbin.core.model.isPermanentlyFiltered

/** Whether the native reader may list [board]: a board matching the permanent filter never shows. */
internal fun nativeShowsBoard(board: Board): Boolean = !board.isPermanentlyFiltered()

/**
 * The threads of [board] the native feed may show, with the same rules as the Orbin Plus catalog
 * and feed: nothing from a filtered board, and no thread matching the permanent filter, the user's thread filters, or, when sticky
 * threads are off, a sticky.
 */
internal fun nativeFeedThreads(
    board: Board?,
    threads: List<CatalogThread>,
    settings: AppSettings,
): List<CatalogThread> {
    if (board?.isPermanentlyFiltered() == true) return emptyList()
    val filters = UserContentFilters(threadPatterns = settings.hiddenThreadPatterns)
    return threads.filter { thread ->
        (settings.showStickyThreads || !thread.stats.isSticky) &&
            !PermanentContentFilter.matchesAny(listOf(thread.originalPost.subject)) &&
            !filters.hidesThread(thread)
    }
}
