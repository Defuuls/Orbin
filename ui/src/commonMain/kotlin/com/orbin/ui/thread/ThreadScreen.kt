package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPane
import com.orbin.ui.chrome.BarAction
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinNewCountPill
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.SearchFocus
import com.orbin.ui.keyboard.bindSearchFocus
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_jump_previous
import com.orbin.ui.resources.thread_refresh
import com.orbin.ui.resources.thread_search
import com.orbin.ui.resources.ui_back
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme
import org.jetbrains.compose.resources.stringResource

/**
 * Scroll kept by a host whose pane is taken down and put back, such as the catalog beside a thread.
 * Absent on the full-screen thread, which keeps its own list.
 */
val LocalRetainedThreadList = staticCompositionLocalOf<LazyListState?> { null }

/**
 * The Thread screen. Stateless: the ViewModel owns the state, and this draws it.
 * A media tap reports [ThreadIntent.OpenMedia]; the host opens the existing viewer.
 * One https video plays inline when the host sets [LocalInlineVideo]. Files is a separate layout.
 */
@Composable
fun ThreadScreen(
    state: ScreenState<ThreadContent>,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
    belowFailure: (@Composable () -> Unit)? = null,
    threadTabsBar: (@Composable () -> Unit)? = null,
    initialPostId: Long? = null,
    onInitialPostConsumed: () -> Unit = {},
    mediaScrollIndex: Int? = null,
    onMediaScrollConsumed: () -> Unit = {},
) {
    val scheme = LocalScheme.current
    val intent = rememberUpdatedState(onIntent)
    val search = remember { SearchFocus() }
    val sink =
        remember {
            ShortcutSink(
                onMove = { forward, _ -> intent.value(ThreadIntent.SelectAdjacent(forward)) },
                onRefresh = { intent.value(ThreadIntent.Refresh) },
                onFocusSearch = { search.focus() },
                onCloseDetail = { intent.value(ThreadIntent.Close) },
                onBack = { intent.value(ThreadIntent.Close) },
            )
        }
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier) {
        ThreadFrame(
            state,
            onIntent,
            search,
            scheme,
            belowFailure,
            threadTabsBar,
            initialPostId,
            onInitialPostConsumed,
            mediaScrollIndex,
            onMediaScrollConsumed,
        )
    }
}

@Composable
private fun ThreadFrame(
    state: ScreenState<ThreadContent>,
    onIntent: (ThreadIntent) -> Unit,
    search: SearchFocus,
    scheme: UiScheme,
    belowFailure: (@Composable () -> Unit)?,
    threadTabsBar: (@Composable () -> Unit)?,
    initialPostId: Long?,
    onInitialPostConsumed: () -> Unit,
    mediaScrollIndex: Int?,
    onMediaScrollConsumed: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(scheme.ground)) {
        when (state) {
            ScreenState.Loading -> SkeletonState()
            is ScreenState.Empty ->
                EmptyState(title = stringResource(Res.string.ui_empty_title), body = state.reason.text())
            is ScreenState.Failed ->
                Column(Modifier.fillMaxSize()) {
                    ErrorState(
                        message =
                            errorCopy(
                                state.error.title.text(),
                                state.error.detail.text(),
                                state.error.hint?.text(),
                            ),
                        onRetry = { onIntent(ThreadIntent.Retry) },
                    )
                    if (belowFailure != null) belowFailure()
                }
            is ScreenState.Content -> {
                ThreadFocus(
                    state.data,
                    onIntent,
                    initialPostId,
                    onInitialPostConsumed,
                    mediaScrollIndex,
                    onMediaScrollConsumed,
                )
                ThreadContent(state.data, onIntent, search, threadTabsBar)
            }
        }
    }
}

@Composable
private fun ThreadContent(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    search: SearchFocus,
    threadTabsBar: (@Composable () -> Unit)?,
) {
    val inline = rememberThreadInlineState()
    CompositionLocalProvider(
        LocalThreadPlayback provides content.playback,
        LocalThreadInline provides inline,
    ) {
        ThreadBody(content, onIntent, search, threadTabsBar)
    }
}

@Composable
private fun ThreadBody(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    search: SearchFocus,
    threadTabsBar: (@Composable () -> Unit)?,
) {
    val list = LocalRetainedThreadList.current ?: rememberLazyListState()
    val reduceMotion = LocalReduceMotion.current
    val posts by rememberUpdatedState(content.posts)
    val report by rememberUpdatedState(onIntent)
    val showingPosts = content.pane == ThreadPane.Posts
    LaunchedEffect(list, showingPosts) {
        if (!showingPosts) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { it.index } }.collect { indexes ->
            val first = indexes.firstOrNull()?.let { posts.getOrNull(it) }
            if (first != null) report(ThreadIntent.SaveAnchor(first.id))
            indexes.forEach { index -> posts.getOrNull(index)?.let { report(ThreadIntent.MarkSeen(it.id)) } }
        }
    }
    LaunchedEffect(content.highlightId, showingPosts) {
        if (!showingPosts) return@LaunchedEffect
        val id = content.highlightId ?: return@LaunchedEffect
        val index = content.posts.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        if (reduceMotion) list.scrollToItem(index) else list.animateScrollToItem(index)
    }
    Column(Modifier.fillMaxSize()) {
        ThreadBar(content, onIntent, search)
        threadTabsBar?.invoke()
        val notice = content.notice
        if (notice != null) {
            BasicText(
                text = notice,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(ThreadTags.NOTICE)
                        .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
                style = LocalTextRoles.current.body.copy(color = LocalScheme.current.text),
            )
        }
        val refreshError = content.refreshError
        if (refreshError != null) {
            RefreshError(refreshError.title.text(), onIntent)
        }
        if (showingPosts) {
            PostsList(content, onIntent, list)
        } else {
            ThreadFiles(content, onIntent, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun ColumnScope.PostsList(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    list: LazyListState,
) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag(ThreadTags.LIST),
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
                    title = content.title,
                )
            }
        }
        val preview = content.preview
        if (preview != null) {
            ThreadPreview(
                preview,
                onIntent,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (OrbinMetrics.ICON_BUTTON + OrbinMetrics.SCREEN).dp),
            )
        }
        val edge = if (content.jumpAtStart) Alignment.BottomStart else Alignment.BottomEnd
        JumpControls(
            newCount = content.newCount,
            onIntent = onIntent,
            modifier = Modifier.align(edge).padding(OrbinMetrics.SCREEN.dp),
        )
    }
}

@Composable
private fun ThreadBar(
    content: ThreadContent,
    onIntent: (ThreadIntent) -> Unit,
    search: SearchFocus,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val searchLabel = stringResource(Res.string.thread_search)
    Column(Modifier.fillMaxWidth().background(scheme.surface)) {
        OrbinTopBar(
            title = content.title,
            back =
                BarAction(
                    icon = OrbinIcons.Back,
                    label = stringResource(Res.string.ui_back),
                    tag = ThreadTags.BACK,
                    onClick = { onIntent(ThreadIntent.Close) },
                ),
            actions =
                listOf(
                    BarAction(
                        icon = OrbinIcons.Refresh,
                        label = stringResource(Res.string.thread_refresh),
                        tag = ThreadTags.REFRESH,
                        onClick = { onIntent(ThreadIntent.Refresh) },
                    ),
                ),
            overflow = ThreadOverflow(content, onIntent),
            overflowTag = ThreadTags.MORE,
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
            textStyle = roles.body.copy(color = scheme.text).userText(),
            cursorBrush = SolidColor(scheme.accentText),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp)
                    .testTag(ThreadTags.SEARCH)
                    .bindSearchFocus(search)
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
        BasicText(
            text = stringResource(Res.string.ui_try_again),
            modifier =
                Modifier
                    .testTag(ThreadTags.RETRY)
                    .touchTarget()
                    .clickable(role = Role.Button) { onIntent(ThreadIntent.Retry) }
                    .padding(horizontal = OrbinMetrics.TIGHT.dp),
            style = LocalTextRoles.current.label.copy(color = scheme.accentText),
        )
    }
}

@Composable
private fun JumpControls(
    newCount: Int,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val previous = stringResource(Res.string.thread_jump_previous)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        OrbinNewCountPill(count = newCount, onClick = { onIntent(ThreadIntent.JumpNext) })
        OrbinIconButton(
            icon = OrbinIcons.Previous,
            label = previous,
            onClick = { onIntent(ThreadIntent.JumpPrevious) },
            modifier = Modifier.testTag(ThreadTags.JUMP_PREVIOUS),
        )
    }
}

private fun errorCopy(
    title: String,
    detail: String,
    hint: String?,
): String = listOfNotNull(title, detail, hint).joinToString(separator = "\n")
