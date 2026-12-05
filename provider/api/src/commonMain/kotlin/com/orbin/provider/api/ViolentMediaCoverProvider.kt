package com.orbin.provider.api

import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ViolentMediaCover
import com.orbin.core.model.withViolentMediaCovered

/**
 * Spoiler-covers the media of posts labelled as violent ([com.orbin.core.model.ViolentMediaCover])
 * while [enabled] says so, in every catalog and thread the provider returns.
 *
 * Doing it at this seam means every surface that draws a thumbnail — feed, catalog, thread,
 * gallery, media wall — shows the cover it already draws for a spoilered file, and the feed's
 * no-autoplay-for-spoilers rule applies too, without any of them knowing this exists.
 */
class ViolentMediaCoverProvider(
    private val delegate: ImageBoardProvider,
    private val enabled: suspend () -> Boolean,
) : ImageBoardProvider by delegate {
    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> {
        val catalog = delegate.getCatalog(request)
        val cover = enabled()
        return catalog.map { it.withViolentMediaCovered(cover) }
    }

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread {
        val loaded = delegate.getThread(board, thread)
        return loaded.withViolentMediaCovered(enabled())
    }

    /**
     * A search result carries only a thumbnail, with no file to spoiler, so a labelled result
     * shows none, as the NSFW cover does for NSFW boards. The text still shows and opens the
     * thread, where the media waits behind the usual cover.
     */
    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val results = delegate.search(query)
        if (!enabled()) return results
        return results.map { result ->
            if (ViolentMediaCover.matches(result.title) || ViolentMediaCover.matches(result.snippet)) {
                result.copy(thumbnailUrl = null)
            } else {
                result
            }
        }
    }
}
