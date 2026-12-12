package com.orbin.feature.search

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.viewinterop.AndroidView
import com.orbin.core.model.Board
import com.orbin.data.search.RetainedSearchBrowser
import com.orbin.domain.link.LinkPolicy
import com.orbin.uinext.screens.SearchRow
import com.orbin.uinext.screens.SearchState
import com.orbin.uinext.screens.WebSearchResultsPane
import kotlinx.coroutines.delay

/** The owning ViewModel retains both results and the actual native verification page across Back. */
@Composable
internal fun FourchanWebSearch(
    query: String,
    browser: RetainedSearchBrowser,
    boards: List<Board>,
    onOpenThread: (String, String, Long, String) -> Unit,
    onOpenPost: ((String, String, Long, Long, String) -> Unit)? = null,
) {
    val session = browser.session
    val provider = session.provider
    val uriHandler = LocalUriHandler.current
    val state by session.state.collectAsState()
    LaunchedEffect(session, query) {
        if (query.isNotBlank() &&
            query != session.state.value.query
        ) {
            session.search(query)
        }
    }
    LaunchedEffect(state.requestUrl, state.requestId, state.loading) {
        if (state.loading) {
            delay(FOURCHAN_SEARCH_TIMEOUT_MILLIS)
            session.fail(state.requestUrl, "4chan search timed out. Retry the search.", state.requestId)
        }
    }
    val rows =
        state.hits.map { hit ->
            val key = hit.link.key
            SearchRow(
                "${key.provider.value}/${key.board.value}/${key.thread.value}/${hit.link.post?.value ?: 0}",
                hit.subject.ifBlank { "No. ${hit.link.key.thread.value}" },
                "${provider.displayName} · /${hit.link.key.board.value}/",
                hit.comment,
            )
        }
    val hits = rows.zip(state.hits).associate { it.first.id to it.second }
    val presentation =
        when {
            state.query.isBlank() -> SearchState.Idle
            rows.isNotEmpty() -> SearchState.Results(rows)
            state.error != null -> SearchState.Error(state.error!!)
            state.loading || state.verifying -> SearchState.Loading
            boards.isEmpty() ->
                SearchState.Error(
                    "Site metadata is unavailable. Open Boards to refresh it, then retry.",
                )
            else -> SearchState.Results(rows)
        }
    WebSearchResultsPane(
        state = presentation,
        onOpen = { row ->
            hits[row.id]?.let { hit ->
                val key = hit.link.key
                val post = hit.link.post
                if (post != null &&
                    onOpenPost != null
                ) {
                    onOpenPost(key.provider.value, key.board.value, key.thread.value, post.value, row.title)
                } else {
                    onOpenThread(key.provider.value, key.board.value, key.thread.value, row.title)
                }
            }
        },
        onRetry = session::retry,
        verifying = state.verifying,
        canLoadMore = state.nextOffset != null && !state.loading,
        onLoadMore = session::more,
        error = state.error,
        onOpenBrowser =
            state.requestUrl
                ?.let(LinkPolicy::sanitize)
                ?.let { url -> { uriHandler.openUri(url) } },
    ) { modifier ->
        AndroidView(modifier = modifier, factory = {
            (browser.view.parent as? ViewGroup)?.removeView(browser.view)
            browser.view
        })
    }
}

private const val FOURCHAN_SEARCH_TIMEOUT_MILLIS = 25_000L
