package com.orbin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.search.SearchContent
import com.orbin.presentation.search.SearchIntent
import com.orbin.presentation.search.SearchResultsPhase
import com.orbin.presentation.search.SearchScopeChoice
import com.orbin.presentation.search.SearchTab
import com.orbin.presentation.state.PartialFailure
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.SearchFocus
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.search_follow_body
import com.orbin.ui.resources.search_follow_title
import com.orbin.ui.resources.search_history_empty_body
import com.orbin.ui.resources.search_history_empty_title
import com.orbin.ui.resources.search_idle_body
import com.orbin.ui.resources.search_idle_title
import com.orbin.ui.resources.search_no_matches_body
import com.orbin.ui.resources.search_no_matches_title
import com.orbin.ui.resources.search_partial
import com.orbin.ui.resources.search_saved_empty_body
import com.orbin.ui.resources.search_saved_empty_title
import com.orbin.ui.resources.search_web_blocked_body
import com.orbin.ui.resources.search_web_blocked_title
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme
import org.jetbrains.compose.resources.stringResource

/**
 * Search. The field is [OrbinMetrics.FIELD] tall. The tab strip is [OrbinMetrics.TABS] tall and
 * its hit area uses the platform minimum. Result-row sizes live only in [SearchResultsLayout].
 */
@Composable
fun SearchScreen(
    state: ScreenState<SearchContent>,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
    webContent: (@Composable () -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val scheme = LocalScheme.current
    val content = (state as? ScreenState.Content)?.data ?: SearchContent()
    val refreshing = state is ScreenState.Loading || (state as? ScreenState.Content)?.refreshing == true
    val partials = (state as? ScreenState.Content)?.partialFailures.orEmpty()
    val intent = rememberUpdatedState(onIntent)
    val back = rememberUpdatedState(onBack)
    val search = remember { SearchFocus() }
    val sink =
        remember {
            ShortcutSink(
                onRefresh = { intent.value(SearchIntent.Submit) },
                onFocusSearch = { search.focus() },
                onBack = { back.value() },
            )
        }
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier) {
        SearchColumn(content, refreshing, partials, onIntent, search, webContent, scheme)
    }
}

@Composable
private fun SearchColumn(
    content: SearchContent,
    refreshing: Boolean,
    partials: List<PartialFailure>,
    onIntent: (SearchIntent) -> Unit,
    search: SearchFocus,
    webContent: (@Composable () -> Unit)?,
    scheme: UiScheme,
) {
    Column(Modifier.fillMaxSize().background(scheme.ground)) {
        SearchQueryRow(
            query = content.query,
            onIntent = onIntent,
            focus = search,
            modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.EDGE.dp),
        )
        SearchTabStrip(
            selected = content.tab,
            onIntent = onIntent,
            modifier = Modifier.padding(top = OrbinMetrics.EDGE.dp),
        )
        if (partials.isNotEmpty() && content.phase != SearchResultsPhase.FAILED) {
            PartialBanner(partials)
        }
        SearchBody(content, refreshing, onIntent, webContent, Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun SearchEmpty(
    title: String,
    body: String,
    modifier: Modifier,
) {
    Column(modifier) {
        StateIcon(
            OrbinIcons.Search,
            Modifier.padding(start = OrbinMetrics.SECTION.dp, top = OrbinMetrics.SECTION.dp),
        )
        EmptyState(title, body)
    }
}

@Composable
private fun PartialBanner(partials: List<PartialFailure>) {
    val scheme = LocalScheme.current
    BasicText(
        stringResource(Res.string.search_partial, searchErrorText(partials.first().error)),
        Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.EDGE.dp),
        style = LocalTextRoles.current.meta.copy(color = scheme.caution),
    )
}

@Composable
private fun SearchBody(
    content: SearchContent,
    refreshing: Boolean,
    onIntent: (SearchIntent) -> Unit,
    webContent: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val showWeb =
        content.tab == SearchTab.RESULTS &&
            content.scope == SearchScopeChoice.WEB &&
            content.phase != SearchResultsPhase.WEB_BLOCKED &&
            webContent != null
    when {
        showWeb -> webContent.invoke()
        content.tab == SearchTab.SAVED -> SavedBody(content, onIntent, modifier)
        content.tab == SearchTab.HISTORY -> HistoryBody(content, onIntent, modifier)
        refreshing && content.rows.isEmpty() -> SkeletonState(modifier)
        else -> ResultsBody(content, onIntent, modifier)
    }
}

@Composable
private fun SavedBody(
    content: SearchContent,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier,
) {
    if (content.saved.isEmpty()) {
        SearchEmpty(
            stringResource(Res.string.search_saved_empty_title),
            stringResource(Res.string.search_saved_empty_body),
            modifier,
        )
    } else {
        SavedSearchList(content.saved, onIntent, modifier)
    }
}

@Composable
private fun HistoryBody(
    content: SearchContent,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier,
) {
    if (content.recentQueries.isEmpty()) {
        SearchEmpty(
            stringResource(Res.string.search_history_empty_title),
            stringResource(Res.string.search_history_empty_body),
            modifier,
        )
    } else {
        HistoryList(content.recentQueries, onIntent, modifier)
    }
}

@Composable
private fun ResultsBody(
    content: SearchContent,
    onIntent: (SearchIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (content.phase) {
        SearchResultsPhase.IDLE ->
            SearchEmpty(
                stringResource(Res.string.search_idle_title),
                stringResource(Res.string.search_idle_body),
                modifier,
            )
        SearchResultsPhase.NO_BOARDS ->
            SearchEmpty(
                stringResource(Res.string.search_follow_title),
                stringResource(Res.string.search_follow_body),
                modifier,
            )
        SearchResultsPhase.NO_MATCHES ->
            SearchEmpty(
                stringResource(Res.string.search_no_matches_title),
                stringResource(Res.string.search_no_matches_body),
                modifier,
            )
        SearchResultsPhase.WEB_BLOCKED ->
            SearchEmpty(
                stringResource(Res.string.search_web_blocked_title),
                stringResource(Res.string.search_web_blocked_body),
                modifier,
            )
        SearchResultsPhase.FAILED ->
            ErrorState(
                title = searchErrorTitle(content.failure),
                body = searchErrorBody(content.failure),
                onRetry = { onIntent(SearchIntent.Retry) },
                icon = OrbinIcons.NoConnection,
                modifier = modifier,
            )
        SearchResultsPhase.HITS ->
            if (content.rows.isEmpty()) {
                SearchEmpty(
                    stringResource(Res.string.search_no_matches_title),
                    stringResource(Res.string.search_no_matches_body),
                    modifier,
                )
            } else {
                SearchResultList(content.rows, content.saved, onIntent, modifier)
            }
    }
}
