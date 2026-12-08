package com.orbin.ui.feed

import androidx.compose.runtime.Composable
import com.orbin.presentation.feed.FeedAge
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.media.mediaRequestAllowed
import com.orbin.ui.post.PostSummary
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.feed_age_days
import com.orbin.ui.resources.feed_age_hours
import com.orbin.ui.resources.feed_age_minutes
import com.orbin.ui.resources.feed_age_now
import com.orbin.ui.resources.ui_meta_dot
import com.orbin.ui.resources.ui_replies
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FeedPost.toSummary(revealed: Boolean): PostSummary =
    PostSummary(
        title = title,
        board = board,
        replies = replies,
        time = ageLabel(age, ageCount),
        media = media?.toVisual(revealed),
    )

internal fun FeedMedia.toVisual(revealed: Boolean): MediaVisual =
    MediaVisual(
        width = width,
        height = height,
        kind =
            when (kind) {
                FeedMediaKind.Still -> MediaKind.Still
                FeedMediaKind.Gif -> MediaKind.Gif
                FeedMediaKind.Video -> MediaKind.Video
            },
        spoiler = spoiler,
        description = description,
        model = if (mediaRequestAllowed(spoiler, revealed)) thumbnailUrl else null,
    )

@Composable
internal fun feedMeta(post: FeedPost): String {
    val dot = stringResource(Res.string.ui_meta_dot)
    val replies = ltrIsolate(pluralStringResource(Res.plurals.ui_replies, post.replies, post.replies))
    return listOf(ltrIsolate(post.board), replies, ageLabel(post.age, post.ageCount)).joinToString(dot)
}

@Composable
internal fun ageLabel(
    age: FeedAge,
    count: Int,
): String =
    when (age) {
        FeedAge.Now -> stringResource(Res.string.feed_age_now)
        FeedAge.Minutes -> stringResource(Res.string.feed_age_minutes, count)
        FeedAge.Hours -> stringResource(Res.string.feed_age_hours, count)
        FeedAge.Days -> stringResource(Res.string.feed_age_days, count)
    }
