@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.immersive

import com.orbin.core.model.CardAutoplayMode
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImmersiveViewModelTest {
    @Test
    fun nextAndPreviousThreadStopAtTheEnds() =
        runOnMain {
            val model = model(post(1, listOf(media("a"))), post(2, listOf(media("b"))))
            model.onIntent(ImmersiveIntent.NextThread)
            assertEquals("2", tail(model.shown().post?.id))
            model.onIntent(ImmersiveIntent.NextThread)
            assertEquals("2", tail(model.shown().post?.id))
            model.onIntent(ImmersiveIntent.PreviousThread)
            assertEquals("1", tail(model.shown().post?.id))
            model.onIntent(ImmersiveIntent.PreviousThread)
            assertEquals("1", tail(model.shown().post?.id))
        }

    @Test
    fun nextAndPreviousFileDoNotWrap() =
        runOnMain {
            val model = model(post(1, listOf(media("a"), media("b"))))
            model.onIntent(ImmersiveIntent.NextFile)
            assertEquals(1, model.shown().fileIndex)
            model.onIntent(ImmersiveIntent.NextFile)
            assertEquals(1, model.shown().fileIndex)
            model.onIntent(ImmersiveIntent.PreviousFile)
            assertEquals(0, model.shown().fileIndex)
        }

    @Test
    fun showThreadAndShowFileSettleThePager() =
        runOnMain {
            val model = model(post(1, listOf(media("a"), media("b"))), post(2, listOf(media("c"))))
            model.onIntent(ImmersiveIntent.ShowThread(1))
            assertEquals(1, model.shown().index)
            assertEquals(0, model.shown().fileIndex)
            model.onIntent(ImmersiveIntent.ShowThread(1))
            assertEquals(1, model.shown().index)
            model.onIntent(ImmersiveIntent.ShowFile(0))
            model.onIntent(ImmersiveIntent.ShowThread(0))
            model.onIntent(ImmersiveIntent.ShowFile(1))
            assertEquals(1, model.shown().fileIndex)
        }

    @Test
    fun advanceStoryMovesToTheNextFileThenTheNextThread() =
        runOnMain {
            val model =
                model(
                    post(1, listOf(media("a"), media("b"))),
                    post(2, listOf(media("c"))),
                )
            model.onIntent(ImmersiveIntent.ToggleAutoAdvance)
            model.onIntent(ImmersiveIntent.AdvanceStory)
            assertEquals(1, model.shown().fileIndex)
            model.onIntent(ImmersiveIntent.AdvanceStory)
            assertEquals(1, model.shown().index)
        }

    @Test
    fun replacePostsKeepsTheCurrentThread() =
        runOnMain {
            val first = post(1, listOf(media("a")))
            val model = model(first, post(2, listOf(media("b"))))
            model.onIntent(ImmersiveIntent.NextThread)
            model.onIntent(ImmersiveIntent.ReplacePosts(listOf(post(2, listOf(media("b"), media("c"))), first)))
            assertEquals("2", tail(model.shown().post?.id))
            assertEquals(0, model.shown().fileIndex)
        }

    @Test
    fun pauseMuteHoldRevealZoomAndNetworkChangeTheContract() =
        runOnMain {
            val model =
                ImmersiveViewModel(
                    posts = listOf(post(1, listOf(media("clip", FeedMediaKind.Video)))),
                    autoplay = CardAutoplayMode.ALWAYS,
                    metered = false,
                    dataSaver = false,
                )
            assertTrue(model.shown().playback.active)
            model.onIntent(ImmersiveIntent.TogglePause)
            assertFalse(model.shown().playback.active)
            model.onIntent(ImmersiveIntent.TogglePause)
            model.onIntent(ImmersiveIntent.ToggleMute)
            assertFalse(model.shown().muted)
            model.onIntent(ImmersiveIntent.HoldFast)
            assertEquals(IMMERSIVE_FAST_RATE, model.shown().playback.rate)
            model.onIntent(ImmersiveIntent.ReleaseFast)
            assertEquals(IMMERSIVE_RATE, model.shown().playback.rate)
            model.onIntent(ImmersiveIntent.Reveal("clip"))
            assertTrue("clip" in model.shown().revealed)
            model.onIntent(ImmersiveIntent.SetAutoplay(CardAutoplayMode.NEVER))
            assertFalse(model.shown().playback.active)
            model.onIntent(ImmersiveIntent.SetNetwork(metered = true, dataSaver = false))
            model.onIntent(ImmersiveIntent.SetReduceMotion(true))
            assertTrue(model.shown().reduceMotion)
            assertFalse(model.shown().fast)
        }

    @Test
    fun zoomAppliesToAnImageAndNotToVideo() =
        runOnMain {
            val image = model(post(1, listOf(media("still"))))
            image.onIntent(ImmersiveIntent.ZoomIn)
            assertEquals(IMMERSIVE_MAX_SCALE, image.shown().scale)
            image.onIntent(ImmersiveIntent.SetScale(0.5f))
            assertEquals(IMMERSIVE_MIN_SCALE, image.shown().scale)
            image.onIntent(ImmersiveIntent.ZoomOut)
            val video =
                model(post(1, listOf(media("clip", FeedMediaKind.Video))))
            video.onIntent(ImmersiveIntent.ZoomIn)
            assertEquals(IMMERSIVE_MIN_SCALE, video.shown().scale)
        }

    @Test
    fun overlayMenuRepliesAndAutoAdvanceToggle() =
        runOnMain {
            val model = model(post(1, listOf(media("a"))))
            assertTrue(model.shown().overlayVisible)
            model.onIntent(ImmersiveIntent.ToggleOverlay)
            assertFalse(model.shown().overlayVisible)
            model.onIntent(ImmersiveIntent.OpenMenu)
            assertTrue(model.shown().menuOpen)
            assertTrue(model.shown().overlayVisible)
            model.onIntent(ImmersiveIntent.DismissMenu)
            assertFalse(model.shown().menuOpen)
            model.onIntent(ImmersiveIntent.SetReplies(true))
            assertTrue(model.shown().repliesOpen)
            model.onIntent(ImmersiveIntent.ToggleAutoAdvance)
            assertTrue(model.shown().autoAdvance)
        }

    @Test
    fun actionsEmitAndHideDropsTheThread() =
        runOnMain {
            val model = model(post(1, listOf(media("a")), body = "hello"), post(2, listOf(media("b"))))
            val seen = mutableListOf<ImmersiveEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(ImmersiveIntent.OpenThread)
            model.onIntent(ImmersiveIntent.OpenPlayer)
            model.onIntent(ImmersiveIntent.SetWatched(true))
            model.onIntent(ImmersiveIntent.SetSaved(true))
            model.onIntent(ImmersiveIntent.Share)
            model.onIntent(ImmersiveIntent.SaveFile)
            model.onIntent(ImmersiveIntent.Hide)
            model.onIntent(ImmersiveIntent.Close)
            advanceUntilIdle()
            assertIs<ImmersiveEffect.OpenThread>(seen[0])
            assertIs<ImmersiveEffect.Play>(seen[1])
            assertIs<ImmersiveEffect.Watch>(seen[2])
            assertTrue((seen[2] as ImmersiveEffect.Watch).watched)
            assertIs<ImmersiveEffect.Save>(seen[3])
            assertIs<ImmersiveEffect.Share>(seen[4])
            assertEquals("Subject 1", (seen[4] as ImmersiveEffect.Share).text)
            assertIs<ImmersiveEffect.SaveFile>(seen[5])
            assertIs<ImmersiveEffect.Hide>(seen[6])
            assertEquals("2", tail(model.shown().post?.id))
            assertIs<ImmersiveEffect.Close>(seen[7])
            job.cancel()
        }

    @Test
    fun aCoveredFileDoesNotOpenThePlayer() =
        runOnMain {
            val model = model(post(1, listOf(media("secret", spoiler = true))))
            val seen = mutableListOf<ImmersiveEffect>()
            val job = launch { model.effects.collect { seen += it } }
            model.onIntent(ImmersiveIntent.OpenPlayer)
            advanceUntilIdle()
            assertTrue(seen.isEmpty())
            assertFalse(model.shown().playback.active)
            job.cancel()
        }

    @Test
    fun anEmptyFeedIsAnEmptyState() =
        runOnMain {
            val model = ImmersiveViewModel(emptyList())
            assertIs<ScreenState.Empty>(model.state.value)
        }

    private fun model(vararg posts: com.orbin.presentation.feed.FeedPost) =
        ImmersiveViewModel(posts.toList(), metered = false, dataSaver = false)

    private fun tail(id: String?): String = id?.substringAfterLast('/').orEmpty()
}
