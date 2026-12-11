package com.orbin.presentation.immersive

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.PostComment
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.feed
import com.orbin.presentation.feed.homeSite
import com.orbin.presentation.feed.shown
import com.orbin.presentation.feed.thread
import com.orbin.presentation.runOnMain
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImmersiveFeedFilesTest {
    @Test
    fun theFeedKeepsEveryNonAudioFileAndTheOpeningText() =
        runOnMain {
            val image = file("still", MediaType.IMAGE)
            val video = file("clip", MediaType.VIDEO)
            val audio = file("sound", MediaType.AUDIO)
            val catalog =
                thread("alpha", "g", 7, images = 2).let { row ->
                    row.copy(
                        originalPost =
                            row.originalPost.copy(
                                comment =
                                    PostComment(
                                        raw = "hello https://example.test/note",
                                        nodes = persistentListOf(),
                                    ),
                                attachments = persistentListOf(image, audio, video),
                            ),
                    )
                }
            val model = feed(homeSite(catalog))
            val post = model.shown().posts.single()
            assertEquals(listOf("still", "clip"), post.files.map { it.id })
            assertEquals(FeedMediaKind.Still, post.media?.kind)
            assertEquals(FeedMediaKind.Video, post.files[1].kind)
            assertTrue(post.body.contains("hello"))
        }

    private fun file(
        id: String,
        type: MediaType,
    ): MediaAttachment =
        MediaAttachment(
            id = id,
            originalFileName = id,
            extension = "bin",
            type = type,
            sourceUrl = "https://example.test/$id",
            thumbnailUrl = "https://example.test/$id-thumb",
        )
}
