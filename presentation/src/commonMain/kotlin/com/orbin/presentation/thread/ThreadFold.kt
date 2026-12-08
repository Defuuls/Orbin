package com.orbin.presentation.thread

import com.orbin.core.model.MediaType
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.domain.thread.replyDepths

internal fun projectOrEmpty(hold: ThreadHold): List<ThreadPost> =
    if (hold.thread == null) emptyList() else projectThread(hold).posts

internal fun plainOf(
    hold: ThreadHold,
    postId: Long,
): String =
    hold.thread
        ?.allPosts
        ?.firstOrNull { it.id.value == postId }
        ?.comment
        ?.plainText()
        .orEmpty()

internal fun shareText(hold: ThreadHold): String =
    listOf(hold.requestedTitle, hold.webUrl).filter { !it.isNullOrBlank() }.joinToString(separator = "\n")

internal fun linkText(
    hold: ThreadHold,
    postId: Long,
): String = hold.webUrl?.let { "$it#p$postId" }.orEmpty()

internal fun revealFolds(
    hold: ThreadHold,
    postId: Long,
): ThreadMemory {
    val thread = hold.thread ?: return hold.memory
    var memory = hold.memory
    repeat(thread.allPosts.size) {
        val opener = foldHiding(thread, memory, postId) ?: return memory
        memory = memory.copy(foldedPaths = memory.foldedPaths - foldKey(opener))
    }
    return memory
}

internal fun viewerFiles(hold: ThreadHold): List<ThreadViewerFile> =
    hold.thread?.allPosts?.flatMap { post ->
        post.attachments.filterNot { it.isPermanentlyFiltered() }.map { file ->
            ThreadViewerFile(
                postId = post.id.value,
                url = file.sourceUrl,
                video = file.type == MediaType.VIDEO,
                animated = file.type == MediaType.ANIMATED_IMAGE,
                spoiler = file.isSpoiler,
            )
        }
    } ?: emptyList()

private fun foldHiding(
    thread: Thread,
    memory: ThreadMemory,
    target: Long,
): Long? {
    val depths = replyDepths(thread.allPosts)
    val folded = foldedIds(memory.foldedPaths)
    var skip: Int? = null
    var opener: Long? = null
    thread.allPosts.forEach { post ->
        val depth = depths[post.id] ?: 0
        val id = post.id.value
        val floor = skip
        if (floor != null && depth > floor) {
            if (id == target) return opener
            return@forEach
        }
        skip = null
        opener = null
        if (id == target) return null
        if (id in folded) {
            skip = depth
            opener = id
        }
    }
    return null
}
