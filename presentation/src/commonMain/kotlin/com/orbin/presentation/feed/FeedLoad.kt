package com.orbin.presentation.feed

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.ProviderId
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.domain.feed.BoardFeed
import com.orbin.domain.feed.SubscribedFeedLoader
import com.orbin.presentation.state.PartialFailure
import com.orbin.presentation.state.toUiError
import com.orbin.provider.api.ImageBoardProvider
import kotlinx.coroutines.flow.first

internal data class SiteCatalog(
    val threads: List<CatalogThread>,
    val failures: List<PartialFailure>,
    val selectedBoards: Int,
    val boards: List<BoardFeed> = emptyList(),
)

internal fun selectBoards(
    boards: List<Board>,
    subscribed: Set<BoardId>,
    starred: Set<BoardId>,
    target: FeedTarget,
    siteId: ProviderId,
): List<Board> {
    val visible = boards.filterNot { it.isPermanentlyFiltered() }
    val chosen =
        when (target) {
            FeedTarget.Home -> visible.filter { it.id in subscribed }
            FeedTarget.Starred -> visible.filter { it.id in starred }
            FeedTarget.All -> visible
            is FeedTarget.Board ->
                if (target.providerId == siteId) visible.filter { it.id == target.boardId } else emptyList()
        }
    return chosen.sortedBy { it.id.value }
}

/**
 * Loads one site's boards. A board that fails keeps the threads it showed last time.
 * Starred-only boards are not selected for [FeedTarget.Home], and this never writes a follow.
 */
internal suspend fun loadSite(
    site: ImageBoardProvider,
    target: FeedTarget,
    reader: FeedReader,
    previous: List<BoardFeed>?,
): SiteCatalog {
    val id = site.metadata.id
    val selected =
        selectBoards(
            boards = site.getBoards(),
            subscribed = reader.subscribed(id).first(),
            starred = reader.starred(id).first(),
            target = target,
            siteId = id,
        )
    if (selected.isEmpty()) return SiteCatalog(emptyList(), emptyList(), selectedBoards = 0)
    val limits = reader.limits(id, selected.map { it.id }.toSet()).first()
    val errors = mutableListOf<Throwable>()
    val loaded =
        SubscribedFeedLoader().load(
            boards = selected,
            limits = limits,
            onFailure = { _, error -> errors.add(error) },
        ) { board ->
            site.getCatalog(CatalogRequest(provider = id, board = board))
        }
    val merged = SubscribedFeedLoader.withCachedFailures(loaded, previous)
    val failure = errors.firstOrNull()?.let { listOf(siteFailure(site, it)) }.orEmpty()
    return SiteCatalog(
        threads = merged.flatMap { it.threads },
        failures = failure,
        selectedBoards = selected.size,
        boards = merged,
    )
}

internal fun siteFailure(
    site: ImageBoardProvider,
    error: Throwable,
): PartialFailure =
    PartialFailure(
        siteId = site.metadata.id,
        siteName = site.metadata.displayName,
        error = error.toUiError(),
    )

internal fun failedSite(
    site: ImageBoardProvider,
    error: Throwable,
    previous: SiteCatalog?,
): SiteCatalog =
    SiteCatalog(
        threads = previous?.threads.orEmpty(),
        failures = listOf(siteFailure(site, error)),
        selectedBoards = previous?.selectedBoards ?: 0,
        boards = previous?.boards.orEmpty(),
    )
