package com.orbin.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.model.Bookmark
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.PostId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.watchedNewReplies
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Exposes unified Saved hub state: watched threads, saved threads, downloads, and history. */
@HiltViewModel
class DownloadsViewModel
    @Inject
    constructor(
        private val repository: DownloadRepository,
        private val bookmarkRepository: BookmarkRepository,
        private val historyRepository: HistoryRepository,
    ) : ViewModel() {
        constructor(repository: DownloadRepository) : this(
            repository = repository,
            bookmarkRepository = EmptyBookmarkRepository,
            historyRepository = EmptyHistoryRepository,
        )

        val downloads: StateFlow<ImmutableList<DownloadRecord>> =
            repository
                .observeDownloads()
                .map { it.toImmutableList() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

        val watchedThreads: StateFlow<ImmutableList<Bookmark>> =
            bookmarkRepository
                .observeBookmarks()
                .map { list ->
                    list
                        .filter { it.isWatched }
                        .sortedByDescending { it.createdAtMillis }
                        .toImmutableList()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

        val watchedUnreadCount: StateFlow<Int> =
            bookmarkRepository
                .observeBookmarks()
                .map { it.watchedNewReplies() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

        val savedThreads: StateFlow<ImmutableList<Bookmark>> =
            bookmarkRepository
                .observeBookmarks()
                .map { list ->
                    list
                        .filter { !it.isWatched }
                        .sortedByDescending { it.createdAtMillis }
                        .toImmutableList()
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

        val historyEntries: StateFlow<ImmutableList<HistoryEntry>> =
            historyRepository
                .observeHistory()
                .map { list -> list.sortedByDescending { it.lastVisitedMillis }.toImmutableList() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), persistentListOf())

        init {
            refresh()
        }

        fun refresh() = viewModelScope.launch { repository.refreshStatuses() }

        fun clear() = viewModelScope.launch { repository.clearHistory() }

        fun retry(id: Long) = viewModelScope.launch { repository.retry(id) }

        fun removeBookmark(key: ThreadKey) = viewModelScope.launch { bookmarkRepository.removeBookmark(key) }

        fun markBookmarkRead(key: ThreadKey) = viewModelScope.launch { bookmarkRepository.markRead(key) }

        fun clearReadingHistory() = viewModelScope.launch { historyRepository.clear() }

        private object EmptyBookmarkRepository : BookmarkRepository {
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

        private object EmptyHistoryRepository : HistoryRepository {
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

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
