@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.feed

import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ProviderException
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Behaviours carried over from the home feed: follows, failures, cache, sort, and the filter. */
class FeedCharacterizationTest {
    @Test
    fun starredBoardsDoNotFillHomeOrRequestCatalogs() =
        runFeed {
            val site = homeSite(thread("alpha", "g", 1))
            val reader = FakeFeedReader().apply { star("alpha", "g") }
            val model = feed(site, reader)
            assertEquals(0, site.calls)
            assertEquals(MessageKey.EMPTY_CHOOSE_BOARDS, (model.state.value as ScreenState.Empty).reason)
        }

    @Test
    fun oneBoardFailingKeepsTheOtherAndNamesEncryptedDns() =
        runFeed {
            val healthy = thread("alpha", "g", 1)
            val dead = thread("alpha", "a", 2)
            val site =
                ScriptedSite("alpha", listOf(board("g"), board("a"))) { id ->
                    if (id == dead.key.board) throw ProviderException.Network("down")
                    listOf(healthy)
                }
            val reader = FakeFeedReader().apply { follow("alpha", "g", "a") }
            val model = feed(site, reader)
            assertEquals(listOf(1L), model.shown().posts.map { it.key.thread.value })
            val failure = (model.state.value as ScreenState.Content).partialFailures.single()
            assertEquals(MessageKey.ERROR_NETWORK_DNS_HINT, failure.error.hint)
        }

    @Test
    fun aFailedRefreshKeepsTheCachedThreads() =
        runFeed {
            val site = homeSite(thread("alpha", "g", 7))
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val model = feed(site, reader)
            site.fail = ProviderException.Network("later")
            model.onIntent(FeedIntent.Refresh)
            advanceUntilIdle()
            assertEquals(listOf(7L), model.shown().posts.map { it.key.thread.value })
            assertTrue((model.state.value as ScreenState.Content).partialFailures.isNotEmpty())
        }

    @Test
    fun theDefaultLimitKeepsEveryThreadAndAnOverrideCutsIt() =
        runFeed {
            val many = (1L..25L).map { thread("alpha", "g", it) }
            val site = homeSite(*many.toTypedArray())
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            assertEquals(25, feed(site, reader).shown().posts.size)
            reader.limits.value =
                mapOf(
                    com.orbin.core.model
                        .BoardId("g") to FeedThreadLimit.SIX,
                )
            val limited = feed(site, reader)
            assertEquals(6, limited.shown().posts.size)
        }

    @Test
    fun addingAndRemovingASiteChangesTheFeed() =
        runFeed {
            val first = homeSite(thread("alpha", "g", 1))
            val second = ScriptedSite("beta", listOf(board("g"))) { listOf(thread("beta", "g", 2)) }
            val reader =
                FakeFeedReader().apply {
                    follow("alpha", "g")
                    follow("beta", "g")
                }
            val registry = FakeSiteRegistry(listOf(first))
            val model = FeedViewModel(registry, reader) { NOW }
            advanceUntilIdle()
            assertEquals(listOf("alpha"), model.shown().posts.map { it.key.provider.value })
            registry.setSites(listOf(first, second))
            advanceUntilIdle()
            assertEquals(
                setOf("alpha", "beta"),
                model
                    .shown()
                    .posts
                    .map { it.key.provider.value }
                    .toSet(),
            )
            registry.setSites(listOf(second))
            advanceUntilIdle()
            assertEquals(listOf("beta"), model.shown().posts.map { it.key.provider.value })
        }

    @Test
    fun aHiddenPatternAndAMissingSubjectAndASpoilerStayOnThePost() =
        runFeed {
            val spoiler =
                MediaAttachment(
                    id = "s",
                    originalFileName = "s.jpg",
                    extension = "jpg",
                    type = MediaType.IMAGE,
                    sourceUrl = "https://alpha.example/s.jpg",
                    thumbnailUrl = "https://alpha.example/s-thumb.jpg",
                    isSpoiler = true,
                )
            val reader =
                FakeFeedReader().apply {
                    follow("alpha", "g")
                    patterns.value = listOf("secret")
                }
            val model =
                feed(
                    homeSite(
                        thread("alpha", "g", 1, subject = "secret plan"),
                        thread("alpha", "g", 2, subject = null, attachment = spoiler),
                    ),
                    reader,
                )
            val post = model.shown().posts.single()
            assertEquals("No.2", post.title)
            assertEquals(true, post.media?.spoiler)
            assertEquals("https://alpha.example/s-thumb.jpg", post.media?.thumbnailUrl)
        }

    @Test
    fun newCountIsTheUnreadRepliesOnWatchedThreads() =
        runFeed {
            val reader = FakeFeedReader().apply { follow("alpha", "g") }
            val first = thread("alpha", "g", 1, replies = 5)
            val second = thread("alpha", "g", 2, replies = 7)
            reader.marks.value =
                listOf(
                    watched(first, 5),
                    watched(second, 7),
                )
            val model = feed(homeSite(first, second), reader)
            assertEquals(12, model.shown().newCount)
        }

    @Test
    fun anEmptySiteListIsAnEmptyScreen() =
        runFeed {
            val model = FeedViewModel(FakeSiteRegistry(emptyList()), FakeFeedReader()) { NOW }
            advanceUntilIdle()
            assertEquals(MessageKey.EMPTY_NO_SITES, (model.state.value as ScreenState.Empty).reason)
            assertNull((model.state.value as? ScreenState.Content)?.refreshing)
        }
}

private fun watched(
    thread: com.orbin.core.model.CatalogThread,
    unread: Int,
) = com.orbin.core.model.Bookmark(
    key = thread.key,
    title = thread.originalPost.subject ?: "",
    createdAtMillis = NOW,
    isWatched = true,
    lastSeenReplyCount = 0,
    latestReplyCount = unread,
)
