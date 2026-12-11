package com.orbin.ui.archive

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.presentation.archive.ArchiveAccess
import com.orbin.presentation.archive.ArchiveLookup
import com.orbin.presentation.thread.ThreadReaderPorts
import com.orbin.presentation.thread.ThreadViewModel
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadWithArchive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A deleted thread offers an archive only when one is turned on. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w600dp-h640dp-mdpi")
class ArchiveOfferTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aDeletedThreadWithArchivesOffShowsNotFoundAndNoOffer() {
        show(archives = null)
        composeRule.onNodeWithText("Not found", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Look up the archived copy").assertCountEquals(0)
        composeRule.onAllNodesWithText("Archived copy").assertCountEquals(0)
    }

    @Test
    fun aDeletedThreadWithAnArchiveOnOffersALookup() {
        val access =
            ArchiveAccess(
                "4plebs",
                ArchiveLookup { _, _ -> OrbinResult.Failure(DataError.NotFound()) },
            )
        show(archives = access, askArchive = true)
        composeRule.onNodeWithText("Not found", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Look up the archived copy").assertIsDisplayed()
    }

    private fun show(
        archives: ArchiveAccess?,
        askArchive: Boolean = false,
    ) {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val model = model(archives, askArchive)
            composeRule.setContent {
                OrbinTheme {
                    ThreadWithArchive(model, onClose = {})
                }
            }
            composeRule.waitForIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }
}

private fun model(
    archives: ArchiveAccess?,
    askArchive: Boolean,
): ThreadViewModel {
    val key = ThreadKey(ProviderId("p"), BoardId("g"), ThreadId(1))
    return ThreadViewModel(
        sites =
            object : ProviderRegistry {
                override fun all(): List<ImageBoardProvider> = emptyList()

                override fun get(id: ProviderId): ImageBoardProvider? = null

                override fun default(): ImageBoardProvider = error("none")
            },
        key = key,
        title = "Gone",
        ports =
            ThreadReaderPorts(
                threads =
                    object : ThreadRepository {
                        override fun observeThread(
                            key: ThreadKey,
                            forceRefresh: Boolean,
                        ): Flow<OrbinResult<Thread>> = flowOf(OrbinResult.Failure(DataError.NotFound()))

                        override suspend fun refreshThread(
                            provider: ProviderId,
                            board: BoardId,
                            thread: ThreadId,
                            forceRefresh: Boolean,
                        ): OrbinResult<Thread> = OrbinResult.Failure(DataError.NotFound())
                    },
                bookmarks = QuietBookmarks(),
                memory = InMemoryThreadMemoryRepository(),
                history = QuietHistory(),
                savedThreads = QuietSaved(),
                settings =
                    flowOf(
                        AppSettings(
                            threadReading = ThreadReadingSettings(deletedThreadArchive = askArchive),
                        ),
                    ),
            ),
        archives = archives,
    )
}

private class QuietSaved : SavedThreadRepository {
    override fun observeSaved(): Flow<List<SavedThreadSummary>> = flowOf(emptyList())

    override fun isSaved(key: ThreadKey): Flow<Boolean> = flowOf(false)

    override suspend fun save(thread: Thread) = Unit

    override suspend fun load(key: ThreadKey): Thread? = null

    override suspend fun forget(key: ThreadKey) = Unit
}

private class QuietHistory : HistoryRepository {
    override fun observeHistory(): Flow<List<HistoryEntry>> = flowOf(emptyList())

    override fun observeVisitedKeys(): Flow<Set<ThreadKey>> = flowOf(emptySet())

    override suspend fun getEntry(key: ThreadKey): HistoryEntry? = null

    override suspend fun record(entry: HistoryEntry) = Unit

    override suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: PostId,
        offsetPx: Int,
    ) = Unit

    override suspend fun clear() = Unit
}

private class QuietBookmarks : BookmarkRepository {
    override fun observeBookmarks(): Flow<List<Bookmark>> = flowOf(emptyList())

    override fun observeBookmark(key: ThreadKey): Flow<Bookmark?> = flowOf(null)

    override suspend fun getBookmark(key: ThreadKey): Bookmark? = null

    override suspend fun addBookmark(bookmark: Bookmark) = Unit

    override suspend fun removeBookmark(key: ThreadKey) = Unit

    override suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    ) = Unit

    override suspend fun markRead(key: ThreadKey) = Unit

    override suspend fun watchedBookmarks(): List<Bookmark> = emptyList()

    override suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    ) = Unit
}
