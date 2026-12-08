package com.orbin.app.benchmark

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.orbin.media.video.VideoPlayer
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.post.PostCard
import com.orbin.ui.post.PostSummary
import com.orbin.ui.post.ReplyRow
import com.orbin.ui.post.ReplySummary

/**
 * Fixture data and wiring for the device-perf feed and thread.
 *
 * The only things drawn are the public redesigned entry points on main: [PostCard] and [ReplyRow].
 * When `com.orbin.ui.feed.FeedScreen` and `com.orbin.ui.thread.ThreadScreen` land, switch the two
 * calls below to those functions and leave the fixture data here. This file does not draw a top
 * bar, a row, or a composer, and it does not copy either screen.
 */
@Composable
internal fun DevicePerfFeedScreen(
    items: List<DevicePerfItem>,
    clipUrl: (DevicePerfItem) -> String,
    modifier: Modifier = Modifier,
) {
    val posts =
        remember(items) {
            items.map { item ->
                PostSummary(
                    title = item.title,
                    board = "/perf/",
                    replies = 0,
                    time = "now",
                    media = clipVisual(item.title, clipUrl(item)),
                )
            }
        }
    val renderer = remember { clipRenderer(active = false) }
    LazyColumn(modifier = modifier) {
        items(items.size, key = { index -> items[index].id }) { index ->
            PostCard(
                post = posts[index],
                mediaRevealed = true,
                onClick = {},
                onRevealMedia = {},
                onRetryMedia = {},
                renderer = renderer,
            )
        }
    }
}

@Composable
internal fun DevicePerfThreadScreen(
    replies: Int,
    videoUrl: String,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val opening =
        remember(videoUrl, replies) {
            PostSummary(
                title = "Device perf thread",
                board = "/perf/",
                replies = replies,
                time = "now",
                media = clipVisual("Device perf thread", videoUrl),
            )
        }
    val rows =
        remember(replies) {
            List(replies) { index ->
                ReplySummary(
                    author = "Perf ${index + 1}",
                    body = "Device perf reply ${index + 1}.",
                    time = "now",
                    depth = 0,
                    originalPoster = index == 0,
                    fresh = false,
                )
            }
        }
    val openingRenderer = remember { clipRenderer(active = true) }
    LazyColumn(state = listState, modifier = modifier) {
        item(key = "opening") {
            PostCard(
                post = opening,
                mediaRevealed = true,
                onClick = {},
                onRevealMedia = {},
                onRetryMedia = {},
                renderer = openingRenderer,
            )
        }
        items(rows.size, key = { index -> "reply-$index" }) { index ->
            ReplyRow(rows[index])
        }
    }
}

private fun clipVisual(
    title: String,
    url: String,
): MediaVisual =
    MediaVisual(
        width = CLIP_WIDTH,
        height = CLIP_HEIGHT,
        kind = MediaKind.Video,
        spoiler = false,
        description = title,
        model = url,
    )

private fun clipRenderer(active: Boolean): MediaRenderer =
    MediaRenderer { media, _ ->
        val url = media.model as? String
        if (url != null) {
            VideoPlayer(
                url = url,
                modifier = Modifier.fillMaxSize(),
                autoPlay = active,
                muted = true,
                active = active,
                loop = true,
                feedMode = true,
            )
        }
    }

private const val CLIP_WIDTH = 1920
private const val CLIP_HEIGHT = 1080
