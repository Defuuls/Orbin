package com.orbin.ios

import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.provider.api.ImageBoardProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * Live iOS bridge connecting SwiftUI/UIKit native reader views in `iosApp` to `AppGraph` repositories
 * and providers without Compose Multiplatform dependencies.
 */
object NativeReaderController {
    init {
        AppGraph.scope.launch {
            AppGraph.settingsStore.settings
                .distinctUntilChangedBy { Triple(it.swipeSettings, it.swipeAnywhereToGoBack, it.nativeLaunchBoard) }
                .collect { settings ->
                    NativeGestureController.update(settings)
                }
        }
    }

    /**
     * The boards of every site, delivered as each site answers: [onUpdate] gets the rows so far,
     * whether sites are still loading, and a message naming any that failed.
     */
    @Suppress("TooGenericExceptionCaught")
    fun loadBoards(onUpdate: (List<NativeBoardRecord>, Boolean, String?) -> Unit) {
        AppGraph.scope.launch(Dispatchers.Default) {
            loadSites(AppGraph.providers, onUpdate) { provider ->
                val favorites = AppGraph.boardPreferences.observeFavoriteBoards(provider.metadata.id).first()
                val boards = provider.getBoards()
                nativeBoardRecords(provider.metadata, boards, favorites)
            }.also { NativeJumpController.remember(it) }
        }
    }

    /** All: new threads from the first boards each site lists, with the same filters as Home. */
    fun loadAllFeed(onUpdate: (List<NativeFeedRecord>, Boolean, String?) -> Unit) {
        loadFeed(providerId = null, boardCode = null, everyBoard = true, onUpdate = onUpdate)
    }

    fun loadFeed(
        providerId: String?,
        boardCode: String?,
        onUpdate: (List<NativeFeedRecord>, Boolean, String?) -> Unit,
    ) {
        loadFeed(providerId, boardCode, everyBoard = false, onUpdate = onUpdate)
    }

    private fun loadFeed(
        providerId: String?,
        boardCode: String?,
        everyBoard: Boolean,
        onUpdate: (List<NativeFeedRecord>, Boolean, String?) -> Unit,
    ) {
        AppGraph.scope.launch(Dispatchers.Default) {
            val bookmarks =
                AppGraph.bookmarks
                    .observeBookmarks()
                    .first()
                    .associateBy { it.key }
            val settings = AppGraph.settingsStore.settings.first()
            val now = Clock.System.now().toEpochMilliseconds()
            val sites = AppGraph.providers.filter { providerId == null || it.metadata.id.value == providerId }
            loadSites(sites, onUpdate) { provider ->
                val meta = provider.metadata
                // The board list says which boards are NSFW or filtered; without it, the feed
                // treats every board as NSFW while NSFW content is hidden, as the thread reader does.
                val directory = provider.getBoards().associateBy { it.id }
                val home = boardCode == null && !everyBoard
                val followed =
                    if (home) AppGraph.boardPreferences.observeSubscribedBoards(meta.id).first() else emptySet()
                val favorites =
                    if (home) AppGraph.boardPreferences.observeFavoriteBoards(meta.id).first() else emptySet()
                val boards =
                    nativeFeedBoards(boardCode, everyBoard, followed, favorites, directory.values)
                val results =
                    coroutineScope {
                        val deferred =
                            boards.map { boardId ->
                                async {
                                    try {
                                        val request = CatalogRequest(provider = meta.id, board = boardId)
                                        val threads = provider.getCatalog(request)
                                        val mapped =
                                            nativeFeedRecords(
                                                meta,
                                                directory[boardId],
                                                threads,
                                                bookmarks,
                                                settings,
                                                now,
                                            )
                                        Result.success(mapped)
                                    } catch (cancel: CancellationException) {
                                        throw cancel
                                    } catch (
                                        @Suppress("TooGenericExceptionCaught") failure: Exception,
                                    ) {
                                        Result.failure(failure)
                                    }
                                }
                            }
                        deferred.awaitAll()
                    }
                val rows = results.flatMap { it.getOrNull().orEmpty() }
                val firstFailure = results.firstNotNullOfOrNull { it.exceptionOrNull() }
                // One board failing is not the site failing; every board failing is.
                if (rows.isEmpty()) firstFailure?.let { throw it }
                rows
            }
        }
    }

    /** A Library section from bookmarks and history on the device; it needs no network. */
    fun loadLibrary(
        section: NativeLibraryKind,
        onResult: (List<NativeFeedRecord>) -> Unit,
    ) {
        AppGraph.scope.launch(Dispatchers.Default) {
            val bookmarks = AppGraph.bookmarks.observeBookmarks().first()
            val history = AppGraph.history.observeHistory().first()
            val providers = AppGraph.providers.associate { it.metadata.id.value to it.metadata }
            val now = Clock.System.now().toEpochMilliseconds()
            val records = nativeLibraryRecords(section, bookmarks, history, providers, now)
            withContext(Dispatchers.Main) { onResult(records) }
        }
    }

    /**
     * Loads every site in [sites] at once and reports after each one: the rows so far in site
     * order, whether any site is still loading, and which failed and why. Returns all rows.
     */
    private suspend fun <T> loadSites(
        sites: List<ImageBoardProvider>,
        onUpdate: (List<T>, Boolean, String?) -> Unit,
        load: suspend (ImageBoardProvider) -> List<T>,
    ): List<T> {
        if (sites.isEmpty()) {
            withContext(Dispatchers.Main) { onUpdate(emptyList(), false, null) }
            return emptyList()
        }
        val results = MutableList<List<T>?>(sites.size) { null }
        val failures = mutableListOf<NativeSiteFailure>()
        val lock = Mutex()
        coroutineScope {
            sites.forEachIndexed { index, provider ->
                launch(Dispatchers.Default) {
                    val outcome =
                        try {
                            Result.success(load(provider))
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (
                            @Suppress("TooGenericExceptionCaught") failure: Exception,
                        ) {
                            Result.failure(failure)
                        }
                    val siteRows = outcome.getOrNull()
                    val siteFailure =
                        outcome.exceptionOrNull()?.let { failure ->
                            NativeSiteFailure(
                                provider.metadata.displayName,
                                failure.readable(),
                                failure.browserFailureCause() == BrowserFailureCause.NETWORK,
                            )
                        }
                    val (snapshot, failureSnapshot) =
                        lock.withLock {
                            if (siteRows != null) results[index] = siteRows
                            if (siteFailure != null) failures += siteFailure
                            results.toList() to failures.toList()
                        }
                    val flattened = snapshot.filterNotNull().flatten()
                    val stillPending = snapshot.count { it != null } + failureSnapshot.size < sites.size
                    val message = nativeLoadFailureMessage(failureSnapshot, flattened.isNotEmpty())
                    withContext(Dispatchers.Main) { onUpdate(flattened, stillPending, message) }
                }
            }
        }
        return results.filterNotNull().flatten()
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadThread(
        providerId: String,
        boardCode: String,
        threadId: Long,
        onResult: (List<NativePostRecord>) -> Unit,
    ) {
        AppGraph.scope.launch(Dispatchers.Default) {
            var delivered = false
            try {
                val provider = AppGraph.providers.firstOrNull { it.metadata.id.value == providerId }
                if (provider == null) {
                    delivered = true
                    withContext(Dispatchers.Main) { onResult(emptyList()) }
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
                    delivered = true
                    withContext(Dispatchers.Main) { onResult(emptyList()) }
                    return@launch
                }
                NativeUiThreads.remember(thread)
                val key = ThreadKey(ProviderId(providerId), BoardId(boardCode), ThreadId(threadId))
                val memory = AppGraph.threadMemory.get(key)
                val now = Clock.System.now().toEpochMilliseconds()
                val mapped = nativePostRecords(key, thread.allPosts, memory, now)
                AppGraph.threadMemory.update(key) { nativeMemoryAfterVisit(it, thread.allPosts) }
                delivered = true
                withContext(Dispatchers.Main) { onResult(mapped) }
            } finally {
                if (!delivered) {
                    withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) {
                        onResult(emptyList())
                    }
                }
            }
        }
    }

    fun toggleWatch(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) = toggleWatch(providerId, boardCode, threadId, title, onComplete = null)

    fun toggleWatch(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
        onComplete: (() -> Unit)?,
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
            if (onComplete != null) {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }

    fun toggleBookmark(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
    ) = toggleBookmark(providerId, boardCode, threadId, title, onComplete = null)

    fun toggleBookmark(
        providerId: String,
        boardCode: String,
        threadId: Long,
        title: String,
        onComplete: (() -> Unit)?,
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
            } else {
                AppGraph.bookmarks.removeBookmark(key)
            }
            if (onComplete != null) {
                withContext(Dispatchers.Main) { onComplete() }
            }
        }
    }
}
