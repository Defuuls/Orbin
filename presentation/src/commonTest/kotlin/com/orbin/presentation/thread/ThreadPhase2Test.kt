@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.FeedThreadLimit
import com.orbin.core.model.JumpButtonEdge
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThreadPhase2Test {
    @Test
    fun quotePreviewStacksAndJumpsWhenTheSettingIsOff() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Preview(2))
            assertEquals(2L, model.ready().preview?.id)
            model.onIntent(ThreadIntent.Preview(3))
            assertEquals(3L, model.ready().preview?.id)
            model.onIntent(ThreadIntent.ClosePreview)
            assertEquals(2L, model.ready().preview?.id)
            model.onIntent(ThreadIntent.JumpTo(3))
            assertNull(model.ready().preview)
            assertEquals(3L, model.ready().highlightId)
            val direct =
                model(
                    settings =
                        MutableStateFlow(
                            AppSettings.Default.copy(
                                threadReading = ThreadReadingSettings(quotePreviews = false),
                            ),
                        ),
                )
            advanceUntilIdle()
            direct.onIntent(ThreadIntent.Preview(2))
            assertNull(direct.ready().preview)
            assertEquals(2L, direct.ready().highlightId)
        }

    @Test
    fun backlinksAreThePostsThatQuoteThisOne() =
        runOnMain {
            val base = sample()
            val thread = base.copy(originalPost = base.originalPost.copy(backlinks = persistentListOf(PostId(2))))
            val model = model(thread = thread)
            advanceUntilIdle()
            assertEquals(
                listOf(2L),
                model
                    .ready()
                    .posts
                    .first { it.id == 1L }
                    .backlinks,
            )
        }

    @Test
    fun opOnlyAndNewOnlyKeepTheOpeningPost() =
        runOnMain {
            val model = model()
            advanceUntilIdle()
            model.onIntent(ThreadIntent.SetReplyFilter(ThreadReplyFilter.OriginalPoster))
            assertEquals(listOf(1L), model.ready().posts.map { it.id })
            model.onIntent(ThreadIntent.SetReplyFilter(ThreadReplyFilter.Fresh))
            assertEquals(listOf(1L), model.ready().posts.map { it.id })
        }

    @Test
    fun anchoredCollapseFoldsTheOtherBranchAndKeepsThePathOpen() =
        runOnMain {
            val base = sample()
            val thread =
                base.copy(
                    replies =
                        (
                            base.replies +
                                post(4, text = "side", repliesTo = listOf(1)) +
                                post(5, text = "under", repliesTo = listOf(4))
                        ).toImmutableList(),
                )
            val model = model(thread = thread)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.AnchorBranch(3))
            advanceUntilIdle()
            val rows = model.ready().posts
            assertTrue(rows.any { it.id == 3L })
            assertTrue(rows.first { it.id == 4L }.collapsed)
            assertFalse(rows.any { it.id == 5L })
            assertEquals(3L, model.ready().highlightId)
        }

    @Test
    fun autoCollapseFoldsBranchesOnThatBoardUntilItIsTurnedOff() =
        runOnMain {
            val boards = CollapseBoards()
            val model = model(boards = boards)
            advanceUntilIdle()
            assertFalse(
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .collapsed,
            )
            model.onIntent(ThreadIntent.SetAutoCollapse(true))
            advanceUntilIdle()
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .collapsed,
            )
            assertFalse(model.ready().posts.any { it.id == 3L })
            model.onIntent(ThreadIntent.SetCollapsed(2, collapsed = false))
            advanceUntilIdle()
            assertTrue(model.ready().posts.any { it.id == 3L })
            model.onIntent(ThreadIntent.SetAutoCollapse(false))
            advanceUntilIdle()
            model.onIntent(ThreadIntent.SetAutoCollapse(true))
            advanceUntilIdle()
            assertTrue(
                model
                    .ready()
                    .posts
                    .first { it.id == 2L }
                    .collapsed,
            )
            assertTrue(boards.enabled)
        }

    @Test
    fun savePageReportsTheFixedSentences() =
        runOnMain {
            val saved = model(savePage = { true })
            advanceUntilIdle()
            assertTrue(saved.ready().canSavePage)
            saved.onIntent(ThreadIntent.SavePage)
            advanceUntilIdle()
            assertEquals(MessageKey.THREAD_PAGE_SAVED.text(), saved.ready().notice)
            val failed = model(savePage = { false })
            advanceUntilIdle()
            failed.onIntent(ThreadIntent.SavePage)
            advanceUntilIdle()
            assertEquals(MessageKey.THREAD_PAGE_FAILED.text(), failed.ready().notice)
        }

    @Test
    fun filesOpenCarriesTheKindFilterAndTheJumpButtonFollowsItsSetting() =
        runOnMain {
            val model =
                model(
                    settings =
                        MutableStateFlow(
                            AppSettings.Default.copy(
                                threadReading =
                                    ThreadReadingSettings(
                                        jumpButtonEdge = JumpButtonEdge.START,
                                        volumeKeyNavigation = true,
                                    ),
                            ),
                        ),
                )
            advanceUntilIdle()
            assertTrue(model.ready().jumpAtStart)
            assertTrue(model.ready().volumeKeys)
            model.onIntent(ThreadIntent.SetPane(ThreadPane.Files))
            model.onIntent(ThreadIntent.SetFileFilter(ThreadFileKindFilter.Video))
            model.onIntent(ThreadIntent.OpenMedia(1, 0))
            val effect = model.ready().effect as ThreadEffect.OpenViewer
            assertEquals(ThreadFileKindFilter.Video, effect.filter)
        }
}

private class CollapseBoards : BoardPreferencesRepository {
    private val flag = MutableStateFlow(false)
    val enabled: Boolean get() = flag.value

    override fun observeAutoCollapse(
        provider: ProviderId,
        board: BoardId,
    ): Flow<Boolean> = flag

    override suspend fun setAutoCollapse(
        provider: ProviderId,
        board: BoardId,
        enabled: Boolean,
    ) {
        flag.value = enabled
    }

    override fun observeFavoriteBoards(provider: ProviderId): Flow<Set<BoardId>> = flowOf(emptySet())

    override fun observeSubscribedBoards(provider: ProviderId): Flow<Set<BoardId>> = flowOf(emptySet())

    override suspend fun setFavoriteBoard(
        provider: ProviderId,
        board: BoardId,
        favorite: Boolean,
    ) = Unit

    override suspend fun setSubscribedBoard(
        provider: ProviderId,
        board: BoardId,
        subscribed: Boolean,
    ) = Unit

    override fun observeFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
    ): Flow<FeedThreadLimit?> = flowOf(null)

    override suspend fun setFeedThreadLimit(
        provider: ProviderId,
        board: BoardId,
        limit: FeedThreadLimit?,
    ) = Unit
}
