package com.orbin.ui.boards

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.boards.BoardsData
import com.orbin.presentation.boards.BoardsIntent
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_empty_body
import com.orbin.ui.resources.boards_no_match
import com.orbin.ui.resources.boards_refresh
import com.orbin.ui.resources.boards_search
import com.orbin.ui.resources.boards_site_failed
import com.orbin.ui.resources.boards_title
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** Board directory. State stays in the ViewModel; this only draws and forwards intents. */
@Composable
fun BoardsContent(
    state: ScreenState<BoardsData>,
    onIntent: (BoardsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Column(modifier.fillMaxSize().background(scheme.ground)) {
        BoardsBar(onIntent)
        BoardsSearch(
            query = (state as? ScreenState.Content)?.data?.query.orEmpty(),
            onQuery = { onIntent(BoardsIntent.SetQuery(it)) },
        )
        when (state) {
            ScreenState.Loading -> SkeletonState()
            is ScreenState.Empty ->
                MarkedStatus(
                    title = state.reason.text(),
                    body = stringResource(Res.string.boards_empty_body),
                    mark = LocalMark.Boards,
                )
            is ScreenState.Failed ->
                MarkedStatus(
                    title = state.error.title.text(),
                    body = state.error.detail.text(),
                    mark = LocalMark.Offline,
                    onRetry = { onIntent(BoardsIntent.Retry) },
                )
            is ScreenState.Content -> BoardSections(state, onIntent)
        }
    }
}

@Composable
private fun BoardsBar(onIntent: (BoardsIntent) -> Unit) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val refresh = stringResource(Res.string.boards_refresh)
    Row(
        Modifier.fillMaxWidth().height(OrbinMetrics.TOP_BAR.dp).padding(horizontal = OrbinMetrics.SCREEN.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stringResource(Res.string.boards_title),
            modifier = Modifier.weight(1f),
            style = roles.header.copy(color = scheme.text),
        )
        Box(
            Modifier
                .size(OrbinMetrics.ICON_BUTTON.dp)
                .touchTarget()
                .testTag(BoardTags.REFRESH)
                .semantics { contentDescription = refresh }
                .clickable(role = Role.Button) { onIntent(BoardsIntent.Refresh) },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(text = "↻", style = roles.title.copy(color = scheme.accentText))
        }
    }
}

@Composable
private fun BoardsSearch(
    query: String,
    onQuery: (String) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val label = stringResource(Res.string.boards_search)
    val field = rememberTextFieldState(query)
    val currentQuery by androidx.compose.runtime.rememberUpdatedState(query)
    val currentChange by androidx.compose.runtime.rememberUpdatedState(onQuery)
    androidx.compose.runtime.LaunchedEffect(query) {
        if (field.text.toString() != query) field.edit { replace(0, length, query) }
    }
    androidx.compose.runtime.LaunchedEffect(field) {
        androidx.compose.runtime.snapshotFlow { field.text.toString() }.collect { text ->
            if (text != currentQuery) currentChange(text)
        }
    }
    BasicTextField(
        state = field,
        textStyle = roles.body.copy(color = scheme.text).userText(),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                .heightIn(min = OrbinMetrics.FIELD.dp)
                .touchTarget()
                .testTag(BoardTags.SEARCH)
                .semantics { contentDescription = label }
                .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                .background(scheme.raised)
                .padding(horizontal = OrbinMetrics.SCREEN.dp),
        decorator =
            TextFieldDecorator { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        BasicText(text = label, style = roles.body.copy(color = scheme.muted))
                    }
                    inner()
                }
            },
    )
}

@Composable
private fun BoardSections(
    state: ScreenState.Content<BoardsData>,
    onIntent: (BoardsIntent) -> Unit,
) {
    val data = state.data
    LazyColumn(Modifier.fillMaxSize()) {
        state.partialFailures.forEach { failure ->
            item(key = "fail-${failure.siteId.value}") {
                SiteFailure(failure.siteName, failure.error.notice()) { onIntent(BoardsIntent.Retry) }
            }
        }
        if (data.noMatch) {
            item(key = "none") {
                EmptyState(
                    title = stringResource(Res.string.boards_no_match),
                    body = stringResource(Res.string.boards_search),
                )
            }
        }
        data.sections.forEach { section ->
            item(key = "head-${section.kind}-${section.siteName}") { BoardSectionHeader(section) }
            items(section.rows, key = { "${it.providerId.value}/${it.board.id.value}" }) { row ->
                BoardDirectoryRow(row, onIntent)
            }
        }
    }
}

@Composable
private fun SiteFailure(
    site: String,
    detail: String,
    onRetry: () -> Unit,
) {
    MarkedStatus(
        title = stringResource(Res.string.boards_site_failed, site),
        body = detail,
        mark = LocalMark.Offline,
        onRetry = onRetry,
        modifier = Modifier.testTag(BoardTags.RETRY),
    )
}

private fun UiError.notice(): String {
    val hint = hint?.text()
    val body = "${title.text()} ${detail.text()}"
    return if (hint == null) body else "$body $hint"
}
