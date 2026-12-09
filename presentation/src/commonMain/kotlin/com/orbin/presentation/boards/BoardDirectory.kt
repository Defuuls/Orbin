package com.orbin.presentation.boards

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.PartialFailure
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError

/** One board as the directory shows it. The same code on two sites stays two rows. */
data class BoardRow(
    val providerId: ProviderId,
    val siteName: String,
    val baseUrl: String,
    val board: Board,
    val favorite: Boolean,
    val followed: Boolean,
)

enum class BoardSectionKind { Favorites, Followed, Site }

data class BoardSection(
    val kind: BoardSectionKind,
    val siteName: String?,
    val rows: List<BoardRow>,
)

data class BoardsData(
    val query: String,
    val sections: List<BoardSection>,
    val noMatch: Boolean,
    val request: BoardsRequest?,
)

sealed interface BoardsRequest {
    data class Open(
        val providerId: ProviderId,
        val boardId: BoardId,
        val title: String,
    ) : BoardsRequest

    data class Browse(
        val url: String?,
    ) : BoardsRequest
}

sealed interface BoardsIntent {
    data object Refresh : BoardsIntent

    data object Retry : BoardsIntent

    data class SetQuery(
        val query: String,
    ) : BoardsIntent

    data class ToggleFavorite(
        val providerId: ProviderId,
        val boardId: BoardId,
    ) : BoardsIntent

    data class ToggleFollow(
        val providerId: ProviderId,
        val boardId: BoardId,
    ) : BoardsIntent

    data class Open(
        val providerId: ProviderId,
        val boardId: BoardId,
        val title: String,
    ) : BoardsIntent

    data class OpenInBrowser(
        val providerId: ProviderId,
        val boardId: BoardId,
    ) : BoardsIntent

    data object ConsumeRequest : BoardsIntent
}

data class Membership(
    val favorite: Set<BoardId> = emptySet(),
    val followed: Set<BoardId> = emptySet(),
)

/** One site's boards, plus a failure when a refresh failed and a cached list is still shown. */
data class SiteBoardLoad(
    val providerId: ProviderId,
    val siteName: String,
    val baseUrl: String,
    val boards: List<Board>,
    val failure: UiError? = null,
)

private const val FOURCHAN = "fourchan"
private const val FOURCHAN_ROOT = "https://boards.4chan.org"

/** The board's public page. A missing site has no address. Fourchan's pages are not its API host. */
fun boardWebUrl(
    siteId: String?,
    baseUrl: String?,
    boardId: String,
): String? {
    if (siteId == null) return null
    val root =
        if (siteId == FOURCHAN) {
            FOURCHAN_ROOT
        } else {
            baseUrl?.trimEnd('/') ?: return null
        }
    return "$root/$boardId/"
}

fun List<BoardRow>.sortedByCode(): List<BoardRow> =
    sortedWith(
        compareBy<BoardRow, String>(String.CASE_INSENSITIVE_ORDER) { it.board.id.value }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.board.title }
            .thenBy { it.providerId.value },
    )

fun boardSections(rows: List<BoardRow>): List<BoardSection> {
    val favorites = rows.filter { it.favorite }.sortedByCode()
    val followed = rows.filter { it.followed && !it.favorite }.sortedByCode()
    val rest = rows.filter { !it.favorite && !it.followed }
    val bySite =
        rest
            .groupBy { it.siteName }
            .entries
            .sortedBy { it.key.lowercase() }
    return buildList {
        if (favorites.isNotEmpty()) add(BoardSection(BoardSectionKind.Favorites, null, favorites))
        if (followed.isNotEmpty()) add(BoardSection(BoardSectionKind.Followed, null, followed))
        bySite.forEach { (site, siteRows) ->
            add(BoardSection(BoardSectionKind.Site, site, siteRows.sortedByCode()))
        }
    }
}

fun assembleBoards(
    loaded: ScreenState<List<SiteBoardLoad>>,
    membership: Map<ProviderId, Membership>,
    query: String,
    request: BoardsRequest?,
): ScreenState<BoardsData> =
    when (loaded) {
        ScreenState.Loading -> ScreenState.Loading
        is ScreenState.Empty -> loaded
        is ScreenState.Failed -> loaded
        is ScreenState.Content -> assembleContent(loaded, membership, query, request)
    }

private fun assembleContent(
    loaded: ScreenState.Content<List<SiteBoardLoad>>,
    membership: Map<ProviderId, Membership>,
    query: String,
    request: BoardsRequest?,
): ScreenState<BoardsData> {
    val rows =
        loaded.data
            .flatMap { site -> site.rows(membership[site.providerId] ?: Membership()) }
            .filter { it.matches(query) }
    val sections = boardSections(rows)
    val cachedFailures =
        loaded.data.mapNotNull { site ->
            site.failure?.let { error ->
                PartialFailure(site.providerId, site.siteName, error)
            }
        }
    val nothingLoaded = rows.isEmpty() && query.isBlank()
    val nothingFailed = loaded.partialFailures.isEmpty() && cachedFailures.isEmpty()
    if (nothingLoaded && nothingFailed) {
        return ScreenState.Empty(MessageKey.EMPTY_NO_BOARDS)
    }
    return ScreenState.Content(
        data =
            BoardsData(
                query = query,
                sections = sections,
                noMatch = rows.isEmpty() && query.isNotBlank(),
                request = request,
            ),
        refreshing = loaded.refreshing,
        partialFailures = loaded.partialFailures + cachedFailures,
    )
}

private fun SiteBoardLoad.rows(membership: Membership): List<BoardRow> =
    boards.map { board ->
        BoardRow(
            providerId = providerId,
            siteName = siteName,
            baseUrl = baseUrl,
            board = board,
            favorite = board.id in membership.favorite,
            followed = board.id in membership.followed,
        )
    }

private fun BoardRow.matches(query: String): Boolean {
    val terms = query.trim().split(WHITESPACE).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val haystack = "${board.id.value} ${board.title} $siteName"
    return terms.all { haystack.contains(it, ignoreCase = true) }
}

private val WHITESPACE = Regex("\\s+")
