package com.orbin.ui.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.ui.chrome.OrbinNewCount
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.post.PostTags
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_hide
import com.orbin.ui.resources.feed_save
import com.orbin.ui.resources.feed_unsave
import com.orbin.ui.resources.feed_unwatch
import com.orbin.ui.resources.feed_watch
import com.orbin.ui.resources.ui_play
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TABULAR_FIGURES
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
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
    const val BOARD = "feed-board"
    const val REPLIES = "feed-replies"
    const val AGE = "feed-age"
    const val NEW = "feed-new"
    const val META = "feed-meta"
    const val TITLE = "feed-title"
    const val CAPTION = "feed-caption"

    fun tab(id: String) = "feed-tab-$id"

    fun sheetIcon(layout: String) = "feed-sheet-icon-$layout"
}

/** Line count reported by a meta piece. */
internal val FeedLineCount = SemanticsPropertyKey<Int>("FeedLineCount")

/** True when the piece's text is wider than the slot it was given. */
internal val FeedDidOverflowWidth = SemanticsPropertyKey<Boolean>("FeedDidOverflowWidth")

/** True when the laid-out style is [androidx.compose.ui.text.style.TextDirection.Content]. */
internal val FeedUsesContentDirection = SemanticsPropertyKey<Boolean>("FeedUsesContentDirection")

/** True when the first paragraph resolves right to left. */
internal val FeedParagraphRtl = SemanticsPropertyKey<Boolean>("FeedParagraphRtl")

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
    val scheme = LocalScheme.current
    val open = revealed(post, revealed)
    val actions = rowActions(post, onIntent)
    val density = OrbinMetrics.compact
    Column(
        Modifier
            .testTag(PostTags.ROW)
            .fillMaxWidth()
            .touchTarget()
            .heightIn(min = OrbinMetrics.ROW_LIST_MIN.dp)
            .combinedClickable(
                role = Role.Button,
                onClick = { onIntent(FeedIntent.OpenPost(post.id)) },
                onLongClick = { onIntent(FeedIntent.OpenMenu(post.id)) },
            ).semantics { customActions = actions }
            .background(scheme.ground),
    ) {
        Row(
            Modifier.padding(horizontal = density.paddingX.dp, vertical = density.paddingY.dp),
            verticalAlignment = Alignment.Top,
        ) {
            post.media?.let { media ->
                Box(Modifier.size(OrbinMetrics.LIST_THUMB_SIZE.dp).testTag(PostTags.THUMB)) {
                    MediaImage(
                        media = media.toVisual(open),
                        revealed = open,
                        onReveal = { onIntent(FeedIntent.RevealMedia(post.id)) },
                        onRetry = { onIntent(FeedIntent.Refresh) },
                        onClick = { onIntent(mediaIntent(post, open)) },
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = OrbinMetrics.LIST_THUMB_RADIUS.dp,
                        renderer = renderer,
                    )
                }
                Box(Modifier.width(density.gap.dp))
            }
            FeedCopy(post, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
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
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .testTag(FeedTags.GRID_TILE),
            ) {
                MediaImage(
                    media = media.toVisual(open),
                    revealed = open,
                    onReveal = { onIntent(FeedIntent.RevealMedia(post.id)) },
                    onRetry = { onIntent(FeedIntent.Refresh) },
                    onClick = { onIntent(mediaIntent(post, open)) },
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = FeedGridMetrics.radius.dp,
                    renderer = renderer,
                )
            }
        }
        FeedCopy(post, Modifier.padding(top = OrbinMetrics.TIGHT.dp).fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedCopy(
    post: FeedPost,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
        FeedTitle(post.title, roles.title.copy(color = scheme.text))
        FlowRow(
            Modifier.fillMaxWidth().testTag(FeedTags.META),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            MetaPiece(post.board.isolateLtr(), scheme.accentText, FeedTags.BOARD, figures = false)
            MetaPiece(
                pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies).isolateLtr(),
                scheme.muted,
                FeedTags.REPLIES,
                figures = true,
            )
            MetaPiece(ageLabel(post.age, post.ageCount).isolateLtr(), scheme.muted, FeedTags.AGE, figures = true)
            if (post.unread > 0) {
                OrbinNewCount(post.unread)
            }
        }
    }
}

@Composable
internal fun FeedTitle(
    text: String,
    style: TextStyle,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    var usesContent by remember(text) { mutableStateOf(false) }
    var paragraphRtl by remember(text) { mutableStateOf(false) }
    BasicText(
        text = text.isolateEmbeds(),
        modifier =
            Modifier.testTag(FeedTags.TITLE).semantics {
                set(FeedUsesContentDirection, usesContent)
                set(FeedParagraphRtl, paragraphRtl)
            },
        style = style.userText(),
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { result ->
            usesContent = result.layoutInput.style.textDirection == TextDirection.Content
            paragraphRtl = result.getParagraphDirection(0) == ResolvedTextDirection.Rtl
        },
    )
}

@Composable
internal fun MetaPiece(
    text: String,
    color: Color,
    tag: String,
    figures: Boolean,
) {
    val role = LocalTextRoles.current.meta
    var lines by remember(text) { mutableIntStateOf(1) }
    var overflow by remember(text) { mutableStateOf(false) }
    BasicText(
        text = text,
        modifier =
            Modifier
                .testTag(tag)
                .semantics {
                    set(FeedLineCount, lines)
                    set(FeedDidOverflowWidth, overflow)
                },
        style = role.copy(color = color, fontFeatureSettings = if (figures) TABULAR_FIGURES else null),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            lines = result.lineCount
            overflow = result.didOverflowWidth
        },
    )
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
