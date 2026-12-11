package com.orbin.presentation.catalog

import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.MediaType
import com.orbin.core.model.ProviderId

data class CatalogTarget(
    val providerId: ProviderId,
    val boardId: BoardId,
    val title: String,
    val siteName: String = "",
    val description: String = "",
    val bumpLimit: Int? = null,
    val imageLimit: Int? = null,
    val pageCount: Int? = null,
    val supportedSorts: Set<CatalogSort> =
        setOf(
            CatalogSort.BUMP_ORDER,
            CatalogSort.REPLY_COUNT,
            CatalogSort.IMAGE_COUNT,
            CatalogSort.CREATION_DATE,
        ),
)

enum class CatalogMedia { None, Still, Gif, Video }

/** One catalog thread, already filtered and ready to draw. Sizes stay in the UI. */
data class CatalogRow(
    val threadId: Long,
    val title: String,
    val boardCode: String,
    val replies: Int,
    val files: Int,
    val durationLabel: String?,
    val createdAtMillis: Long,
    val media: CatalogMedia,
    val mediaWidth: Int,
    val mediaHeight: Int,
    val spoiler: Boolean,
    val sticky: Boolean,
    val closed: Boolean,
    val archived: Boolean,
    val thumbnailUrl: String? = null,
    val shownFileId: String? = null,
)

data class CatalogData(
    val providerId: ProviderId,
    val boardId: BoardId,
    val title: String,
    val siteName: String,
    val threadCount: Int,
    val description: String,
    val bumpLimit: Int?,
    val imageLimit: Int?,
    val pageCount: Int?,
    val sort: CatalogSort,
    val mode: CatalogMode,
    val query: String,
    val favorite: Boolean,
    val rows: List<CatalogRow>,
    val noMatch: Boolean,
    val searching: Boolean,
    val sortOpen: Boolean,
    val aboutOpen: Boolean,
    val refreshError: com.orbin.presentation.state.UiError?,
    val request: CatalogNavigation?,
    val sorts: List<CatalogSort> =
        listOf(
            CatalogSort.BUMP_ORDER,
            CatalogSort.REPLY_COUNT,
            CatalogSort.IMAGE_COUNT,
            CatalogSort.CREATION_DATE,
        ),
)

sealed interface CatalogNavigation {
    data class OpenThread(
        val threadId: Long,
        val title: String,
    ) : CatalogNavigation

    /**
     * The file the card thumbnail is showing. [attachmentId] is that file, not whichever file
     * leads the post.
     */
    data class OpenShownFile(
        val threadId: Long,
        val attachmentId: String,
        val fileName: String,
        val extension: String,
        val type: MediaType,
        val sourceUrl: String,
        val thumbnailUrl: String,
        val width: Int = 0,
        val height: Int = 0,
        val spoiler: Boolean = false,
        val durationMs: Long? = null,
    ) : CatalogNavigation

    data class Browse(
        val url: String?,
    ) : CatalogNavigation

    data object Back : CatalogNavigation
}

sealed interface CatalogIntent {
    data object Refresh : CatalogIntent

    data object Retry : CatalogIntent

    data class SetSort(
        val sort: CatalogSort,
    ) : CatalogIntent

    data object CycleSort : CatalogIntent

    data class SetMode(
        val mode: CatalogMode,
    ) : CatalogIntent

    data class SetQuery(
        val query: String,
    ) : CatalogIntent

    data class ToggleWatch(
        val threadId: Long,
    ) : CatalogIntent

    data class ToggleSave(
        val threadId: Long,
    ) : CatalogIntent

    data class Hide(
        val threadId: Long,
    ) : CatalogIntent

    data class MarkRead(
        val threadIds: List<Long>,
    ) : CatalogIntent

    data object StarBoard : CatalogIntent

    data class OpenThread(
        val threadId: Long,
    ) : CatalogIntent

    data class OpenShownFile(
        val threadId: Long,
        val fileId: String,
    ) : CatalogIntent

    data object OpenInBrowser : CatalogIntent

    data object ToggleSearch : CatalogIntent

    data object ToggleSort : CatalogIntent

    data object Back : CatalogIntent

    data object ToggleAbout : CatalogIntent

    data class SetVisible(
        val visible: Boolean,
    ) : CatalogIntent

    data object ConsumeRequest : CatalogIntent
}
