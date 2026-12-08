package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_back
import com.orbin.ui.resources.thread_jump_new
import com.orbin.ui.resources.thread_jump_previous
import com.orbin.ui.resources.thread_more
import com.orbin.ui.resources.thread_new_count
import com.orbin.ui.resources.thread_refresh
import com.orbin.ui.resources.thread_search
import com.orbin.ui.resources.thread_select
import com.orbin.ui.resources.thread_select_on
import com.orbin.ui.resources.ui_empty_title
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
            is ScreenState.Empty ->
                EmptyState(title = stringResource(Res.string.ui_empty_title), body = state.reason.text())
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
    val posts by rememberUpdatedState(content.posts)
    val report by rememberUpdatedState(onIntent)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { it.index } }.collect { indexes ->
            val first = indexes.firstOrNull()?.let { posts.getOrNull(it) }
            if (first != null) report(ThreadIntent.SaveAnchor(first.id))
            indexes.forEach { index -> posts.getOrNull(index)?.let { report(ThreadIntent.MarkSeen(it.id)) } }
        }
    }
    LaunchedEffect(content.highlightId) {
        val id = content.highlightId ?: return@LaunchedEffect
        val index = content.posts.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        if (reduceMotion) list.scrollToItem(index) else list.animateScrollToItem(index)
    }
    Column(Modifier.fillMaxSize()) {
        ThreadBar(content, onIntent)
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
    val select = stringResource(if (content.textSelect) Res.string.thread_select_on else Res.string.thread_select)
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(scheme.surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = OrbinMetrics.TOP_BAR.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThreadIconButton(
                icon = ThreadIcons.Back,
                label = stringResource(Res.string.thread_back),
                tint = scheme.text,
                onClick = { onIntent(ThreadIntent.Close) },
                modifier = Modifier.testTag(ThreadTags.BACK),
            )
            BasicText(
                text = content.title,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = roles.label.copy(color = scheme.text).userText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ThreadIconButton(
                icon = ThreadIcons.Refresh,
                label = stringResource(Res.string.thread_refresh),
                tint = scheme.text,
                onClick = { onIntent(ThreadIntent.Refresh) },
                modifier = Modifier.testTag(ThreadTags.REFRESH),
            )
            Box {
                ThreadIconButton(
                    icon = ThreadIcons.Overflow,
                    label = stringResource(Res.string.thread_more),
                    tint = scheme.text,
                    onClick = { menu = !menu },
                    modifier = Modifier.testTag(ThreadTags.MORE),
                )
                if (menu) {
                    BasicText(
                        text = select,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = OrbinMetrics.ICON_BUTTON.dp)
                                .testTag(ThreadTags.SELECT)
                                .background(scheme.raised)
                                .clickable(role = Role.Button) {
                                    menu = false
                                    onIntent(ThreadIntent.ToggleTextSelect)
                                }.padding(OrbinMetrics.INSET.dp),
                        style = roles.label.copy(color = scheme.text),
                    )
                }
            }
        }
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
    val previous = stringResource(Res.string.thread_jump_previous)
    val jumpLabel = stringResource(Res.string.thread_jump_new)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        if (newCount > 0) {
            val count = pluralStringResource(Res.plurals.thread_new_count, newCount, newCount)
            Box(
                Modifier
                    .testTag(ThreadTags.NEW_COUNT)
                    .semantics { contentDescription = count },
            ) {
                Box(
                    Modifier
                        .testTag(ThreadTags.JUMP_NEXT)
                        .sizeIn(minWidth = JUMP_TOUCH.dp, minHeight = JUMP_TOUCH.dp)
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = jumpLabel,
                            onClick = { onIntent(ThreadIntent.JumpNext) },
                            onLongClick = { onIntent(ThreadIntent.JumpPrevious) },
                            onLongClickLabel = previous,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .heightIn(min = JUMP_PILL_MIN.dp)
                            .background(scheme.accent.fill, RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                            .padding(horizontal = OrbinMetrics.INSET.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = count,
                            style =
                                LocalTextRoles.current.label.copy(
                                    color = scheme.accent.onFill,
                                    fontWeight = FontWeight.W700,
                                ),
                        )
                    }
                }
            }
        }
        ThreadIconButton(
            icon = ThreadIcons.Previous,
            label = previous,
            tint = scheme.text,
            onClick = { onIntent(ThreadIntent.JumpPrevious) },
            modifier = Modifier.testTag(ThreadTags.JUMP_PREVIOUS),
        )
    }
}

private const val JUMP_PILL_MIN = 32
private const val JUMP_TOUCH = 48

private fun errorCopy(
    title: String,
    detail: String,
    hint: String?,
): String = listOfNotNull(title, detail, hint).joinToString(separator = "\n")
