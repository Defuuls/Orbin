package com.orbin.ios

import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.core.common.result.BrowserFailureCause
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
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Live iOS bridge connecting SwiftUI/UIKit native reader views in `iosApp` to `AppGraph` repositories
 * and providers without Compose Multiplatform dependencies.
 */
object NativeReaderController {
    /** A feed reads several catalogs per site, so each site gets longer than a single request. */
    private val FEED_SITE_TIMEOUT: Duration = 60.seconds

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
            loadSites(sites, onUpdate, perSiteTimeout = FEED_SITE_TIMEOUT) { provider ->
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
     * Loads the sites in [sites], at most [FanOut.MAX_PARALLEL] at a time, each within
     * [perSiteTimeout], and reports after each one: the rows so far in site order, whether any site
     * is still loading, and which failed and why. Returns all rows.
     */
    private suspend fun <T> loadSites(
        sites: List<ImageBoardProvider>,
        onUpdate: (List<T>, Boolean, String?) -> Unit,
        perSiteTimeout: Duration = FanOut.PER_SITE_TIMEOUT,
        load: suspend (ImageBoardProvider) -> List<T>,
    ): List<T> {
        if (sites.isEmpty()) {
            withContext(Dispatchers.Main) { onUpdate(emptyList(), false, null) }
            return emptyList()
        }
        val results = MutableList<List<T>?>(sites.size) { null }
        val failures = mutableListOf<NativeSiteFailure>()
        // FanOut reports one site at a time, so these lists need no lock of their own.
        FanOut.run(
            sites,
            perSiteTimeout = perSiteTimeout,
            onOutcome = { index, outcome ->
                when (outcome) {
                    is FanOutOutcome.Done -> results[index] = outcome.value
                    is FanOutOutcome.Failed ->
                        failures +=
                            NativeSiteFailure(
                                outcome.site.metadata.displayName,
                                outcome.error.readable(),
                                outcome.error.browserFailureCause() == BrowserFailureCause.NETWORK,
                            )
                }
                val rows = results.filterNotNull().flatten()
                val stillPending = results.count { it != null } + failures.size < sites.size
                val message = nativeLoadFailureMessage(failures.toList(), rows.isNotEmpty())
                withContext(Dispatchers.Main) { onUpdate(rows, stillPending, message) }
            },
        ) { provider -> withContext(Dispatchers.Default) { load(provider) } }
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
