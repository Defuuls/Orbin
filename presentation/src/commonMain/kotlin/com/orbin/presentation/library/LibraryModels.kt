package com.orbin.presentation.library

/** The four Library sections, in tab order. */
enum class LibraryTab {
    WATCHED,
    SAVED,
    HISTORY,
    DOWNLOADS,
    ;

    companion object {
        /** A host section name, such as the iOS library picker. Unknown names open Watched. */
        fun fromSection(section: String): LibraryTab =
            entries.firstOrNull { it.name.equals(section, ignoreCase = true) } ?: WATCHED
    }
}

enum class LibraryAvailability {
    UNKNOWN,
    LIVE,
    ARCHIVED,
    DELETED,
}

enum class LibraryTransferStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
}

enum class LibraryMediaKind {
    STILL,
    GIF,
    VIDEO,
    OTHER,
}

data class LibraryThreadRow(
    val id: String,
    val providerId: String,
    val boardId: String,
    val threadId: Long,
    val title: String,
    val site: String,
    val timeMillis: Long,
    val unread: Int,
    val availability: LibraryAvailability,
    val watched: Boolean,
    val saved: Boolean,
)

data class LibraryTransferRow(
    val id: Long,
    val fileName: String,
    val status: LibraryTransferStatus,
    val progress: Float?,
    val timeMillis: Long,
)

data class LibraryFileRow(
    val id: String,
    val fileName: String,
    val boardId: String,
    val timeMillis: Long,
    val covered: Boolean,
    val width: Int,
    val height: Int,
    val kind: LibraryMediaKind,
    /** Opaque store key. The screen must not pass it to an image loader while [covered] is sealed. */
    val imageKey: String?,
)

data class LibraryPage(
    val tab: LibraryTab,
    val ready: Boolean,
    val newestFirst: Boolean,
    val refreshing: Boolean,
    val watchedUnread: Int,
    val threads: List<LibraryThreadRow>,
    val transfers: List<LibraryTransferRow>,
    val files: List<LibraryFileRow>,
    val pendingClear: Boolean,
    val revealedFileIds: Set<String>,
    val scrollToken: Int,
    val showSavedFiles: Boolean,
)

sealed interface LibraryIntent {
    data class SelectTab(
        val tab: LibraryTab,
    ) : LibraryIntent

    data class OpenThread(
        val id: String,
    ) : LibraryIntent

    data class RemoveThread(
        val id: String,
    ) : LibraryIntent

    data class MarkRead(
        val id: String,
    ) : LibraryIntent

    data object MarkAllRead : LibraryIntent

    data object ToggleOrder : LibraryIntent

    data object Refresh : LibraryIntent

    data object RequestClear : LibraryIntent

    data object ConfirmClear : LibraryIntent

    data object DismissClear : LibraryIntent

    data object RemoveDeleted : LibraryIntent

    data class RetryTransfer(
        val id: Long,
    ) : LibraryIntent

    data class RemoveFile(
        val id: String,
    ) : LibraryIntent

    data class RevealFile(
        val id: String,
    ) : LibraryIntent

    data class OpenFile(
        val id: String,
    ) : LibraryIntent

    data object ScrollToTop : LibraryIntent
}

sealed interface LibraryEffect {
    data class OpenThread(
        val providerId: String,
        val boardId: String,
        val threadId: Long,
        val title: String,
    ) : LibraryEffect

    data class OpenFile(
        val id: String,
    ) : LibraryEffect
}
