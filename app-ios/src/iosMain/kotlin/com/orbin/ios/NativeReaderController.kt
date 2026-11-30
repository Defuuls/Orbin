package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Live iOS bridge connecting SwiftUI/UIKit native reader views in `iosApp` to `AppGraph` repositories
 * and providers without Compose Multiplatform dependencies.
 */
object NativeReaderController {
    private var cachedEnabled: Boolean = false
    private var onEnabledChanged: ((Boolean) -> Unit)? = null

    init {
        AppGraph.scope.launch {
            AppGraph.settingsStore.settings.collect { settings ->
                val enabled = nativeReaderEnabled(settings)
                val changed = cachedEnabled != enabled
                cachedEnabled = enabled
                if (changed) {
                    onEnabledChanged?.invoke(cachedEnabled)
                }
                NativeGestureController.update(settings)
            }
        }
    }

    fun isNativeReaderEnabled(): Boolean = cachedEnabled

    fun observeNativeReaderEnabled(listener: (Boolean) -> Unit) {
        onEnabledChanged = listener
        listener(cachedEnabled)
    }

    fun setNativeReaderEnabled(enabled: Boolean) {
        val changed = cachedEnabled != enabled
        cachedEnabled = enabled
        if (changed) {
            onEnabledChanged?.invoke(enabled)
        }
        AppGraph.scope.launch {
            AppGraph.settingsStore.setUsePlatformNativeUi(enabled)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadBoards(onResult: (List<NativeBoardRecord>) -> Unit) {
        AppGraph.scope.launch {
            val settings = AppGraph.settingsStore.settings.first()
            val result = mutableListOf<NativeBoardRecord>()
            for (provider in AppGraph.providers) {
                val favorites = AppGraph.boardPreferences.observeFavoriteBoards(provider.metadata.id).first()
                val boards =
                    try {
                        provider.getBoards()
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyList()
                    }
                result += nativeBoardRecords(provider.metadata, boards, favorites, settings)
            }
            NativeJumpController.remember(result.toList())
            onResult(result)
        }
    }

    /** All: new threads from the first boards each site lists, with the same filters as Home. */
    fun loadAllFeed(onResult: (List<NativeFeedRecord>) -> Unit) {
        loadFeed(providerId = null, boardCode = null, everyBoard = true, onResult = onResult)
    }

    fun loadFeed(
        providerId: String?,
        boardCode: String?,
        onResult: (List<NativeFeedRecord>) -> Unit,
    ) {
        loadFeed(providerId, boardCode, everyBoard = false, onResult = onResult)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun loadFeed(
        providerId: String?,
        boardCode: String?,
        everyBoard: Boolean,
        onResult: (List<NativeFeedRecord>) -> Unit,
    ) {
        AppGraph.scope.launch {
            val allBookmarks = AppGraph.bookmarks.observeBookmarks().first()
            val bookmarks = allBookmarks.associateBy { it.key }
            val settings = AppGraph.settingsStore.settings.first()
            val feed = mutableListOf<NativeFeedRecord>()
            val now = Clock.System.now().toEpochMilliseconds()
            for (provider in AppGraph.providers) {
                val meta = provider.metadata
                if (providerId != null && meta.id.value != providerId) continue
                // The board list says which boards are NSFW or filtered; without it, the feed
                // treats every board as NSFW while NSFW content is hidden, as the thread reader does.
                val directory =
                    try {
                        provider.getBoards().associateBy { it.id }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        emptyMap()
                    }
                val subscribed =
                    if (boardCode == null && !everyBoard) {
                        AppGraph.boardPreferences.observeSubscribedBoards(meta.id).first()
                    } else {
                        emptySet()
                    }
                for (boardId in nativeFeedBoards(boardCode, everyBoard, subscribed, directory.values, settings)) {
                    val board = directory[boardId]
                    if (nativeFeedSkipsBoard(board, settings)) continue
                    val threads =
                        try {
                            provider.getCatalog(CatalogRequest(provider = meta.id, board = boardId))
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            emptyList()
                        }
                    feed += nativeFeedRecords(meta, board, threads, bookmarks, settings, now)
                }
            }
            onResult(feed)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadThread(
        providerId: String,
        boardCode: String,
        threadId: Long,
        onResult: (List<NativePostRecord>) -> Unit,
    ) {
        AppGraph.scope.launch {
            val provider = AppGraph.providers.firstOrNull { it.metadata.id.value == providerId }
            if (provider == null) {
                onResult(emptyList())
                return@launch
            }
            val thread =
                try {
                    provider.getThread(BoardId(boardCode), ThreadId(threadId))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            if (thread == null) {
                onResult(emptyList())
                return@launch
            }
            NativeUiThreads.remember(thread)
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val memory = AppGraph.threadMemory.get(key)
            val now = Clock.System.now().toEpochMilliseconds()
            val mapped = nativePostRecords(key, thread.allPosts, memory, now)
            AppGraph.threadMemory.update(key) { nativeMemoryAfterVisit(it, thread.allPosts) }
            onResult(mapped)
        }
    }

    fun toggleWatch(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) {
        AppGraph.scope.launch {
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val existing = AppGraph.bookmarks.getBookmark(key)
            if (existing == null) {
                AppGraph.bookmarks.addBookmark(
                    Bookmark(
                        key = key,
                        title = title,
                        thumbnailUrl = null,
                        createdAtMillis = 0L,
                        isWatched = true,
                    ),
                )
            } else {
                AppGraph.bookmarks.setWatched(key, !existing.isWatched)
            }
        }
    }

    fun toggleBookmark(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) {
        AppGraph.scope.launch {
            val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
            val existing = AppGraph.bookmarks.getBookmark(key)
            if (existing == null) {
                AppGraph.bookmarks.addBookmark(
                    Bookmark(
                        key = key,
                        title = title,
                        thumbnailUrl = null,
                        createdAtMillis = 0L,
                        isWatched = false,
                    ),
                )
            } else if (!existing.isWatched) {
                AppGraph.bookmarks.removeBookmark(key)
            }
        }
    }
}
