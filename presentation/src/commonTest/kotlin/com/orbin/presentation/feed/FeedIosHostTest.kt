@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FeedIosHostTest {
    @Test
    fun theIosHostCollectsOpenPlayAndChooseBoards() =
        runFeed {
            val clip =
                MediaAttachment(
                    id = "clip",
                    originalFileName = "clip.mp4",
                    extension = "mp4",
                    type = MediaType.VIDEO,
                    sourceUrl = "https://alpha.example/clip.mp4",
                    thumbnailUrl = "https://alpha.example/clip.jpg",
                )
            val model = feed(homeSite(thread("alpha", "g", 4, subject = "Clip", attachment = clip)))
            val calls = mutableListOf<IosFeedNavigation>()
            val watching =
                launch {
                    model.effects.collect { effect ->
                        effect.iosNavigation()?.let { calls += it }
                    }
                }
            advanceUntilIdle()
            val id =
                model
                    .shown()
                    .posts
                    .single()
                    .id
            model.onIntent(FeedIntent.OpenPost(id))
            model.onIntent(FeedIntent.PlayPost(id))
            model.onIntent(FeedIntent.ChooseBoards)
            advanceUntilIdle()
            val open = calls[0]
            assertIs<IosFeedNavigation.Open>(open)
            assertEquals("alpha", open.provider)
            assertEquals("g", open.board)
            assertEquals("4", open.thread)
            assertEquals("Clip", open.title)
            val play = calls[1]
            assertIs<IosFeedNavigation.Play>(play)
            assertEquals("https://alpha.example/clip.mp4", play.url)
            assertIs<IosFeedNavigation.ChooseBoards>(calls[2])
            watching.cancel()
            val late = mutableListOf<IosFeedNavigation>()
            val again =
                launch {
                    model.effects.collect { effect ->
                        effect.iosNavigation()?.let { late += it }
                    }
                }
            advanceUntilIdle()
            assertTrue(late.isEmpty())
            again.cancel()
        }
}
