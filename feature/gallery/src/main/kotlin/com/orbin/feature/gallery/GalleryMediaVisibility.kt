package com.orbin.feature.gallery

import com.orbin.core.model.AppSettings
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.media.viewableFileIndices
import com.orbin.domain.media.viewerFiles
import kotlinx.collections.immutable.toImmutableList

/** User hiding changes visible pages, never their canonical thread indices or attachment identities. */
internal fun GalleryContentState.Ready.withPostVisibility(
    settings: AppSettings,
    memory: ThreadMemory,
    explicitlyRequestedIndex: Int?,
): GalleryContentState.Ready {
    val thread = sourceThread ?: return this
    val files = thread.viewerFiles()
    // Opening a deliberately revealed post reveals that owner only, never permanent exclusions.
    val requestedOwner = explicitlyRequestedIndex?.let(files::getOrNull)?.postId
    val allowed = thread.viewableFileIndices(files, settings, memory, setOfNotNull(requestedOwner))
    val pages = media.indices.filter { threadMediaIndices[it] < 0 || threadMediaIndices[it] in allowed }
    return copy(
        media = pages.map { media[it] }.toImmutableList(),
        threadMediaIndices = pages.map { threadMediaIndices[it] }.toImmutableList(),
        pageKeys = pages.map { pageKeys[it] }.toImmutableList(),
        downloadableThreadMediaIndices = allowed,
    )
}
