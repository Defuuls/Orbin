package com.orbin.feature.thread

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.dispatchers.Dispatcher
import com.orbin.core.common.dispatchers.OrbinDispatcher
import com.orbin.core.common.network.NetworkMonitor
import com.orbin.core.common.network.StaticNetworkMonitor
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.MediaType
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.downloadContext
import com.orbin.core.model.matchesFilterTokens
import com.orbin.core.model.nextLiveRefreshDelayMs
import com.orbin.core.model.withNsfwMediaCovered
import com.orbin.core.model.withViolentMediaCovered
import com.orbin.core.reader.ThreadPresentationCache
import com.orbin.core.reader.knownPostIds
import com.orbin.core.reader.readerRows
import com.orbin.core.reader.visibleMediaIndices
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DisabledThreadArchive
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.InMemoryThreadMemoryRepository
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.domain.repository.ThreadArchiveRepository
import com.orbin.domain.repository.ThreadMemoryRepository
import com.orbin.domain.usecase.ObserveThreadUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Observes a thread, records reading history, and owns reader actions/state. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ThreadViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val observeThread: ObserveThreadUseCase,
        private val bookmarkRepository: BookmarkRepository,
        private val downloadRepository: DownloadRepository,
        private val historyRepository: HistoryRepository,
        private val settingsRepository: SettingsRepository,
        private val savedThreadRepository: SavedThreadRepository,
        private val threadArchive: ThreadArchiveRepository = DisabledThreadArchive,
        @Dispatcher(
            OrbinDispatcher.Default,
        ) private val presentationDispatcher: CoroutineDispatcher = Dispatchers.Default,
        private val threadMemoryRepository: ThreadMemoryRepository = InMemoryThreadMemoryRepository(),
        networkMonitor: NetworkMonitor = StaticNetworkMonitor(),
    ) : ViewModel() {
        val title: String = savedStateHandle.get<String>("title").orEmpty()

        private val provider = ProviderId(savedStateHandle.get<String>("provider").orEmpty())
        private val board = BoardId(savedStateHandle.get<String>("board").orEmpty())
        private val threadId = ThreadId(savedStateHandle.get<Long>("thread") ?: 0L)
        private val key = ThreadKey(provider, board, threadId)
        private val readingActions =
            ThreadReadingActions(key, viewModelScope, threadMemoryRepository, historyRepository)
        private val _readerMemory = MutableStateFlow(ThreadMemory(key))
        val readerMemory = _readerMemory.asStateFlow()
        val readerPreferences =
            settingsRepository.settings.stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                AppSettings.Default,
            )
        val isMetered: StateFlow<Boolean> =
            networkMonitor.isMetered
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)
        val isDataSaver: StateFlow<Boolean> =
            networkMonitor.isDataSaver
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)
        private val _revealedPosts = MutableStateFlow<Set<Long>>(emptySet())
        val revealedPosts = _revealedPosts.asStateFlow()

        val threadWebUrl: String?
            get() = observeThread.threadWebUrl(key)

        private var loadedThread: Thread? = null
        private val presentationCache = ThreadPresentationCache()
        private var lastSuccess: ThreadUiState.Success? = null
        private var settledAttempt: Int? = null
        private var settledState: ThreadUiState? = null

        private val _initialScrollPosition = MutableStateFlow<ThreadScrollPosition?>(null)
        val initialScrollPosition: StateFlow<ThreadScrollPosition?> = _initialScrollPosition.asStateFlow()

        private val _initialScrollLoaded = MutableStateFlow(false)
        val initialScrollLoaded: StateFlow<Boolean> = _initialScrollLoaded.asStateFlow()

        private var scrollPersistJob: Job? = null
        private var pendingRowPath: String? = null

        init {
            viewModelScope.launch {
                // Match Orbin Minimal's navigation semantics: the provider attached to the thread
                // becomes the browsing context, so backing out of a BBW Chan thread does not fall
                // through to the registry default (4chan) on provider-driven screens.
                settingsRepository.setActiveProviderId(provider)

                val existing = historyRepository.getEntry(key)
                val memory = threadMemoryRepository.get(key)
                _readerMemory.value = memory
                _initialScrollPosition.value =
                    if (!settingsRepository.settings.first().autoScrollToLastSeen) {
                        null
                    } else {
                        memory.anchorPostId?.let { ThreadScrollPosition(PostId(it), memory.offsetPx) }
                            ?: existing?.lastReadPostId?.let { ThreadScrollPosition(it, existing.lastReadOffsetPx) }
                    }
                readingActions.lastPersistedPosition = _initialScrollPosition.value
                _initialScrollLoaded.value = true
                threadMemoryRepository.observe(key).collect { _readerMemory.value = it }
            }
        }

        private val _exportMessage = MutableStateFlow<String?>(null)
        val exportMessage: StateFlow<String?> = _exportMessage.asStateFlow()

        private val reloads = MutableStateFlow(0)
        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

        // Reader tag filters and the media-type filter are gone; the permanent filter still applies.
        val uiState: StateFlow<ThreadUiState> =
            reloads
                .flatMapLatest { attempt ->
                    val settled = settledState?.takeIf { settledAttempt == attempt }
                    if (settled != null) {
                        flowOf(settled)
                    } else {
                        observeThread(provider, board, threadId, forceRefresh = attempt > 0)
                            .mapLatest { result ->
                                val state =
                                    when (result) {
                                        is OrbinResult.Success -> stateForLoadedThread(result.data)
                                        is OrbinResult.Failure -> stateForFailure(result.error)
                                    }
                                _isRefreshing.value = false
                                settledAttempt = attempt
                                settledState = state
                                state
                            }
                    }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ThreadUiState.Loading)

        private suspend fun stateForLoadedThread(thread: Thread): ThreadUiState {
            val presentation = presentationCache.prepareVisible(thread, dispatcher = presentationDispatcher)
            if (presentation == null) {
                lastSuccess = null
                return ThreadUiState.Blocked
            }
            onThreadLoaded(presentation.thread, thread)
            return ThreadUiState.Success(presentation.thread, presentation).also { lastSuccess = it }
        }

        private suspend fun stateForFailure(error: DataError): ThreadUiState {
            lastSuccess?.let { return it.copy(refreshFailure = error) }
            val rawSaved = savedThreadRepository.load(key) ?: return ThreadUiState.Error(error.message, error)
            val options = settingsRepository.settings.first()
            // An offline copy has no trusted board classification. Keep its media covered until
            // current provider metadata is available, while preserving the provider's own spoiler.
            val saved =
                rawSaved
                    .withViolentMediaCovered(options.coverViolentMedia)
                    .withNsfwMediaCovered(options.coverNsfwMedia)
            val presentation =
                presentationCache.prepareVisible(
                    saved,
                    fromSavedCopy = true,
                    dispatcher = presentationDispatcher,
                ) ?: return ThreadUiState.Blocked
            val offlineIds = presentation.thread.allPosts.mapTo(mutableSetOf()) { it.id.value }
            threadMemoryRepository.update(key) {
                it.copy(
                    knownPostIds = it.knownPostIds + offlineIds,
                    seenPostIds = it.seenPostIds + presentation.thread.originalPost.id.value,
                )
            }
            return ThreadUiState
                .Success(
                    thread = presentation.thread,
                    presentation = presentation,
                    fromSavedCopy = true,
                ).also { lastSuccess = it }
        }

        val bookmark: StateFlow<Bookmark?> =
            bookmarkRepository
                .observeBookmark(key)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        val isBookmarked: StateFlow<Boolean> =
            bookmark
                .map { it != null }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        /** Saving a thread does not subscribe to reply notifications. */
        val isWatching: StateFlow<Boolean> =
            bookmark
                .map { it?.isWatched == true }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        private val _firstUnreadPostId = MutableStateFlow<PostId?>(null)

        val firstUnreadPostId: StateFlow<PostId?> =
            combine(readerMemory, uiState) { memory, state ->
                val success = state as? ThreadUiState.Success
                success
                    ?.thread
                    ?.replies
                    ?.firstOrNull { it.id.value !in memory.seenPostIds }
                    ?.id
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

        fun refresh() {
            _isRefreshing.value = true
            reloads.update { it + 1 }
        }

        fun toggleBookmark() {
            viewModelScope.launch {
                val existing = bookmarkRepository.getBookmark(key)
                if (existing == null) {
                    bookmarkRepository.addBookmark(currentBookmark().copy(isWatched = false))
                } else if (!existing.isWatched) {
                    bookmarkRepository.removeBookmark(key)
                }
            }
        }

        /** Watching can be disabled without deleting the thread from Saved. */
        fun toggleWatch() {
            viewModelScope.launch {
                val existing = bookmarkRepository.getBookmark(key)
                if (existing == null) {
                    bookmarkRepository.addBookmark(currentBookmark().copy(isWatched = true))
                } else {
                    bookmarkRepository.setWatched(key, !existing.isWatched)
                }
            }
        }

        fun downloadAllMedia(videosOnly: Boolean = false) {
            // Read from the state backing the screen instead of loadedThread. The latter is only
            // populated by a successful network result, so a thread restored from its saved copy
            // rendered normally but made this action silently return without downloading anything.
            // Duplicate skips are handled when the download is queued.
            val success = uiState.value as? ThreadUiState.Success ?: return
            val thread = success.thread
            val threadTitle = title.ifBlank { thread.subject }
            viewModelScope.launch {
                val options = settingsRepository.settings.first()
                val memory = threadMemoryRepository.get(key)
                val attachments =
                    withContext(presentationDispatcher) {
                        val allowed =
                            success.presentation
                                .visibleMediaIndices(
                                    options,
                                    memory,
                                    revealedPosts.value,
                                ).toSet()
                        thread.allPosts
                            .flatMap { post -> post.attachments.map { post.id to it } }
                            .filterIndexed { index, (_, attachment) ->
                                index in allowed &&
                                    (!videosOnly || attachment.type == MediaType.VIDEO)
                            }
                    }
                attachments.forEach { (postId, attachment) ->
                    downloadRepository.enqueue(
                        url = attachment.sourceUrl,
                        fileName = attachment.downloadFileName(key),
                        boardId = board.value,
                        threadId = threadId.value,
                        threadTitle = threadTitle,
                        mediaContext = attachment.downloadContext(thread.key, postId.value),
                        privateTarget = options.privateSavedFiles,
                    )
                }
                _exportMessage.value =
                    when (attachments.size) {
                        0 -> "No matching media to download"
                        1 -> "Queued 1 file for download"
                        else -> "Queued ${attachments.size} files for download"
                    }
            }
        }

        private val _archiving = MutableStateFlow(false)

        /** True while the whole thread is being saved as a page, so the action can't run twice. */
        val archiving: StateFlow<Boolean> = _archiving.asStateFlow()

        /**
         * Saves the whole thread to Downloads/Orbin as a .zip: an `index.html` that opens in any
         * browser, its stylesheet, and every file and thumbnail in the thread.
         */
        fun saveThreadPage() {
            val thread = (uiState.value as? ThreadUiState.Success)?.thread ?: return
            if (_archiving.value) return
            _archiving.value = true
            viewModelScope.launch {
                _exportMessage.value = "Saving the thread page…"
                val result = runCatching { threadArchive.archive(thread) }
                val archive = result.getOrNull()
                _exportMessage.value =
                    when {
                        archive == null -> "Couldn't save the thread page"
                        !downloadRepository.saveFile(archive.path, archive.fileName, ZIP_MIME_TYPE) ->
                            "Couldn't save the thread page to Downloads"
                        archive.savedMedia < archive.totalMedia ->
                            "Saved ${archive.fileName} (${archive.savedMedia} of ${archive.totalMedia} files)"
                        else -> "Saved ${archive.fileName} to Downloads/Orbin"
                    }
                archive?.let { runCatching { File(it.path).delete() } }
                _archiving.value = false
            }
        }

        val isSaved: StateFlow<Boolean> =
            savedThreadRepository
                .isSaved(key)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        fun saveThread() {
            val thread = loadedThread ?: (uiState.value as? ThreadUiState.Success)?.thread ?: return
            viewModelScope.launch {
                savedThreadRepository.save(thread)
                _exportMessage.value = "Saved this thread's text (${thread.allPosts.size} posts)"
            }
        }

        fun forgetSavedThread() {
            viewModelScope.launch {
                savedThreadRepository.forget(key)
                _exportMessage.value = "Deleted the saved copy"
            }
        }

        fun exportLinks() {
            val thread = loadedThread ?: (uiState.value as? ThreadUiState.Success)?.thread ?: return
            viewModelScope.launch {
                val links = thread.allPosts.flatMap { it.comment.externalLinks }.distinct()
                if (links.isEmpty()) {
                    _exportMessage.value = "No links found in this thread"
                    return@launch
                }
                val fileName = "orbin_links_${board.value}_${threadId.value}.txt"
                val saved = downloadRepository.writeTextFile(fileName, links.joinToString("\n"))
                _exportMessage.value =
                    if (saved) {
                        "Saved ${links.size} link${if (links.size == 1) "" else "s"} to $fileName"
                    } else {
                        "Couldn't save links to the saved media folder"
                    }
            }
        }

        fun consumeExportMessage() {
            _exportMessage.value = null
        }

        /** Tracks exact UI position immediately but coalesces encrypted database writes. */
        fun saveScrollPosition(
            postId: PostId,
            offsetPx: Int,
            rowPath: String? = null,
        ) {
            val position = ThreadScrollPosition(postId, offsetPx)
            pendingRowPath = rowPath
            _initialScrollPosition.value = position
            scrollPersistJob?.cancel()
            scrollPersistJob =
                viewModelScope.launch {
                    delay(SCROLL_PERSIST_DEBOUNCE_MS)
                    threadMemoryRepository.update(
                        key,
                    ) { it.copy(anchorPostId = postId.value, rowPath = rowPath, offsetPx = offsetPx) }
                    readingActions.persistScrollPosition(position)
                }
        }

        /** Forces the freshest in-memory position to disk before navigation/layout transitions. */
        fun flushScrollPosition() {
            val position = _initialScrollPosition.value ?: return
            scrollPersistJob?.cancel()
            scrollPersistJob =
                viewModelScope.launch {
                    withContext(NonCancellable) {
                        threadMemoryRepository.update(key) {
                            it.copy(
                                anchorPostId = position.postId.value,
                                rowPath = pendingRowPath,
                                offsetPx = position.offsetPx,
                            )
                        }
                        readingActions.persistScrollPosition(position)
                    }
                }
        }

        private fun onThreadLoaded(
            visible: Thread,
            canonical: Thread = visible,
        ) {
            loadedThread = visible
            viewModelScope.launch {
                val existingBookmark = bookmarkRepository.getBookmark(key)
                val ids = visible.allPosts.mapTo(mutableSetOf()) { it.id.value }
                threadMemoryRepository.update(key) {
                    it.copy(
                        knownPostIds = ids,
                        seenPostIds =
                            (it.seenPostIds intersect ids) + visible.originalPost.id.value,
                    )
                }
                if (existingBookmark?.isWatched == true) {
                    _firstUnreadPostId.value =
                        visible.replies
                            .getOrNull(existingBookmark.lastSeenReplyCount)
                            ?.id
                    bookmarkRepository.updateLatest(key, visible.stats.replyCount, visible.stats.isArchived)
                } else {
                    _firstUnreadPostId.value = null
                }
                if (settingsRepository.settings.first().saveBrowsingHistory) {
                    historyRepository.record(
                        HistoryEntry(
                            key = key,
                            title = title.ifBlank { visible.subject ?: "/${board.value}/" },
                            thumbnailUrl =
                                visible.originalPost.attachments
                                    .firstOrNull()
                                    ?.thumbnailUrl,
                            lastVisitedMillis = System.currentTimeMillis(),
                            lastReadPostId = visible.originalPost.id,
                        ),
                    )
                }
                savedThreadRepository.cacheLastLoaded(canonical)
            }
        }

        fun toggleFold(path: String) =
            readingActions.updateMemory { memory ->
                memory.copy(
                    foldedPaths =
                        if (path in
                            memory.foldedPaths
                        ) {
                            memory.foldedPaths - path
                        } else {
                            memory.foldedPaths + path
                        },
                )
            }

        fun toggleHiddenPost(id: Long) {
            _revealedPosts.update { it - id }
            readingActions.updateMemory {
                it.copy(
                    hiddenPostIds =
                        if (id in
                            it.hiddenPostIds
                        ) {
                            it.hiddenPostIds - id
                        } else {
                            it.hiddenPostIds + id
                        },
                )
            }
        }

        fun toggleHiddenPoster(id: String) =
            readingActions.updateMemory {
                it.copy(
                    hiddenPosterIds =
                        if (id in
                            it.hiddenPosterIds
                        ) {
                            it.hiddenPosterIds - id
                        } else {
                            it.hiddenPosterIds + id
                        },
                )
            }

        fun addPostFilter(
            kind: PostFilterKind,
            pattern: String,
        ) {
            if (pattern.isBlank()) return
            viewModelScope.launch {
                settingsRepository.setPostFilterRules(
                    (
                        settingsRepository.settings.first().postFilterRules +
                            PostFilterRule(kind, pattern)
                    ).distinct(),
                )
            }
        }

        fun revealPost(id: Long) {
            _revealedPosts.update { it + id }
        }

        fun expandToPost(id: Long) {
            revealPost(id)
            val presentation = (uiState.value as? ThreadUiState.Success)?.presentation ?: return
            val target =
                presentation
                    .readerRows(
                        nested =
                            readerPreferences.value.threadLayout == com.orbin.core.model.ThreadLayout.NESTED,
                    ).firstOrNull { it.id == id.toString() && !it.preview } ?: return
            readingActions.updateMemory {
                it.copy(foldedPaths = it.foldedPaths - target.ancestorPaths.toSet() - target.branchPath)
            }
        }

        fun markVisible(ids: Set<String>) {
            val visible = ids.mapNotNull(String::toLongOrNull).toSet()
            if (visible.isEmpty() || readerMemory.value.seenPostIds.containsAll(visible)) return
            viewModelScope.launch {
                threadMemoryRepository.update(key) {
                    it.copy(
                        seenPostIds =
                            it.seenPostIds + (visible intersect it.knownPostIds),
                    )
                }
                val memory = threadMemoryRepository.get(key)
                val snapshot = uiState.value as? ThreadUiState.Success
                val currentBookmark = bookmarkRepository.getBookmark(key)
                val coversLatest =
                    snapshot?.fromSavedCopy != true ||
                        (currentBookmark?.latestReplyCount ?: 0) <= snapshot.thread.stats.replyCount
                val allKnownSeen =
                    memory.knownPostIds.isNotEmpty() && memory.seenPostIds.containsAll(memory.knownPostIds)
                val persistentAcknowledgement = !settingsRepository.settings.first().historySessionOnly && coversLatest
                if (persistentAcknowledgement && allKnownSeen) {
                    bookmarkRepository.markRead(key)
                }
            }
        }

        fun markAllRead() {
            viewModelScope.launch {
                val count =
                    maxOf(
                        (uiState.value as? ThreadUiState.Success)?.thread?.stats?.replyCount ?: 0,
                        bookmarkRepository.getBookmark(key)?.latestReplyCount ?: 0,
                    )
                threadMemoryRepository.update(key) {
                    it.copy(
                        seenPostIds = it.knownPostIds,
                        acknowledgedReplyCount = maxOf(it.acknowledgedReplyCount, count),
                    )
                }
                if (!settingsRepository.settings.first().historySessionOnly) bookmarkRepository.markRead(key)
            }
        }

        /**
         * A visible reader refreshes on the live refresh interval from settings: automatic backs off
         * while nothing new arrives, a fixed interval never adapts, and Off never polls. It never polls
         * a closed, archived or offline copy.
         */
        suspend fun pollWhileVisible() {
            var interval =
                nextLiveRefreshDelayMs(settingsRepository.liveRefreshInterval(), previousMs = null, foundNew = false)
            while (interval != null && currentCoroutineContext().isActive) {
                delay(interval)
                if (uiState.value == ThreadUiState.Blocked ||
                    (uiState.value as? ThreadUiState.Error)?.cause is DataError.NotFound
                ) {
                    return
                }
                val before = uiState.value as? ThreadUiState.Success ?: continue
                if (before.thread.stats.isArchived || before.thread.stats.isClosed || before.fromSavedCopy) return
                if (_isRefreshing.value) continue
                val count = before.thread.allPosts.size
                refresh()
                isRefreshing.filter { !it }.first()
                val after = uiState.value as? ThreadUiState.Success
                if (after?.refreshFailure is DataError.NotFound) return
                val foundNew = after != null && after.thread.allPosts.size > count
                interval = nextLiveRefreshDelayMs(settingsRepository.liveRefreshInterval(), interval, foundNew)
            }
        }

        private fun currentBookmark(): Bookmark {
            val thread = loadedThread ?: (uiState.value as? ThreadUiState.Success)?.thread
            return Bookmark(
                key = key,
                title = title.ifBlank { thread?.subject ?: "/${board.value}/" },
                thumbnailUrl =
                    thread
                        ?.originalPost
                        ?.attachments
                        ?.firstOrNull()
                        ?.thumbnailUrl,
                createdAtMillis = System.currentTimeMillis(),
                lastSeenReplyCount = thread?.stats?.replyCount ?: 0,
                latestReplyCount = thread?.stats?.replyCount ?: 0,
            )
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val SCROLL_PERSIST_DEBOUNCE_MS = 650L
            const val ZIP_MIME_TYPE = "application/zip"
        }
    }

data class ThreadScrollPosition(
    val postId: PostId,
    val offsetPx: Int,
)

private val UNSAFE_FILENAME_CHARS = Regex("""[\\/:*?"<>|]""")

/** The live refresh interval chosen in settings, read fresh before each wait. */
private suspend fun SettingsRepository.liveRefreshInterval(): LiveRefreshInterval =
    settings.first().threadReading.liveRefresh

private fun com.orbin.core.model.MediaAttachment.downloadFileName(key: ThreadKey): String {
    val cleanName = originalFileName.ifBlank { id }.replace(UNSAFE_FILENAME_CHARS, "_")
    return "${key.provider.value}_${key.board.value}_${key.thread.value}_${id}_$cleanName"
}

internal fun Thread.hidingMatches(
    tokens: Set<String>,
    includeHarsh: Boolean = false,
): Thread =
    copy(
        replies =
            replies
                .filterNot { reply -> reply.matchesFilterTokens(tokens, includeHarsh) }
                .toImmutableList(),
    )
