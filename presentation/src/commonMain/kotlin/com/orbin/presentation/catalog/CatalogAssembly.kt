package com.orbin.presentation.catalog

import com.orbin.core.model.AppSettings
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaType
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError

data class CatalogMarks(
    val watched: Set<Long> = emptySet(),
    val saved: Set<Long> = emptySet(),
    val visited: Set<Long> = emptySet(),
    val favorite: Boolean = false,
)

data class CatalogChrome(
    val query: String = "",
    val hidden: Set<Long> = emptySet(),
    val searching: Boolean = false,
    val sortOpen: Boolean = false,
    val aboutOpen: Boolean = false,
    val request: CatalogNavigation? = null,
    val refreshing: Boolean = false,
    val refreshError: UiError? = null,
    val sortName: String = "",
)

fun assembleCatalog(
    target: CatalogTarget,
    loaded: ScreenState<List<CatalogThread>>,
    settings: AppSettings,
    marks: CatalogMarks,
    chrome: CatalogChrome,
): ScreenState<CatalogData> =
    when (loaded) {
        ScreenState.Loading -> ScreenState.Loading
        is ScreenState.Failed -> loaded
        is ScreenState.Empty -> ScreenState.Empty(com.orbin.presentation.copy.MessageKey.EMPTY_NO_THREADS)
        is ScreenState.Content ->
            assembleRows(target, loaded.data, settings, marks, chrome)
    }

private fun assembleRows(
    target: CatalogTarget,
    threads: List<CatalogThread>,
    settings: AppSettings,
    marks: CatalogMarks,
    chrome: CatalogChrome,
): ScreenState<CatalogData> {
    val presented =
        presentCatalog(
            threads,
            CatalogPresentation(
                hiddenThreadPatterns = settings.hiddenThreadPatterns,
                showStickyThreads = settings.showStickyThreads,
            ),
        ).filter { it.key.thread.value !in chrome.hidden && it.matchesQuery(chrome.query) }
            .sortedByDescending { it.stats.isSticky }
    val sort = catalogSort(chrome.sortName)
    return ScreenState.Content(
        data =
            CatalogData(
                providerId = target.providerId,
                boardId = target.boardId,
                title = target.title,
                siteName = target.siteName,
                threadCount = threads.size,
                description = target.description,
                bumpLimit = target.bumpLimit,
                imageLimit = target.imageLimit,
                pageCount = target.pageCount,
                sort = sort,
                mode = settings.catalogMode,
                query = chrome.query,
                favorite = marks.favorite,
                rows = presented.map { it.toRow(marks) },
                noMatch = presented.isEmpty() && chrome.query.isNotBlank(),
                searching = chrome.searching,
                sortOpen = chrome.sortOpen,
                aboutOpen = chrome.aboutOpen,
                refreshError = chrome.refreshError,
                request = chrome.request,
                sorts = catalogSortChoices.filter { it in target.supportedSorts },
            ),
        refreshing = chrome.refreshing,
    )
}

internal val catalogSortChoices =
    listOf(
        com.orbin.core.model.CatalogSort.BUMP_ORDER,
        com.orbin.core.model.CatalogSort.REPLY_COUNT,
        com.orbin.core.model.CatalogSort.IMAGE_COUNT,
        com.orbin.core.model.CatalogSort.CREATION_DATE,
    )

fun catalogSort(name: String): com.orbin.core.model.CatalogSort =
    com.orbin.core.model.CatalogSort.entries
        .firstOrNull { it.name == name } ?: com.orbin.core.model.CatalogSort.BUMP_ORDER

private fun CatalogThread.toRow(marks: CatalogMarks): CatalogRow {
    val attachment = originalPost.attachments.firstOrNull()
    val id = key.thread.value
    return CatalogRow(
        threadId = id,
        title = originalPost.subject ?: "No.$id",
        boardCode = key.board.value,
        replies = stats.replyCount,
        files = stats.imageCount,
        durationLabel = attachment?.durationMs?.let(::catalogDuration),
        createdAtMillis = originalPost.createdAtMillis,
        media =
            when (attachment?.type) {
                null -> CatalogMedia.None
                MediaType.VIDEO -> CatalogMedia.Video
                MediaType.ANIMATED_IMAGE -> CatalogMedia.Gif
                MediaType.IMAGE, MediaType.AUDIO, MediaType.UNKNOWN -> CatalogMedia.Still
            },
        mediaWidth = attachment?.width ?: 0,
        mediaHeight = attachment?.height ?: 0,
        spoiler = attachment?.isSpoiler == true,
        thumbnailUrl = attachment?.thumbnailUrl,
        watched = id in marks.watched,
        saved = id in marks.saved,
        visited = id in marks.visited,
        sticky = stats.isSticky,
        closed = stats.isClosed,
        archived = stats.isArchived,
    )
}

internal fun catalogDuration(millis: Long): String {
    val total = (millis / MILLIS_PER_SECOND).coerceAtLeast(0L)
    val minutes = total / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

private const val MILLIS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60L
