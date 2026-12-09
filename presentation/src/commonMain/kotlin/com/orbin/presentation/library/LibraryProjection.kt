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
import com.orbin.core.model.PermanentContentFilter
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadAvailability
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.isCoveredInLibrary
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.core.model.isVisibleInLibrary
import com.orbin.domain.bookmarks.collectionUnread
import com.orbin.provider.api.ImageBoardProvider

internal data class LibraryLists(
    val watched: List<LibraryThreadRow>,
    val saved: List<LibraryThreadRow>,
    val history: List<LibraryThreadRow>,
    val transfers: List<LibraryTransferRow>,
    val files: List<LibraryFileRow>,
    val newestFirst: Boolean,
    val watchedUnread: Int,
    val showSavedFiles: Boolean,
)

internal data class LibrarySources(
    val bookmarks: List<Bookmark>,
    val history: List<HistoryEntry>,
    val settings: AppSettings,
    val memory: List<ThreadMemory>,
    val boards: Map<Pair<ProviderId, BoardId>, Board>,
    val sites: List<ImageBoardProvider>,
    val downloads: List<DownloadRecord>,
    val media: List<MediaLibraryRecord>,
)

internal fun projectLibrary(sources: LibrarySources): LibraryLists {
    val bookmarks = sources.bookmarks
    val history = sources.history
    val settings = sources.settings
    val memory = sources.memory
    val boards = sources.boards
    val sites = sources.sites
    val downloads = sources.downloads
    val media = sources.media
    val memoryByKey = memory.associateBy { it.key }
    val names = sites.associate { it.metadata.id to it.metadata.displayName }
    val savedRows =
        bookmarks
            .filter { allowedThread(it.key, it.title, boards) }
            .map { bookmark ->
                threadRow(
                    ThreadDraft(
                        key = bookmark.key,
                        title = bookmark.title,
                        timeMillis = bookmark.createdAtMillis,
                        unread = bookmark.collectionUnread(memoryByKey[bookmark.key]),
                        availability = bookmark.availability,
                        watched = bookmark.isWatched,
                        saved = true,
                    ),
                    names,
                )
            }.ordered(settings.collectionNewestFirst) { it.timeMillis }
    val watched = savedRows.filter { it.watched }
    val historyRows =
        history
            .filter { allowedThread(it.key, it.title, boards) }
            .map { entry ->
                val bookmark = bookmarks.firstOrNull { it.key == entry.key }
                val unread =
                    bookmark?.collectionUnread(memoryByKey[entry.key])
                        ?: memoryByKey[entry.key]?.collectionUnread()
                        ?: 0
                threadRow(
                    ThreadDraft(
                        key = entry.key,
                        title = entry.title,
                        timeMillis = entry.lastVisitedMillis,
                        unread = unread,
                        availability = bookmark?.availability ?: ThreadAvailability.UNKNOWN,
                        watched = bookmark?.isWatched == true,
                        saved = bookmark != null,
                    ),
                    names,
                )
            }.ordered(settings.collectionNewestFirst) { it.timeMillis }
    val transfers =
        downloads
            .filter { !PermanentContentFilter.matches(it.fileName) }
            .map { it.toRow() }
            .ordered(settings.collectionNewestFirst) { it.timeMillis }
    val files =
        if (settings.showSavedMediaTab) {
            media
                .filter { record -> record.isVisibleInLibrary(boardFor(record, boards)) }
                .map { it.toRow() }
                .ordered(settings.collectionNewestFirst) { it.timeMillis }
        } else {
            emptyList()
        }
    return LibraryLists(
        watched = watched,
        saved = savedRows,
        history = historyRows,
        transfers = transfers,
        files = files,
        newestFirst = settings.collectionNewestFirst,
        watchedUnread = watched.sumOf { it.unread },
        showSavedFiles = settings.showSavedMediaTab,
    )
}

private fun boardFor(
    record: MediaLibraryRecord,
    boards: Map<Pair<ProviderId, BoardId>, Board>,
): Board? {
    val boardId = record.boardId?.takeIf { it.isNotBlank() }?.let(::BoardId) ?: return null
    return boards[ProviderId(record.providerId) to boardId]
}

private fun allowedThread(
    key: ThreadKey,
    title: String,
    boards: Map<Pair<ProviderId, BoardId>, Board>,
): Boolean {
    if (PermanentContentFilter.matchesAny(listOf(key.board.value, title))) return false
    return boards[key.provider to key.board]?.isPermanentlyFiltered() != true
}

private data class ThreadDraft(
    val key: ThreadKey,
    val title: String,
    val timeMillis: Long,
    val unread: Int,
    val availability: ThreadAvailability,
    val watched: Boolean,
    val saved: Boolean,
)

private fun threadRow(
    draft: ThreadDraft,
    names: Map<ProviderId, String>,
): LibraryThreadRow {
    val key = draft.key
    return LibraryThreadRow(
        id = "${key.provider.value}/${key.board.value}/${key.thread.value}",
        providerId = key.provider.value,
        boardId = key.board.value,
        threadId = key.thread.value,
        title = draft.title.ifBlank { "/${key.board.value}/${key.thread.value}" },
        site = names[key.provider] ?: key.provider.value,
        timeMillis = draft.timeMillis,
        unread = draft.unread,
        availability =
            when (draft.availability) {
                ThreadAvailability.UNKNOWN -> LibraryAvailability.UNKNOWN
                ThreadAvailability.LIVE -> LibraryAvailability.LIVE
                ThreadAvailability.ARCHIVED -> LibraryAvailability.ARCHIVED
                ThreadAvailability.DELETED -> LibraryAvailability.DELETED
            },
        watched = draft.watched,
        saved = draft.saved,
    )
}

private fun DownloadRecord.toRow(): LibraryTransferRow =
    LibraryTransferRow(
        id = id,
        fileName = fileName,
        status =
            when (status) {
                DownloadStatus.QUEUED -> LibraryTransferStatus.QUEUED
                DownloadStatus.RUNNING -> LibraryTransferStatus.RUNNING
                DownloadStatus.COMPLETED -> LibraryTransferStatus.COMPLETED
                DownloadStatus.FAILED -> LibraryTransferStatus.FAILED
            },
        progress = progressFraction,
        timeMillis = createdAtMillis,
    )

private fun MediaLibraryRecord.toRow(): LibraryFileRow =
    LibraryFileRow(
        id = id,
        fileName = fileName,
        boardId = boardId.orEmpty(),
        timeMillis = savedAtMillis,
        covered = isCoveredInLibrary(),
        width = width,
        height = height,
        kind =
            when (mediaType) {
                MediaType.IMAGE -> LibraryMediaKind.STILL
                MediaType.ANIMATED_IMAGE -> LibraryMediaKind.GIF
                MediaType.VIDEO -> LibraryMediaKind.VIDEO
                MediaType.AUDIO, MediaType.UNKNOWN -> LibraryMediaKind.OTHER
            },
        imageKey = thumbnailStorageKey ?: storageKey,
    )

private fun <T> List<T>.ordered(
    newestFirst: Boolean,
    time: (T) -> Long,
): List<T> = if (newestFirst) sortedByDescending(time) else sortedBy(time)

internal fun LibraryLists.visibleThreads(tab: LibraryTab): List<LibraryThreadRow> =
    when (tab) {
        LibraryTab.WATCHED -> watched
        LibraryTab.SAVED -> saved
        LibraryTab.HISTORY -> history
        LibraryTab.DOWNLOADS -> emptyList()
    }
