package com.orbin.presentation.search

import com.orbin.core.model.Board
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SearchResult
import com.orbin.presentation.copy.MessageKey
import com.orbin.provider.api.WebSearchHit

internal data class SearchTarget(
    val provider: ProviderId,
    val providerName: String,
    val board: Board,
)

internal fun SearchContent.prepared(): SearchContent {
    val visible =
        if (selectedSource == null) {
            matches
        } else {
            matches.filter { it.providerId == selectedSource }
        }
    return copy(rows = visible, chips = chipsFor(this), notice = phase.notice())
}

private fun chipsFor(content: SearchContent): List<SearchChip> {
    val scopes =
        buildList {
            add(
                scopeChip(
                    SearchChipIds.FOLLOWED,
                    SearchChipKind.SCOPE_FOLLOWED,
                    content.scope == SearchScopeChoice.FOLLOWED,
                ),
            )
            if (content.webOffered) {
                add(scopeChip(SearchChipIds.WEB, SearchChipKind.SCOPE_WEB, content.scope == SearchScopeChoice.WEB))
            }
        }
    val sources = content.matches.map { it.providerId to it.providerLabel }.distinctBy { it.first }
    val sourceChips =
        if (content.scope == SearchScopeChoice.FOLLOWED && sources.size > 1) {
            listOf(
                SearchChip(SearchChipIds.ALL, SearchChipKind.SOURCE_ALL, "", content.selectedSource == null),
            ) +
                sources.map { (id, label) ->
                    SearchChip(id, SearchChipKind.SOURCE, label, content.selectedSource == id)
                }
        } else {
            emptyList()
        }
    val recents =
        if (content.phase == SearchResultsPhase.IDLE) {
            content.recentQueries.map { text ->
                SearchChip(text, SearchChipKind.RECENT, text, selected = false)
            }
        } else {
            emptyList()
        }
    return scopes + sourceChips + recents
}

private fun scopeChip(
    id: String,
    kind: SearchChipKind,
    selected: Boolean,
): SearchChip = SearchChip(id, kind, "", selected)

private fun SearchResultsPhase.notice(): MessageKey =
    when (this) {
        SearchResultsPhase.IDLE -> MessageKey.SEARCH_IDLE_TITLE
        SearchResultsPhase.NO_BOARDS -> MessageKey.SEARCH_FOLLOW_TITLE
        SearchResultsPhase.NO_MATCHES -> MessageKey.SEARCH_NO_MATCHES_TITLE
        SearchResultsPhase.HITS -> MessageKey.SEARCH_IDLE_TITLE
        SearchResultsPhase.FAILED -> MessageKey.ERROR_UNKNOWN_TITLE
        SearchResultsPhase.WEB_BLOCKED -> MessageKey.SEARCH_WEB_BLOCKED_TITLE
    }

internal fun SearchResult.toHit(providerName: String): SearchHit =
    SearchHit(
        id = "${key.provider.value}/${key.board.value}/${key.thread.value}",
        providerId = key.provider.value,
        providerLabel = providerName,
        board = key.board.value,
        thread = key.thread.value,
        post = matchedPost.value,
        title = title,
        snippet = snippet,
        thumbnailUrl = thumbnailUrl,
    )

internal fun WebSearchHit.toHit(providerName: String): SearchHit {
    val key = link.key
    val post = link.post?.value ?: key.thread.value
    val title = subject.ifBlank { comment.substringBefore('\n').ifBlank { "/${key.board.value}/" } }
    return SearchHit(
        id = "${key.provider.value}/${key.board.value}/${key.thread.value}/$post",
        providerId = key.provider.value,
        providerLabel = providerName,
        board = key.board.value,
        thread = key.thread.value,
        post = post,
        title = title,
        snippet = comment,
        thumbnailUrl = null,
    )
}
