package com.orbin.presentation.library

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.AppThemeMode
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.DohProvider
import com.orbin.core.model.DownloadRecord
import com.orbin.core.model.FormFactor
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.PlaybackScope
import com.orbin.core.model.PlaybackSettings
import com.orbin.core.model.PostFilterRule
import com.orbin.core.model.PostId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SharpPreviewsMode
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadLayout
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.BookmarkRepository
import com.orbin.domain.repository.DownloadRepository
import com.orbin.domain.repository.HistoryRepository
import com.orbin.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal fun libraryKey(
    provider: String,
    board: String,
    thread: Long,
): ThreadKey = ThreadKey(ProviderId(provider), BoardId(board), ThreadId(thread))

internal class LibraryBookmarks(
    initial: List<Bookmark> = emptyList(),
) : BookmarkRepository {
    val items = MutableStateFlow(initial)
    val marked = mutableListOf<ThreadKey>()

    override fun observeBookmarks(): Flow<List<Bookmark>> = items

    override fun observeBookmark(key: ThreadKey): Flow<Bookmark?> =
        items.map { list -> list.firstOrNull { it.key == key } }

    override suspend fun getBookmark(key: ThreadKey): Bookmark? = items.value.firstOrNull { it.key == key }

    override suspend fun addBookmark(bookmark: Bookmark) {
        items.update { list -> list.filterNot { it.key == bookmark.key } + bookmark }
    }

    override suspend fun removeBookmark(key: ThreadKey) {
        items.update { list -> list.filterNot { it.key == key } }
    }

    override suspend fun setWatched(
        key: ThreadKey,
        watched: Boolean,
    ) {
        items.update { list -> list.map { if (it.key == key) it.copy(isWatched = watched) else it } }
    }

    override suspend fun markRead(key: ThreadKey) {
        marked += key
        items.update { list ->
            list.map { if (it.key == key) it.copy(lastSeenReplyCount = it.latestReplyCount) else it }
        }
    }

    override suspend fun watchedBookmarks(): List<Bookmark> = items.value.filter { it.isWatched }

    override suspend fun updateLatest(
        key: ThreadKey,
        latestReplyCount: Int,
        isThreadDead: Boolean,
    ) {
        items.update { list ->
            list.map {
                if (it.key == key) it.copy(latestReplyCount = latestReplyCount, isThreadDead = isThreadDead) else it
            }
        }
    }
}

internal class LibraryHistory(
    initial: List<HistoryEntry> = emptyList(),
) : HistoryRepository {
    val items = MutableStateFlow(initial)

    override fun observeHistory(): Flow<List<HistoryEntry>> = items

    override fun observeVisitedKeys(): Flow<Set<ThreadKey>> = items.map { list -> list.map { it.key }.toSet() }

    override suspend fun getEntry(key: ThreadKey): HistoryEntry? = items.value.firstOrNull { it.key == key }

    override suspend fun record(entry: HistoryEntry) {
        items.update { list -> list.filterNot { it.key == entry.key } + entry }
    }

    override suspend fun updateScrollPosition(
        key: ThreadKey,
        postId: PostId,
        offsetPx: Int,
    ) = Unit

    override suspend fun clear() {
        items.value = emptyList()
    }

    override suspend fun remove(key: ThreadKey) {
        items.update { list -> list.filterNot { it.key == key } }
    }
}

internal class LibrarySettings(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {
    val items = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = items

    override suspend fun setCollectionNewestFirst(value: Boolean) {
        items.update { it.copy(collectionNewestFirst = value) }
    }

    override suspend fun setShowSavedMediaTab(value: Boolean) {
        items.update { it.copy(showSavedMediaTab = value) }
    }

    override suspend fun setAccentTheme(value: AccentTheme) = Unit

    override suspend fun setThreadLayout(value: ThreadLayout) = Unit

    override suspend fun setAutoScrollToLastSeen(value: Boolean) = Unit

    override suspend fun setShowStickyThreads(value: Boolean) = Unit

    override suspend fun setHistorySessionOnly(value: Boolean) = Unit

    override suspend fun setPrivateSavedFiles(value: Boolean) = Unit

    override suspend fun setAskBeforePhotos(value: Boolean) = Unit

    override suspend fun setFullscreenAutoAdvance(value: Boolean) = Unit

    override suspend fun setHiddenThreadPatterns(value: List<String>) = Unit

    override suspend fun setPostFilterRules(value: List<PostFilterRule>) = Unit

    override suspend fun setPlaybackSettings(
        scope: PlaybackScope,
        settings: PlaybackSettings?,
    ) = Unit

    override suspend fun setDeepMediaScan(enabled: Boolean) = Unit

    override suspend fun setOpenThreadComments(enabled: Boolean) = Unit

    override suspend fun setThemeMode(mode: AppThemeMode) = Unit

    override suspend fun setAmoled(enabled: Boolean) = Unit

    override suspend fun setBiometricLockEnabled(enabled: Boolean) = Unit

    override suspend fun setScreenPrivacyEnabled(enabled: Boolean) = Unit

    override suspend fun setDohProvider(provider: DohProvider) = Unit

    override suspend fun setStrictDohEnabled(enabled: Boolean) = Unit

    override suspend fun setSaveSearchHistory(enabled: Boolean) = Unit

    override suspend fun setSaveBrowsingHistory(enabled: Boolean) = Unit

    override suspend fun setOnboardingCompleted(completed: Boolean) = Unit

    override suspend fun setActiveProviderId(id: ProviderId) = Unit

    override suspend fun setFeedColumns(
        formFactor: FormFactor,
        columns: Int,
    ) = Unit

    override suspend fun setCatalogMode(mode: CatalogMode) = Unit

    override suspend fun setSharpPreviews(mode: SharpPreviewsMode) = Unit

    override suspend fun setVideoCacheMegabytes(megabytes: Int) = Unit
}

internal class LibraryBoards(
    private val byProvider: Map<ProviderId, List<Board>> = emptyMap(),
) : BoardRepository {
    override fun observeBoards(provider: ProviderId): Flow<List<Board>> =
        MutableStateFlow(byProvider[provider].orEmpty())

    override suspend fun refreshBoards(provider: ProviderId) = error("unused")
}

internal class LibraryDownloads(
    initial: List<DownloadRecord> = emptyList(),
) : com.orbin.domain.repository.DownloadRepository {
    val items = MutableStateFlow(initial)
    var refreshes = 0
    val retried = mutableListOf<Long>()

    override fun observeDownloads(): Flow<List<DownloadRecord>> = items

    override suspend fun enqueue(
        url: String,
        fileName: String,
        boardId: String?,
        threadId: Long?,
        threadTitle: String?,
        mediaContext: com.orbin.core.model.DownloadMediaContext?,
        privateTarget: Boolean,
    ): Long = 0L

    override suspend fun refreshStatuses() {
        refreshes += 1
    }

    override suspend fun clearHistory() {
        items.value = emptyList()
    }

    override suspend fun retry(id: Long): Long {
        retried += id
        return id
    }

    override suspend fun writeTextFile(
        fileName: String,
        content: String,
    ): Boolean = true
}
