package com.orbin.ui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.OrbinNewCountPill
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalReduceMotion
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Home and board feeds. The caller supplies [OrbinTheme](com.orbin.ui.theme.OrbinTheme).
 * Card sizes live in [FeedCardMetrics].
 */
@Composable
fun FeedScreen(
    state: ScreenState<FeedContent>,
    onIntent: (FeedIntent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    renderer: MediaRenderer = LocalMediaRenderer.current,
    showImmersive: Boolean = ScreenFlags.IMMERSIVE,
) {
    val intent = rememberUpdatedState(onIntent)
    val back = rememberUpdatedState(onBack)
    val sink =
        remember {
            ShortcutSink(
                onMove = { forward, beside -> intent.value(FeedIntent.MoveSelection(forward, beside)) },
                onRefresh = { intent.value(FeedIntent.Refresh) },
                onBack = { back.value() },
            )
        }
    KeyboardShortcuts(onShortcut = sink::perform, modifier = modifier) {
        when (state) {
            ScreenState.Loading -> SkeletonState(Modifier.fillMaxSize())
            is ScreenState.Empty ->
                Column(Modifier.fillMaxSize().padding(OrbinMetrics.SECTION.dp)) {
                    EmptyState(stringResource(Res.string.ui_empty_title), state.reason.text())
                    if (state.reason == MessageKey.EMPTY_CHOOSE_BOARDS) {
                        ChooseBoardsButton { onIntent(FeedIntent.ChooseBoards) }
                    }
                }
            is ScreenState.Failed ->
                ErrorState(
                    message = listOfNotNull(state.error.detail.text(), state.error.hint?.text()).joinToString("\n"),
                    onRetry = { onIntent(FeedIntent.Refresh) },
                    modifier = Modifier.fillMaxSize(),
                )
            is ScreenState.Content ->
                FeedLoaded(state, onIntent, Modifier.fillMaxSize(), renderer, showImmersive)
        }
    }
}

@Composable
private fun FeedLoaded(
    state: ScreenState.Content<FeedContent>,
    onIntent: (FeedIntent) -> Unit,
    modifier: Modifier,
    renderer: MediaRenderer,
    showImmersive: Boolean,
) {
    val content = state.data
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(content.scrollToken) {
        if (content.scrollToken > 0) {
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
        }
    }
    LaunchedEffect(content.focusToken, content.layout) {
        val index = content.posts.indexOfFirst { it.id == content.focusId }
        if (index < 0) return@LaunchedEffect
        if (content.layout == FeedLayout.Grid) {
            if (reduceMotion) gridState.scrollToItem(index) else gridState.animateScrollToItem(index)
        } else if (reduceMotion) {
            listState.scrollToItem(index)
        } else {
            listState.animateScrollToItem(index)
        }
    }
    val pull = rememberPullRefresh { onIntent(FeedIntent.Refresh) }
    Box(modifier.fillMaxSize().nestedScroll(pull)) {
        Column(Modifier.fillMaxSize()) {
            FeedTopBar(content, state.refreshing, onIntent)
            state.partialFailures.forEach { failure ->
                FailureBanner(failure) { onIntent(FeedIntent.RetrySite(failure.siteId)) }
            }
            HiddenRow(content, onIntent)
            val body = Modifier.weight(1f)
            when (content.layout) {
                FeedLayout.Compact ->
                    FeedList(content.posts, content.revealed, content.focusId, onIntent, listState, body, renderer)
                FeedLayout.Grid ->
                    FeedGrid(content.posts, content.revealed, content.focusId, onIntent, gridState, body, renderer)
                FeedLayout.Card ->
                    FeedCards(content.posts, content.revealed, content.focusId, onIntent, listState, body, renderer)
            }
        }
        if (content.newCount > 0 && content.layout != FeedLayout.Card) {
            OrbinNewCountPill(
                count = content.newCount,
                onClick = { onIntent(FeedIntent.ShowNew) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(OrbinMetrics.SCREEN.dp),
            )
        }
        content.menuPost?.let { post ->
            FeedMenu(post, onIntent, Modifier.align(Alignment.BottomCenter).padding(OrbinMetrics.SCREEN.dp))
        }
        LayoutSheet(content, onIntent, showImmersive)
    }
}

@Composable
private fun rememberPullRefresh(onRefresh: () -> Unit): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { FeedChromeMetrics.pullDistance.dp.toPx() }
    val pulled = remember { mutableFloatStateOf(0f) }
    return remember(threshold, onRefresh) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled.floatValue += available.y
                    if (pulled.floatValue >= threshold) {
                        pulled.floatValue = 0f
                        onRefresh()
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled.floatValue = 0f
                return Velocity.Zero
            }
        }
    }
}
