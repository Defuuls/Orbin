package com.orbin.data.provider

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.SearchQuery
import com.orbin.core.model.SearchResult
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.domain.filter.ContentPolicy
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderCapabilities
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.ProviderMetadata

/**
 * Applies the built-in content filter ([ContentPolicy]) to everything [delegate] returns, before
 * any screen sees it. Screens keep their own checks; this makes the filter hold for every engine
 * and every site, including sites the reader adds, even where a screen forgets.
 *
 * - Boards the filter catches are left out, and their catalog is empty.
 * - Catalog threads it catches are left out.
 * - A thread on a caught board, or whose opening post is caught, fails with [ProviderException.Blocked].
 * - In any other thread, the replies it catches are removed.
 * - Search hits it catches are left out.
 */
class ContentPolicyProvider(
    private val delegate: ImageBoardProvider,
) : ImageBoardProvider {
    override val metadata: ProviderMetadata get() = delegate.metadata
    override val capabilities: ProviderCapabilities get() = delegate.capabilities

    override suspend fun getBoards(): List<Board> = ContentPolicy.visibleBoards(delegate.getBoards())

    override suspend fun getCatalog(request: CatalogRequest): List<CatalogThread> =
        if (request.board.isBlockedBoard()) emptyList() else ContentPolicy.visibleCatalog(delegate.getCatalog(request))

    override suspend fun getThread(
        board: BoardId,
        thread: ThreadId,
    ): Thread {
        if (board.isBlockedBoard()) throw ProviderException.Blocked()
        return ContentPolicy.visibleThread(delegate.getThread(board, thread)) ?: throw ProviderException.Blocked()
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> =
        delegate.search(query).filterNot {
            it.isPermanentlyFiltered()
        }

    /** A board whose code alone is caught; its title and description are checked with the board list. */
    private fun BoardId.isBlockedBoard(): Boolean = PermanentContentFilter.matches(value)
}
