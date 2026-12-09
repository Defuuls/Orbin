package com.orbin.presentation.library

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.DownloadStatus
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.MediaLibraryRecord
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId
import com.orbin.domain.bookmarks.BookmarkStatusRefresher
import com.orbin.domain.repository.InMemoryMediaLibraryRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.presentation.FakeSite
import com.orbin.presentation.FakeSiteRegistry
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.presentation.runOnMain
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ProviderException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @Test
    fun libraryFlagStaysOff() {
        assertFalse(ScreenFlags.LIBRARY)
    }

    @Test
    fun selectTabShowsThatSectionAndDoesNotRefreshHistory() =
        runOnMain {
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("a", thread = 1, watched = true),
                            bookmark("b", thread = 2, watched = false),
                        ),
                )
            advanceUntilIdle()
            val fetches = harness.fetches
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.SAVED))
            advanceUntilIdle()
            assertEquals(listOf("a", "b"), harness.page().threads.map { it.title })
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.HISTORY))
            advanceUntilIdle()
            assertEquals(LibraryTab.HISTORY, harness.page().tab)
            assertEquals(fetches, harness.fetches)
        }

    @Test
    fun openThreadReportsTheSourceQualifiedThread() =
        runOnMain {
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("same", provider = "alpha", thread = 7),
                            bookmark("same", provider = "beta", thread = 7),
                        ),
                )
            advanceUntilIdle()
            val effects = mutableListOf<LibraryEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                harness.model.effects.collect { effects += it }
            }
            val beta = harness.page().threads.first { it.providerId == "beta" }
            harness.model.onIntent(LibraryIntent.OpenThread(beta.id))
            advanceUntilIdle()
            val opened = assertIs<LibraryEffect.OpenThread>(effects.single())
            assertEquals("beta", opened.providerId)
            assertEquals(7L, opened.threadId)
        }

    @Test
    fun removeThreadDropsABookmarkOrAHistoryEntry() =
        runOnMain {
            val visited = history("visit")
            val harness = harness(bookmarks = listOf(bookmark("keep")), history = listOf(visited))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.HISTORY))
            advanceUntilIdle()
            harness.model.onIntent(
                LibraryIntent.RemoveThread(
                    harness
                        .page()
                        .threads
                        .single()
                        .id,
                ),
            )
            advanceUntilIdle()
            assertTrue(
                harness.history.items.value
                    .isEmpty(),
            )
            assertEquals(1, harness.bookmarks.items.value.size)
        }

    @Test
    fun markReadUpdatesMemoryAndTheBookmark() =
        runOnMain {
            val harness = harness(bookmarks = listOf(bookmark("a", replies = 4, seen = 1)))
            advanceUntilIdle()
            val id =
                harness
                    .page()
                    .threads
                    .single()
                    .id
            harness.model.onIntent(LibraryIntent.MarkRead(id))
            advanceUntilIdle()
            assertEquals(listOf(libraryKey("site", "g", 1)), harness.bookmarks.marked)
            assertEquals(4, harness.memory.get(libraryKey("site", "g", 1)).acknowledgedReplyCount)
            assertEquals(
                0,
                harness
                    .page()
                    .threads
                    .single()
                    .unread,
            )
        }

    @Test
    fun markReadSkipsTheBookmarkWhenHistoryIsSessionOnly() =
        runOnMain {
            val harness =
                harness(
                    bookmarks = listOf(bookmark("a", replies = 3, seen = 0)),
                    settings = AppSettings(historySessionOnly = true),
                )
            advanceUntilIdle()
            harness.model.onIntent(
                LibraryIntent.MarkRead(
                    harness
                        .page()
                        .threads
                        .single()
                        .id,
                ),
            )
            advanceUntilIdle()
            assertTrue(harness.bookmarks.marked.isEmpty())
            assertEquals(3, harness.memory.get(libraryKey("site", "g", 1)).acknowledgedReplyCount)
        }

    @Test
    fun markAllReadCoversEveryWatchedThread() =
        runOnMain {
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("a", thread = 1, replies = 2),
                            bookmark("b", thread = 2, replies = 5),
                        ),
                )
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.MarkAllRead)
            advanceUntilIdle()
            assertEquals(2, harness.bookmarks.marked.size)
        }

    @Test
    fun toggleOrderFlipsNewestFirst() =
        runOnMain {
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("older", thread = 1, at = 100),
                            bookmark("newer", thread = 2, at = 200),
                        ),
                )
            advanceUntilIdle()
            assertEquals(listOf("newer", "older"), harness.page().threads.map { it.title })
            harness.model.onIntent(LibraryIntent.ToggleOrder)
            advanceUntilIdle()
            assertFalse(harness.page().newestFirst)
            assertEquals(listOf("older", "newer"), harness.page().threads.map { it.title })
        }

    @Test
    fun refreshForcesAnotherStatusCheck() =
        runOnMain {
            val harness = harness(bookmarks = listOf(bookmark("a")))
            advanceUntilIdle()
            val afterOpen = harness.fetches
            assertTrue(afterOpen >= 1)
            harness.model.onIntent(LibraryIntent.Refresh)
            advanceUntilIdle()
            assertTrue(harness.fetches > afterOpen)
        }

    @Test
    fun requestClearDoesNotRemoveUntilConfirmed() =
        runOnMain {
            val harness = harness(bookmarks = listOf(bookmark("a")))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.RequestClear)
            advanceUntilIdle()
            assertTrue(harness.page().pendingClear)
            assertEquals(1, harness.bookmarks.items.value.size)
            harness.model.onIntent(LibraryIntent.DismissClear)
            advanceUntilIdle()
            assertFalse(harness.page().pendingClear)
            assertEquals(1, harness.bookmarks.items.value.size)
            harness.model.onIntent(LibraryIntent.RequestClear)
            harness.model.onIntent(LibraryIntent.ConfirmClear)
            advanceUntilIdle()
            assertTrue(
                harness.bookmarks.items.value
                    .isEmpty(),
            )
        }

    @Test
    fun removeDeletedDropsOnlyDeletedBookmarks() =
        runOnMain {
            val live = bookmark("live", thread = 1)
            val gone = bookmark("gone", thread = 2).copy(availability = com.orbin.core.model.ThreadAvailability.DELETED)
            val harness = harness(bookmarks = listOf(live, gone))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.RemoveDeleted)
            advanceUntilIdle()
            assertEquals(
                listOf("live"),
                harness.bookmarks.items.value
                    .map { it.title },
            )
        }

    @Test
    fun retryTransferAsksForThatDownload() =
        runOnMain {
            val failed = DownloadRecord(7, "https://files.example/a.webm", "a.webm", DownloadStatus.FAILED, 10)
            val harness = harness(downloads = listOf(failed))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.RetryTransfer(7))
            advanceUntilIdle()
            assertEquals(listOf(7L), harness.downloads.retried)
        }

    @Test
    fun removeFileDropsTheSavedFile() =
        runOnMain {
            val media = InMemoryMediaLibraryRepository()
            media.put(file("clip", "clip.webm"))
            val harness = harness(media = media)
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.RemoveFile("clip"))
            advanceUntilIdle()
            assertEquals(null, media.get("clip"))
        }

    @Test
    fun revealFileRemembersTheCoverWasOpened() =
        runOnMain {
            val media = InMemoryMediaLibraryRepository()
            media.put(file("secret", "secret.jpg", spoiler = true))
            val harness = harness(media = media)
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            assertTrue(
                harness
                    .page()
                    .files
                    .single()
                    .covered,
            )
            harness.model.onIntent(LibraryIntent.RevealFile("secret"))
            advanceUntilIdle()
            assertTrue("secret" in harness.page().revealedFileIds)
        }

    @Test
    fun openFileRevealsACoverBeforeItOpens() =
        runOnMain {
            val media = InMemoryMediaLibraryRepository()
            media.put(file("secret", "secret.jpg", spoiler = true))
            val harness = harness(media = media)
            val effects = mutableListOf<LibraryEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                harness.model.effects.collect { effects += it }
            }
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.OpenFile("secret"))
            advanceUntilIdle()
            assertTrue(effects.isEmpty())
            assertTrue("secret" in harness.page().revealedFileIds)
            harness.model.onIntent(LibraryIntent.OpenFile("secret"))
            advanceUntilIdle()
            assertEquals("secret", assertIs<LibraryEffect.OpenFile>(effects.single()).id)
        }

    @Test
    fun scrollToTopBumpsTheToken() =
        runOnMain {
            val harness = harness()
            advanceUntilIdle()
            val token = harness.page().scrollToken
            harness.model.onIntent(LibraryIntent.ScrollToTop)
            advanceUntilIdle()
            assertEquals(token + 1, harness.page().scrollToken)
        }

    @Test
    fun watchedIsTheWatchedSubsetAndHistoryUsesVisitTime() =
        runOnMain {
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("watched", thread = 1, watched = true),
                            bookmark("saved", thread = 2, watched = false),
                        ),
                    history = listOf(history("visited", thread = 3, at = 50), history("earlier", thread = 4, at = 10)),
                )
            advanceUntilIdle()
            assertEquals(listOf("watched"), harness.page().threads.map { it.title })
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.HISTORY))
            advanceUntilIdle()
            assertEquals(listOf("visited", "earlier"), harness.page().threads.map { it.title })
        }

    @Test
    fun thePermanentFilterHidesThreadsBoardsDownloadsAndFiles() =
        runOnMain {
            val blockedBoard =
                Board(BoardId("x"), title = "x", description = "lolicon")
            val media = InMemoryMediaLibraryRepository()
            media.put(file("bad", "cp.jpg"))
            media.put(file("ok", "cat.jpg"))
            val harness =
                harness(
                    bookmarks =
                        listOf(
                            bookmark("fine"),
                            bookmark("lolicon art", thread = 2),
                            bookmark("on a blocked board", thread = 3, board = "x"),
                        ),
                    downloads =
                        listOf(
                            DownloadRecord(1, "https://files.example/cp.webm", "cp.webm", DownloadStatus.COMPLETED, 1),
                            DownloadRecord(2, "https://files.example/cat.jpg", "cat.jpg", DownloadStatus.COMPLETED, 2),
                        ),
                    media = media,
                    boards = mapOf(ProviderId("site") to listOf(blockedBoard)),
                )
            advanceUntilIdle()
            assertEquals(listOf("fine"), harness.page().threads.map { it.title })
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            assertEquals(listOf("cat.jpg"), harness.page().transfers.map { it.fileName })
            assertEquals(listOf("cat.jpg"), harness.page().files.map { it.fileName })
        }

    @Test
    fun openingRefreshesDownloadStatuses() =
        runOnMain {
            val harness = harness()
            advanceUntilIdle()
            assertEquals(1, harness.downloads.refreshes)
        }

    @Test
    fun savedFilesStayHiddenWhenTheSavedFilesSettingIsOff() =
        runOnMain {
            val media = InMemoryMediaLibraryRepository()
            media.put(file("clip", "clip.webm"))
            val harness = harness(media = media, settings = AppSettings(showSavedMediaTab = false))
            advanceUntilIdle()
            harness.model.onIntent(LibraryIntent.SelectTab(LibraryTab.DOWNLOADS))
            advanceUntilIdle()
            assertTrue(harness.page().files.isEmpty())
            assertFalse(harness.page().showSavedFiles)
        }

    private fun kotlinx.coroutines.test.TestScope.harness(
        bookmarks: List<Bookmark> = emptyList(),
        history: List<HistoryEntry> = emptyList(),
        downloads: List<DownloadRecord> = emptyList(),
        media: InMemoryMediaLibraryRepository = InMemoryMediaLibraryRepository(),
        settings: AppSettings = AppSettings(),
        boards: Map<ProviderId, List<Board>> = emptyMap(),
        initial: LibraryTab = LibraryTab.WATCHED,
    ): Harness {
        val saved = LibraryBookmarks(bookmarks)
        val visited = LibraryHistory(history)
        val transfers = LibraryDownloads(downloads)
        val prefs = LibrarySettings(settings)
        val memory = InMemoryThreadMemoryRepository()
        var fetches = 0
        val statuses =
            BookmarkStatusRefresher(
                saved,
                fetch = {
                    fetches += 1
                    throw ProviderException.Network("offline")
                },
            )
        val sites = FakeSiteRegistry(listOf(FakeSite("site", name = "Example")))
        val model =
            LibraryViewModel(
                sites = sites,
                bookmarks = saved,
                history = visited,
                settings = prefs,
                memory = memory,
                boards = LibraryBoards(boards),
                media = media,
                downloads = transfers,
                statuses = statuses,
                worker = UnconfinedTestDispatcher(testScheduler),
                initialTab = initial,
            )
        return Harness(model, saved, visited, transfers, memory) { fetches }
    }

    private class Harness(
        val model: LibraryViewModel,
        val bookmarks: LibraryBookmarks,
        val history: LibraryHistory,
        val downloads: LibraryDownloads,
        val memory: InMemoryThreadMemoryRepository,
        private val readFetches: () -> Int,
    ) {
        val fetches: Int get() = readFetches()

        fun page(): LibraryPage {
            val state = model.state.value
            assertIs<ScreenState.Content<LibraryPage>>(state)
            return state.data
        }
    }
}

private fun bookmark(
    title: String,
    provider: String = "site",
    board: String = "g",
    thread: Long = 1,
    watched: Boolean = true,
    at: Long = 1_000,
    replies: Int = 0,
    seen: Int = 0,
): Bookmark =
    Bookmark(
        key = libraryKey(provider, board, thread),
        title = title,
        createdAtMillis = at,
        isWatched = watched,
        lastSeenReplyCount = seen,
        latestReplyCount = replies,
    )

private fun history(
    title: String,
    thread: Long = 1,
    at: Long = 1_000,
): HistoryEntry =
    HistoryEntry(
        key = libraryKey("site", "g", thread),
        title = title,
        lastVisitedMillis = at,
    )

private fun file(
    id: String,
    name: String,
    spoiler: Boolean = false,
): MediaLibraryRecord =
    MediaLibraryRecord(
        id = id,
        providerId = "site",
        boardId = "g",
        fileName = name,
        mediaType = if (name.endsWith(".webm")) MediaType.VIDEO else MediaType.IMAGE,
        storageKey = id,
        isSpoiler = spoiler,
        savedAtMillis = 1_000,
    )
