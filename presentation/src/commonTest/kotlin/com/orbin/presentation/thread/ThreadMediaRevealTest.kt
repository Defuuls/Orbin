@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.model.PostId
import com.orbin.presentation.runOnMain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Spoiler reveals and viewer numbers follow the shared thread file list in `:domain`. */
class ThreadMediaRevealTest {
    @Test
    fun revealingALaterSpoilerUncoversThatFileAndOpensItAtItsSharedNumber() =
        runOnMain {
            val base = sample(spoiler = true)
            val cover = base.originalPost.attachments.single()
            val second = cover.copy(id = "g", sourceUrl = "https://example.test/second.jpg")
            val thread =
                base.copy(
                    replies =
                        base.replies
                            .map { if (it.id == PostId(3)) it.copy(attachments = persistentListOf(second)) else it }
                            .toImmutableList(),
                )
            val model = model(thread = thread)
            advanceUntilIdle()
            val later =
                model
                    .ready()
                    .posts
                    .single { it.id == 3L }
                    .media
                    .single()
            assertEquals(1, later.viewerIndex)
            model.onIntent(ThreadIntent.RevealMedia(3, 1))
            assertTrue(
                model
                    .ready()
                    .posts
                    .single { it.id == 3L }
                    .media
                    .single()
                    .revealed,
            )
            assertFalse(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .single()
                    .revealed,
            )
            model.onIntent(ThreadIntent.OpenMedia(3, 1))
            val effect = assertIs<ThreadEffect.OpenViewer>(model.ready().effect)
            assertEquals(1, effect.index)
            assertEquals(listOf(1L, 3L), effect.files.map { it.postId })
        }

    @Test
    fun revealWithANumberThatIsNotThePostsFileChangesNothing() =
        runOnMain {
            val model = model(thread = sample(spoiler = true))
            advanceUntilIdle()
            model.onIntent(ThreadIntent.RevealMedia(2, 0))
            assertFalse(
                model
                    .ready()
                    .posts
                    .first()
                    .media
                    .single()
                    .revealed,
            )
        }
}
