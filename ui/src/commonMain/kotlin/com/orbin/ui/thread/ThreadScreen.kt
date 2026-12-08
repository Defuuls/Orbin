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
import com.orbin.ui.icon.GlyphButton
import com.orbin.ui.icon.OrbinGlyph
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_back
import com.orbin.ui.resources.thread_jump_previous
import com.orbin.ui.resources.thread_more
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
    var menu by remember { mutableStateOf(false) }
    val select = stringResource(if (content.textSelect) Res.string.thread_select_on else Res.string.thread_select)
    Column(
        Modifier.fillMaxWidth().background(scheme.surface),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(
                glyph = OrbinGlyph.Back,
                label = stringResource(Res.string.thread_back),
                tag = ThreadTags.BACK,
                onClick = { onIntent(ThreadIntent.Close) },
            )
            BasicText(
                text = content.title,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = roles.label.copy(color = scheme.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            GlyphButton(
                glyph = OrbinGlyph.Refresh,
                label = stringResource(Res.string.thread_refresh),
                tag = ThreadTags.REFRESH,
                onClick = { onIntent(ThreadIntent.Refresh) },
            )
            Box {
                GlyphButton(
                    glyph = OrbinGlyph.Overflow,
                    label = stringResource(Res.string.thread_more),
                    tag = ThreadTags.MORE,
                    onClick = { menu = !menu },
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
            textStyle = roles.body.copy(color = scheme.text),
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
    val count = pluralStringResource(Res.plurals.thread_new_count, newCount, newCount)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        Box(Modifier.testTag(ThreadTags.NEW_COUNT)) {
            BasicText(
                text = count,
                modifier =
                    Modifier
                        .testTag(ThreadTags.JUMP_NEXT)
                        .touchTarget()
                        .background(scheme.accent.fill, RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { onIntent(ThreadIntent.JumpNext) },
                            onLongClick = { onIntent(ThreadIntent.JumpPrevious) },
                            onLongClickLabel = previous,
                        ).padding(horizontal = OrbinMetrics.INSET.dp),
                style =
                    LocalTextRoles.current.label.copy(
                        color = scheme.accent.onFill,
                        fontWeight = FontWeight.W700,
                    ),
            )
        }
        GlyphButton(
            glyph = OrbinGlyph.Previous,
            label = previous,
            tag = ThreadTags.JUMP_PREVIOUS,
            onClick = { onIntent(ThreadIntent.JumpPrevious) },
        )
    }
}

private fun errorCopy(
    title: String,
    detail: String,
    hint: String?,
): String = listOfNotNull(title, detail, hint).joinToString(separator = "\n")
