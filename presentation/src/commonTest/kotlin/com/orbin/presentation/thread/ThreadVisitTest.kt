@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadKey
import com.orbin.domain.repository.ThreadRepository
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThreadVisitTest {
    @Test
    fun jumpNextWalksEveryReplyWhenNothingIsFresh() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpNext)
            assertEquals(1L, model.ready().highlightId)
            model.onIntent(ThreadIntent.JumpNext)
            assertEquals(2L, model.ready().highlightId)
            assertEquals(0, model.ready().newCount)
        }

    @Test
    fun aNewViewModelKeepsTheStoredVisitSoNothingIsFresh() =
        runOnMain {
            val memory = memoryStore()
            val first = model(memory = memory)
            advanceUntilIdle()
            assertEquals(0, first.ready().newCount)
            val second = model(memory = memory)
            advanceUntilIdle()
            assertEquals(0, second.ready().newCount)
            assertTrue(second.ready().posts.none { it.fresh })
        }

    @Test
    fun refreshInTheSameSessionMarksOnlyArrivals() =
        runOnMain {
            val threads = Pages(listOf(sample(), sample(extra = true)))
            val model = model(threads = threads)
            advanceUntilIdle()
            assertEquals(0, model.ready().newCount)
            model.onIntent(ThreadIntent.Refresh)
            advanceUntilIdle()
            assertEquals(
                listOf(4L),
                model
                    .ready()
                    .posts
                    .filter { it.fresh }
                    .map { it.id },
            )
            assertFalse(
                model
                    .ready()
                    .posts
                    .first { it.opening }
                    .fresh,
            )
        }

    @Test
    fun anOlderKnownSetDoesNotMarkEveryReplyNewAndOldFoldPathsAreIgnored() =
        runOnMain {
            val memory = memoryStore()
            memory.update(threadFixtureKey) {
                it.copy(knownPostIds = setOf(1L, 2L, 3L), seenPostIds = setOf(1L), foldedPaths = setOf("1/2/3"))
            }
            val model = model(memory = memory)
            advanceUntilIdle()
            assertTrue(model.ready().posts.none { it.fresh })
            assertEquals(listOf(1L, 2L, 3L), model.ready().posts.map { it.id })
        }

    @Test
    fun seenIdsArePrunedToPostsThatAreStillInTheThread() =
        runOnMain {
            val memory = memoryStore()
            val threads = Pages(listOf(sample(), sample().copy(replies = persistentListOf(post(3, text = "only")))))
            val model = model(memory = memory, threads = threads)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpTo(2))
            advanceUntilIdle()
            assertTrue(2L in memory.get(threadFixtureKey).seenPostIds)
            model.onIntent(ThreadIntent.Refresh)
            advanceUntilIdle()
            assertFalse(2L in memory.get(threadFixtureKey).seenPostIds)
            assertTrue(1L in memory.get(threadFixtureKey).seenPostIds)
        }

    @Test
    fun jumpToReportsHiddenFilteredAndMissingReplies() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.JumpTo(99))
            assertEquals(MessageKey.THREAD_REPLY_MISSING.text(), model.ready().notice)
            model.onIntent(ThreadIntent.Run(2, ThreadAction.Hide))
            model.onIntent(ThreadIntent.JumpTo(2))
            assertEquals(MessageKey.THREAD_REPLY_HIDDEN.text(), model.ready().notice)
            model.onIntent(ThreadIntent.Search("needle"))
            model.onIntent(ThreadIntent.JumpTo(3))
            assertEquals(MessageKey.THREAD_REPLY_FILTERED.text(), model.ready().notice)
        }

    @Test
    fun aDeadQuoteIsNotALinkAndAFoldedQuoteStillOpens() =
        runOnMain {
            val dead =
                sample().copy(
                    replies =
                        persistentListOf(
                            post(
                                2,
                                text = "gone",
                                nodes = persistentListOf(PostNode.QuoteLink(PostId(99), isDead = true)),
                            ),
                        ),
                )
            val model = model(thread = dead)
            advanceUntilIdle()
            val quote =
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .body
                    .filterIsInstance<ThreadRun.Quote>()
                    .single()
            assertFalse(quote.reachable)
            assertEquals(99L, quote.postId)
            val folded = model()
            advanceUntilIdle()
            folded.onIntent(ThreadIntent.SetCollapsed(2, true))
            folded.onIntent(ThreadIntent.JumpTo(3))
            assertEquals(3L, folded.ready().highlightId)
            assertNull(folded.ready().notice)
        }

    @Test
    fun depthPastTheCapKeepsAParentLinkAndCollapseUsesTheLogicalDepth() =
        runOnMain {
            val model = model(thread = chain(20))
            advanceUntilIdle()
            val deep = model.ready().posts.first { it.depth == 20 }
            assertEquals(21L, deep.parentId)
            model.onIntent(ThreadIntent.SetCollapsed(6, true))
            advanceUntilIdle()
            assertTrue(model.ready().posts.none { it.depth > 4 })
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 6L }
                    .collapsed,
            )
        }
}

private fun chain(depth: Int): Thread {
    val replies = (2..depth + 2).map { id -> post(id.toLong(), text = "level $id", repliesTo = listOf(id - 1L)) }
    return sample().copy(replies = replies.toImmutableList())
}

private class Pages(
    private val pages: List<Thread>,
) : ThreadRepository {
    private var calls = 0

    override fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean,
    ): Flow<OrbinResult<Thread>> =
        flow {
            emit(OrbinResult.Success(pages[calls.coerceAtMost(pages.lastIndex)]))
            calls += 1
        }

    override suspend fun refreshThread(
        provider: com.orbin.core.model.ProviderId,
        board: com.orbin.core.model.BoardId,
        thread: com.orbin.core.model.ThreadId,
        forceRefresh: Boolean,
    ): OrbinResult<Thread> = OrbinResult.Success(pages.last())
}
