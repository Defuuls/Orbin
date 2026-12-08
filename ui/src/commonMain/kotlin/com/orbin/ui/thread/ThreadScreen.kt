package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_back
import com.orbin.ui.resources.thread_jump_next
import com.orbin.ui.resources.thread_jump_previous
import com.orbin.ui.resources.thread_new_count
import com.orbin.ui.resources.thread_refresh
import com.orbin.ui.resources.thread_search
import com.orbin.ui.resources.thread_select
import com.orbin.ui.resources.thread_select_on
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Thread screen. Stateless: the ViewModel owns the state, and this draws it.
 * A media tap reports [ThreadIntent.OpenMedia]; the host opens the existing viewer.
 */
@Composable
fun ThreadScreen(
    state: ScreenState<ThreadContent>,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(modifier.fillMaxSize().background(scheme.ground)) {
        when (state) {
            ScreenState.Loading -> SkeletonState()
            is ScreenState.Empty -> EmptyState(title = state.reason.text(), body = state.reason.text())
            is ScreenState.Failed ->
                ErrorState(
                    message = errorCopy(state.error.title.text(), state.error.detail.text(), state.error.hint?.text()),
                    onRetry = { onIntent(ThreadIntent.Retry) },
                )
            is ScreenState.Content -> ThreadContent(state.data, onIntent)
        }
    }
}

@Composable
private fun ThreadContent(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
) {
    val list = rememberLazyListState()
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(content.highlightId) {
        val id = content.highlightId ?: return@LaunchedEffect
        val index = content.posts.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        if (reduceMotion) list.scrollToItem(index) else list.animateScrollToItem(index)
    }
    Column(Modifier.fillMaxSize()) {
        ThreadBar(content, onIntent)
        val refreshError = content.refreshError
        if (refreshError != null) {
            RefreshError(refreshError.title.text(), onIntent)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    androidx.compose.foundation.layout.PaddingValues(
                        bottom = (OrbinMetrics.ICON_BUTTON + OrbinMetrics.SCREEN).dp,
                    ),
            ) {
                items(content.posts, key = { it.id }, contentType = { "post" }) { post ->
                    ThreadReply(
                        post = post,
                        textSelect = content.textSelect,
                        highlighted = post.id == content.highlightId,
                        onIntent = onIntent,
                    )
                }
            }
            JumpControls(
                newCount = content.newCount,
                onIntent = onIntent,
                modifier = Modifier.align(Alignment.BottomEnd).padding(OrbinMetrics.SCREEN.dp),
            )
        }
    }
}

@Composable
private fun ThreadBar(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val searchLabel = stringResource(Res.string.thread_search)
    Column(
        Modifier.fillMaxWidth().background(scheme.surface).padding(horizontal = OrbinMetrics.EDGE.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        FlowRow {
            BarButton(stringResource(Res.string.thread_back), ThreadTags.BACK) {
                onIntent(ThreadIntent.Close)
            }
            BarButton(stringResource(Res.string.thread_refresh), ThreadTags.REFRESH) { onIntent(ThreadIntent.Refresh) }
            val select =
                stringResource(if (content.textSelect) Res.string.thread_select_on else Res.string.thread_select)
            BarButton(select, ThreadTags.SELECT) { onIntent(ThreadIntent.ToggleTextSelect) }
        }
        BasicText(
            text = content.title,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
            style = roles.header.copy(color = scheme.text),
        )
        val query = rememberTextFieldState(content.search)
        val latestQuery by rememberUpdatedState(content.search)
        val latestIntent by rememberUpdatedState(onIntent)
        LaunchedEffect(query) {
            snapshotFlow { query.text.toString() }.collect { text ->
                if (text != latestQuery) latestIntent(ThreadIntent.Search(text))
            }
        }
        BasicTextField(
            state = query,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = roles.body.copy(color = scheme.text),
            cursorBrush = SolidColor(scheme.accentText),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = OrbinMetrics.TIGHT.dp)
                    .testTag(ThreadTags.SEARCH)
                    .semantics { contentDescription = searchLabel },
            decorator = { inner ->
                Box(Modifier.padding(horizontal = OrbinMetrics.INSET.dp, vertical = OrbinMetrics.TIGHT.dp)) {
                    if (query.text.isEmpty()) {
                        BasicText(text = searchLabel, style = roles.body.copy(color = scheme.muted))
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
private fun BarButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    val scheme = LocalScheme.current
    BasicText(
        text = label,
        modifier =
            Modifier
                .testTag(tag)
                .touchTarget()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = OrbinMetrics.TIGHT.dp),
        style = LocalTextRoles.current.label.copy(color = scheme.accentText),
    )
}

@Composable
private fun RefreshError(
    title: String,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(ThreadTags.ERROR)
            .padding(OrbinMetrics.INSET.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = title, style = LocalTextRoles.current.body.copy(color = scheme.danger))
        BarButton(stringResource(Res.string.ui_try_again), ThreadTags.RETRY) { onIntent(ThreadIntent.Retry) }
    }
}

@Composable
private fun JumpControls(
    newCount: Int,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val next = stringResource(Res.string.thread_jump_next)
    val previous = stringResource(Res.string.thread_jump_previous)
    Column(
        modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        if (newCount > 0) {
            BasicText(
                text = pluralStringResource(Res.plurals.thread_new_count, newCount, newCount),
                modifier =
                    Modifier
                        .testTag(ThreadTags.NEW_COUNT)
                        .touchTarget()
                        .background(scheme.raised, RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                        .clickable(role = Role.Button) { onIntent(ThreadIntent.JumpNext) }
                        .padding(horizontal = OrbinMetrics.INSET.dp),
                style = LocalTextRoles.current.label.copy(color = scheme.live),
            )
        }
        BasicText(
            text = next,
            modifier =
                Modifier
                    .testTag(ThreadTags.JUMP_NEXT)
                    .touchTarget()
                    .background(scheme.accent.fill, RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { onIntent(ThreadIntent.JumpNext) },
                        onLongClick = { onIntent(ThreadIntent.JumpPrevious) },
                    ).padding(horizontal = OrbinMetrics.INSET.dp),
            style = LocalTextRoles.current.label.copy(color = scheme.accent.onFill),
        )
        BasicText(
            text = previous,
            modifier =
                Modifier
                    .testTag(ThreadTags.JUMP_PREVIOUS)
                    .touchTarget()
                    .background(scheme.raised, RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .clickable(role = Role.Button) { onIntent(ThreadIntent.JumpPrevious) }
                    .padding(horizontal = OrbinMetrics.INSET.dp),
            style = LocalTextRoles.current.label.copy(color = scheme.text),
        )
    }
}

private fun errorCopy(
    title: String,
    detail: String,
    hint: String?,
): String = listOfNotNull(title, detail, hint).joinToString(separator = "\n")
