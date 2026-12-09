package com.orbin.presentation.catalog

import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaFilter
import com.orbin.core.model.UserContentFilters
import com.orbin.core.model.filteredBy
import com.orbin.core.model.matchesFilterTokens
import kotlinx.collections.immutable.toImmutableList

/**
 * How a loaded catalog is narrowed before it is drawn. Media filter and media scroll default the
 * way the previous catalog did: every file kind, and only the first attachment.
 */
data class CatalogPresentation(
    val hiddenTokens: Set<String> = emptySet(),
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val mediaScroll: Boolean = false,
    val hiddenThreadPatterns: List<String> = emptyList(),
    val showStickyThreads: Boolean = true,
)

/** The threads a reader sees. Filtering does not fetch the catalog again. */
fun presentCatalog(
    threads: List<CatalogThread>,
    settings: CatalogPresentation,
): List<CatalogThread> {
    val patterns = UserContentFilters(threadPatterns = settings.hiddenThreadPatterns)
    patterns.beginPass()
    return threads.mapNotNull { thread -> presentOne(thread, settings, patterns) }
}

private fun presentOne(
    thread: CatalogThread,
    settings: CatalogPresentation,
    patterns: UserContentFilters,
): CatalogThread? {
    val hiddenSticky = !settings.showStickyThreads && thread.stats.isSticky
    val hiddenToken = thread.matchesFilterTokens(settings.hiddenTokens)
    val hiddenPattern = settings.hiddenThreadPatterns.isNotEmpty() && patterns.hidesThread(thread)
    if (hiddenSticky || hiddenToken || hiddenPattern) return null
    val media =
        if (settings.mediaFilter.isActive) thread.filteredBy(settings.mediaFilter) else thread
    val stripped = media.withoutExtraAttachments(settings)
    val noMedia = settings.mediaFilter.isActive && stripped.originalPost.attachments.isEmpty()
    return if (noMedia) null else stripped
}

private fun CatalogThread.withoutExtraAttachments(settings: CatalogPresentation): CatalogThread {
    if (settings.mediaScroll || originalPost.attachments.size <= 1) return this
    val first = originalPost.attachments.take(1).toImmutableList()
    return copy(originalPost = originalPost.copy(attachments = first))
}

/** Blank and whitespace queries keep every thread. Every other term must match the title or body. */
fun CatalogThread.matchesQuery(query: String): Boolean {
    val terms = query.trim().split(QUERY_SPACE).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val haystack =
        listOfNotNull(
            originalPost.subject,
            originalPost.comment.plainText(),
            key.thread.value.toString(),
        ).joinToString(" ")
    return terms.all { haystack.contains(it, ignoreCase = true) }
}

private val QUERY_SPACE = Regex("\\s+")
