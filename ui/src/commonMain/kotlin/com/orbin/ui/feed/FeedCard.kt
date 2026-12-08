package com.orbin.ui.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.presentation.feed.FeedIntent
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_files
import com.orbin.ui.resources.feed_new_mark
import com.orbin.ui.resources.ui_gif
import com.orbin.ui.resources.ui_meta_dot
import com.orbin.ui.resources.ui_replies
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TABULAR_FIGURES
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val TITLE_LINES = 2
private const val SECONDS_PER_MINUTE = 60
private const val MILLIS_PER_SECOND = 1000

@Composable
internal fun FeedCards(
    posts: List<FeedPost>,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier,
    renderer: MediaRenderer = LocalMediaRenderer.current,
) {
    LazyColumn(
        modifier.testTag(FeedTags.CARD),
        state = state,
        contentPadding =
            PaddingValues(
                start = FeedCardMetrics.screenPadding.dp,
                end = FeedCardMetrics.screenPadding.dp,
                top = FeedCardMetrics.gap.dp,
                bottom = FeedCardMetrics.gap.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(FeedCardMetrics.gap.dp),
    ) {
        items(posts, key = { it.id }, contentType = { "card" }) { post ->
            FeedCard(post, revealed, onIntent, renderer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedCard(
    post: FeedPost,
    revealed: Set<String>,
    onIntent: (FeedIntent) -> Unit,
    renderer: MediaRenderer,
) {
    val scheme = LocalScheme.current
    val open = post.id in revealed || post.media?.spoiler != true
    val actions = rowActions(post, onIntent)
    val shape = RoundedCornerShape(FeedCardMetrics.radius.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(FeedCardMetrics.edge.dp, scheme.hairline, shape)
            .background(FeedCardMetrics.fill(scheme))
            .testTag(FeedTags.CARD_ITEM)
            .semantics { customActions = actions }
            .combinedClickable(
                role = Role.Button,
                onClick = { onIntent(FeedIntent.OpenPost(post.id)) },
                onLongClick = { onIntent(FeedIntent.OpenMenu(post.id)) },
            ).padding(FeedCardMetrics.padding.dp),
    ) {
        post.media?.let { media ->
            CardMedia(media, open, onIntent, post.id, renderer)
            Spacer(Modifier.height(FeedCardMetrics.mediaGap.dp))
        }
        CardMeta(post)
        Spacer(Modifier.height(FeedCardMetrics.titleGapAbove.dp))
        BasicText(
            text = post.title,
            maxLines = TITLE_LINES,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextRoles.current.title.copy(color = scheme.text),
        )
        Spacer(Modifier.height(FeedCardMetrics.titleGapBelow.dp))
        CardCounts(post)
    }
}

@Composable
private fun CardMedia(
    media: FeedMedia,
    open: Boolean,
    onIntent: (FeedIntent) -> Unit,
    postId: String,
    renderer: MediaRenderer,
) {
    val ratio = FeedCardMetrics.MEDIA_WIDTH_PARTS.toFloat() / FeedCardMetrics.MEDIA_HEIGHT_PARTS
    Box {
        MediaImage(
            media = media.toVisual(open),
            revealed = open,
            onReveal = { onIntent(FeedIntent.RevealMedia(postId)) },
            onRetry = { onIntent(FeedIntent.Refresh) },
            onClick = { onIntent(FeedIntent.OpenPost(postId)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .testTag(FeedTags.CARD_MEDIA),
            cornerRadius = FeedCardMetrics.mediaRadius.dp,
            showKindBadge = false,
            renderer = renderer,
        )
        val label = mediaBadge(media)
        if (label != null) {
            MediaBadge(
                label,
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(FeedCardMetrics.badgeInset.dp),
            )
        }
    }
}

@Composable
private fun CardMeta(post: FeedPost) {
    val scheme = LocalScheme.current
    val meta = LocalTextRoles.current.meta
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = post.board,
            style =
                meta.copy(
                    color = scheme.accentText,
                    fontWeight =
                        androidx.compose.ui.text.font
                            .FontWeight(OrbinMetrics.label.weight),
                ),
        )
        BasicText(
            text = stringResource(Res.string.ui_meta_dot) + post.toSummary(revealed = true).time,
            style = meta.copy(color = scheme.muted),
        )
        Spacer(Modifier.weight(1f))
        if (post.unread > 0) {
            BasicText(
                text = stringResource(Res.string.feed_new_mark, post.unread),
                style =
                    meta.copy(
                        color = scheme.live,
                        fontWeight =
                            androidx.compose.ui.text.font
                                .FontWeight(OrbinMetrics.caption.weight),
                        fontFeatureSettings = TABULAR_FIGURES,
                    ),
            )
        }
    }
}

@Composable
private fun CardCounts(post: FeedPost) {
    val scheme = LocalScheme.current
    val style = LocalTextRoles.current.figures.copy(color = scheme.muted)
    Row(verticalAlignment = Alignment.CenterVertically) {
        CountMark(scheme.muted)
        Spacer(Modifier.width(OrbinMetrics.EDGE.dp))
        BasicText(text = pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies), style = style)
        Spacer(Modifier.width(FeedCardMetrics.countGap.dp))
        CountMark(scheme.muted, image = true)
        Spacer(Modifier.width(OrbinMetrics.EDGE.dp))
        BasicText(text = pluralStringResource(Res.plurals.feed_files, post.images, post.images), style = style)
    }
}

@Composable
private fun CountMark(
    color: androidx.compose.ui.graphics.Color,
    image: Boolean = false,
) {
    androidx.compose.foundation.Canvas(Modifier.size(FeedCardMetrics.countIcon.dp)) {
        val stroke =
            OrbinMetrics.DIVIDER.dp
                .toPx()
                .coerceAtLeast(1f)
        if (image) {
            drawRoundRect(
                color = color,
                cornerRadius =
                    androidx.compose.ui.geometry
                        .CornerRadius(stroke, stroke),
                style =
                    androidx.compose.ui.graphics.drawscope
                        .Stroke(stroke),
            )
        } else {
            drawCircle(color = color, radius = size.minDimension / 4f)
        }
    }
}

@Composable
private fun MediaBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .clip(RoundedCornerShape(OrbinMetrics.BADGE_RADIUS.dp))
            .background(scheme.scrim)
            .padding(horizontal = OrbinMetrics.TIGHT.dp, vertical = OrbinMetrics.EDGE.dp),
    ) {
        BasicText(text = label, style = LocalTextRoles.current.caption.copy(color = scheme.onMedia))
    }
}

@Composable
private fun mediaBadge(media: FeedMedia): String? =
    when (media.kind) {
        FeedMediaKind.Gif -> stringResource(Res.string.ui_gif)
        FeedMediaKind.Video -> media.durationMs?.let { durationLabel(it) }
        FeedMediaKind.Still -> null
    }

private fun durationLabel(ms: Long): String {
    val seconds = (ms / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)
    val minutes = seconds / SECONDS_PER_MINUTE
    val rest = (seconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')
    return "$minutes:$rest"
}
