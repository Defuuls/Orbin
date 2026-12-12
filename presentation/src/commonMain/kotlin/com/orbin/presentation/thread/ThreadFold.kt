package com.orbin.presentation.thread

import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.media.viewerFiles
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

/** Stored beside fold keys. It is not a post, so the list ignores it. */
internal const val AUTO_COLLAPSE_MARK = "applied:auto"

private const val PREVIEW_LIMIT = 8

internal fun withAutoCollapse(hold: ThreadHold): ThreadHold {
    val thread = hold.thread
    if (!hold.autoCollapse || thread == null) return hold
    if (AUTO_COLLAPSE_MARK in hold.memory.foldedPaths) return hold
    val opening = thread.originalPost.id.value
    val roots = branchRoots(thread.allPosts).filter { it != opening }.map(::foldKey)
    val paths = hold.memory.foldedPaths + roots + AUTO_COLLAPSE_MARK
    return hold.copy(memory = hold.memory.copy(foldedPaths = paths))
}

internal fun anchoredFolds(
    hold: ThreadHold,
    postId: Long,
): ThreadMemory {
    val thread = hold.thread ?: return hold.memory
    val revealed = revealFolds(hold, postId)
    val opening = thread.originalPost.id.value
    val keep = ancestorIds(thread.allPosts, postId) + postId + opening
    val fold = branchRoots(thread.allPosts).filter { it !in keep }.map(::foldKey).toSet()
    val open = keep.map(::foldKey).toSet()
    return revealed.copy(foldedPaths = (revealed.foldedPaths - open) + fold)
}

internal fun pushPreview(
    stack: List<Long>,
    postId: Long,
): List<Long> = if (stack.lastOrNull() == postId) stack else (stack + postId).takeLast(PREVIEW_LIMIT)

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
    hold.thread?.viewerFiles()?.map { entry ->
        val file = entry.attachment
        ThreadViewerFile(
            postId = entry.postId.value,
            url = file.sourceUrl,
            video = file.type == MediaType.VIDEO,
            animated = file.type == MediaType.ANIMATED_IMAGE,
            spoiler = file.isSpoiler,
            audio = file.type == MediaType.AUDIO,
            key = entry.key,
            thumbnail = file.thumbnailUrl,
        )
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

internal fun branchRoots(posts: List<Post>): Set<Long> {
    val depths = replyDepths(posts)
    val ids = mutableSetOf<Long>()
    posts.forEachIndexed { index, post ->
        val depth = depths[post.id] ?: 0
        val later = posts.getOrNull(index + 1) ?: return@forEachIndexed
        if ((depths[later.id] ?: 0) > depth) ids += post.id.value
    }
    return ids
}

internal fun ancestorIds(
    posts: List<Post>,
    target: Long,
): Set<Long> {
    val parents = parentOf(posts)
    val ids = mutableSetOf<Long>()
    var current = parents[target]
    var guard = posts.size
    while (guard > 0) {
        val step = current ?: break
        if (step == target || step in ids) break
        ids += step
        guard -= 1
        val next = parents[step]
        current = if (next == null || next == step) null else next
    }
    return ids
}

private fun parentOf(posts: List<Post>): Map<Long, Long> {
    val depths = replyDepths(posts)
    return posts.associate { post ->
        val parent =
            post.repliesTo
                .mapNotNull { quoted -> depths[quoted]?.let { quoted.value to it } }
                .minByOrNull { it.second }
                ?.first
        post.id.value to (parent ?: post.id.value)
    }
}
