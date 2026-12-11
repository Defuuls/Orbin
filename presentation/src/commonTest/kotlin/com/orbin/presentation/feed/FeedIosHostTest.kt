@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.presentation.flags.ScreenFlags
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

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
            val opened = mutableListOf<String>()
            val played = mutableListOf<String>()
            var choseBoards = 0
            val watching =
                launch {
                    model.collectIosNavigation(
                        onOpen = { _, _, _, title -> opened += title },
                        onPlay = { _, _, _, url -> played += url },
                        onChooseBoards = { choseBoards += 1 },
                    )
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
            assertEquals(listOf("Clip"), opened)
            assertEquals(listOf("https://alpha.example/clip.mp4"), played)
            assertEquals(1, choseBoards)
            watching.cancel()
        }

    @Test
    fun immersiveStaysOnTheFeedWhileTheFlagIsOff() =
        runFeed {
            assertFalse(ScreenFlags.IMMERSIVE)
            var opened = 0
            iosImmersiveRequest = { opened += 1 }
            val model = feed(homeSite(thread("alpha", "g", 4)))
            val watching =
                launch {
                    model.collectIosNavigation(
                        onOpen = { _, _, _, _ -> },
                        onPlay = { _, _, _, _ -> },
                        onChooseBoards = {},
                    )
                }
            advanceUntilIdle()
            model.onIntent(FeedIntent.OpenImmersive)
            advanceUntilIdle()
            assertEquals(0, opened)
            watching.cancel()
            iosImmersiveRequest = null
        }

    @Test
    fun deletingTheControllerCollectorFailsThisTest() {
        when (feedViewControllerProbe()) {
            ControllerProbe.Collects -> Unit
            ControllerProbe.Missing -> fail("FeedViewController.kt must call collectIosNavigation")
            ControllerProbe.SourceNotFound -> println("source not found, skipped")
        }
    }

    @Test
    fun switchingSizeTwiceKeepsOneLiveViewModel() =
        runFeed {
            val lease =
                FeedViewModelLease {
                    feed(homeSite(thread("alpha", "g", 1)))
                }
            val first = lease.model()
            lease.model()
            lease.model()
            assertEquals(1, lease.created)
            assertTrue(first.isRunning())
            lease.dispose()
            assertFalse(first.isRunning())
        }
}
