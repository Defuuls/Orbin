package com.orbin.presentation.immersive

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.feed.FeedAge
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.state.ScreenState
import kotlinx.collections.immutable.toPersistentList
import kotlin.test.assertIs

internal fun media(
    id: String,
    kind: FeedMediaKind = FeedMediaKind.Still,
    spoiler: Boolean = false,
    source: String = "https://example.test/$id",
    thumb: String = "https://example.test/$id-thumb",
): FeedMedia =
    FeedMedia(
        id = id,
        fileName = id,
        extension = "jpg",
        kind = kind,
        spoiler = spoiler,
        width = 4,
        height = 3,
        thumbnailUrl = thumb,
        sourceUrl = source,
        description = id,
    )

internal fun post(
    id: Long,
    files: List<FeedMedia> = emptyList(),
    body: String = "",
    title: String = "Subject $id",
): FeedPost =
    FeedPost(
        key = ThreadKey(ProviderId("alpha"), BoardId("g"), ThreadId(id)),
        title = title,
        board = "/g/",
        replies = 2,
        images = files.size,
        age = FeedAge.Now,
        ageCount = 0,
        media = files.firstOrNull(),
        saved = false,
        watched = false,
        unread = 0,
        files = files.toPersistentList(),
        body = body,
        previews = listOf("reply").toPersistentList(),
    )

internal fun ImmersiveViewModel.shown(): ImmersiveContent {
    val value = state.value
    assertIs<ScreenState.Content<ImmersiveContent>>(value)
    return value.data
}
