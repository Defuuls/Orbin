package com.orbin.ui.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.post.PostCopy
import com.orbin.ui.post.PostRow
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_hide
import com.orbin.ui.resources.feed_save
import com.orbin.ui.resources.feed_unsave
import com.orbin.ui.resources.feed_unwatch
import com.orbin.ui.resources.feed_watch
import com.orbin.ui.resources.ui_play
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

object FeedTags {
    const val LIST = "feed-list"
    const val GRID = "feed-grid"
    const val CARD = "feed-card"
    const val CARD_MEDIA = "feed-card-media"
    const val GRID_TILE = "feed-grid-tile"
    const val PILL = "feed-new-pill"
    const val REFRESH = "feed-refresh"
    const val MENU = "feed-menu"
    const val FAILURE = "feed-failure"
    const val CHOOSE = "feed-choose-boards"
    const val LAYOUT = "feed-layout"
    const val SORT = "feed-sort"
    const val CARD_ITEM = "feed-card-item"
    const val SHEET = "feed-layout-sheet"
}

@Composable
internal fun FeedList(
    posts: List<FeedPost>,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier,
    renderer: MediaRenderer = LocalMediaRenderer.current,
) {
    LazyColumn(modifier.testTag(FeedTags.LIST), state = state) {
        items(posts, key = { it.id }, contentType = { "post" }) { post ->
            FeedListRow(post, revealed, onIntent, renderer)
        }
    }
}

@Composable
private fun FeedListRow(
    post: FeedPost,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    renderer: MediaRenderer,
) {
    val open = revealed(post, revealed)
    val actions = rowActions(post, onIntent)
    PostRow(
        post = post.toSummary(open),
        mediaRevealed = open,
        onClick = { onIntent(FeedIntent.OpenPost(post.id)) },
        onLongClick = { onIntent(FeedIntent.OpenMenu(post.id)) },
        onRevealMedia = { onIntent(FeedIntent.RevealMedia(post.id)) },
        onRetryMedia = { onIntent(FeedIntent.Refresh) },
        onMediaClick = { onIntent(mediaIntent(post, open)) },
        modifier = Modifier.semantics { customActions = actions },
        renderer = renderer,
    )
}

@Composable
internal fun FeedGrid(
    posts: List<FeedPost>,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    state: LazyGridState,
    modifier: Modifier = Modifier,
    renderer: MediaRenderer = LocalMediaRenderer.current,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(FeedGridMetrics.minCell.dp),
        modifier = modifier.testTag(FeedTags.GRID),
        state = state,
        contentPadding = PaddingValues(FeedGridMetrics.padding.dp),
        horizontalArrangement = Arrangement.spacedBy(FeedGridMetrics.gap.dp),
        verticalArrangement = Arrangement.spacedBy(FeedGridMetrics.gap.dp),
    ) {
        items(posts, key = { it.id }, contentType = { "tile" }) { post ->
            FeedTile(post, revealed, onIntent, renderer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedTile(
    post: FeedPost,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    renderer: MediaRenderer,
) {
    val scheme = LocalScheme.current
    val open = revealed(post, revealed)
    val actions = rowActions(post, onIntent)
    Column(
        Modifier
            .semantics { customActions = actions }
            .combinedClickable(
                role = Role.Button,
                onClick = { onIntent(FeedIntent.OpenPost(post.id)) },
                onLongClick = { onIntent(FeedIntent.OpenMenu(post.id)) },
            ),
    ) {
        post.media?.let { media ->
            MediaImage(
                media = media.toVisual(open),
                revealed = open,
                onReveal = { onIntent(FeedIntent.RevealMedia(post.id)) },
                onRetry = { onIntent(FeedIntent.Refresh) },
                onClick = { onIntent(mediaIntent(post, open)) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .testTag(FeedTags.GRID_TILE),
                cornerRadius = FeedGridMetrics.radius.dp,
                renderer = renderer,
            )
        }
        PostCopy(post.toSummary(open), Modifier.padding(top = OrbinMetrics.TIGHT.dp))
        if (post.media == null) {
            BasicText(text = post.board, style = LocalTextRoles.current.meta.copy(color = scheme.muted))
        }
    }
}

private fun revealed(
    post: FeedPost,
    revealed: Set<String>,
): Boolean = post.id in revealed || post.media?.spoiler != true

private fun mediaIntent(
    post: FeedPost,
    open: Boolean,
): FeedIntent =
    if (open && post.media?.kind == FeedMediaKind.Video) {
        FeedIntent.PlayPost(post.id)
    } else {
        FeedIntent.OpenPost(post.id)
    }

@Composable
internal fun rowActions(
    post: FeedPost,
    onIntent: (FeedIntent) -> Unit,
): List<CustomAccessibilityAction> {
    val hide = stringResource(Res.string.feed_hide)
    val watch = stringResource(if (post.watched) Res.string.feed_unwatch else Res.string.feed_watch)
    val save = stringResource(if (post.saved) Res.string.feed_unsave else Res.string.feed_save)
    val play = stringResource(Res.string.ui_play)
    return buildList {
        add(
            CustomAccessibilityAction(hide) {
                onIntent(FeedIntent.HidePost(post.id))
                true
            },
        )
        add(
            CustomAccessibilityAction(watch) {
                onIntent(FeedIntent.SetWatched(post.id, !post.watched))
                true
            },
        )
        add(
            CustomAccessibilityAction(save) {
                onIntent(FeedIntent.SetSaved(post.id, !post.saved))
                true
            },
        )
        if (post.media?.kind == FeedMediaKind.Video) {
            add(
                CustomAccessibilityAction(play) {
                    onIntent(FeedIntent.PlayPost(post.id))
                    true
                },
            )
        }
    }
}
