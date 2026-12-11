package com.orbin.domain.media

import com.orbin.core.model.AppSettings
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.PostId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadLayout
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.UserContentFilters
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.domain.thread.projectReplyRows

/**
 * One file of a thread, numbered the way every screen numbers it.
 *
 * [index] counts only the files [viewerFiles] lists, so a thread screen and a viewer agree on it.
 * [offset] is the file's place among its post's attachments, before any filtering.
 *
 * [key] names the file by its post, its attachment id, its source URL and how many identical
 * files came before it in that post. It stays the same when a refresh drops another file, it stays
 * unique when an engine reuses an id or URL, and it never matches a file on another site.
 */
data class ThreadFile(
    val index: Int,
    val postId: PostId,
    val offset: Int,
    val attachment: MediaAttachment,
    val key: String,
)

/**
 * The files of this thread that a viewer may ever show, in post order.
 *
 * Nothing the permanent filter catches is listed: not a caught thread, not a caught post and not a
 * caught file. A caught post's other files are left out too. This holds for every caller, including
 * a saved copy written before the site-level filter existed.
 */
fun Thread.viewerFiles(): List<ThreadFile> {
    if (isPermanentlyFiltered()) return emptyList()
    val source = threadSource()
    val files = mutableListOf<ThreadFile>()
    allPosts.forEach { post ->
        if (post.isPermanentlyFiltered()) return@forEach
        val occurrences = HashMap<Pair<String, String>, Int>()
        post.attachments.forEachIndexed { offset, attachment ->
            if (attachment.isPermanentlyFiltered()) return@forEachIndexed
            val identity = attachment.id to attachment.sourceUrl
            val occurrence = occurrences.getOrElse(identity) { 0 }
            occurrences[identity] = occurrence + 1
            val key = "$source/${post.id.value}/file/${attachment.id}/${attachment.sourceUrl}#$occurrence"
            files += ThreadFile(files.size, post.id, offset, attachment, key)
        }
    }
    return files
}

/**
 * Which of [files] the reader may page through now, as [ThreadFile.index] values.
 *
 * A file is left out when its post is hidden by the reader, is by a poster the reader hid in this
 * thread, matches one of the reader's filter rules, sits in a folded branch, or (in the nested
 * layout) sits below any of those. A post in [revealedPostIds] is shown even so: that is the post
 * the reader deliberately opened. Revealing never brings back anything [viewerFiles] left out.
 *
 * [memory] for another thread, including the same numbers on another site, is ignored.
 */
fun Thread.viewableFileIndices(
    files: List<ThreadFile>,
    settings: AppSettings,
    memory: ThreadMemory,
    revealedPostIds: Set<PostId> = emptySet(),
): Set<Int> {
    if (files.isEmpty()) return emptySet()
    val own = memory.takeIf { it.key == key } ?: ThreadMemory(key)
    val posts = allPosts.filterNot { it.isPermanentlyFiltered() }
    val filters = UserContentFilters(settings.postFilterRules)
    val reasons =
        posts
            .mapNotNull { post ->
                val reason =
                    when {
                        post.id in revealedPostIds -> null
                        post.id.value in own.hiddenPostIds -> HIDDEN_BY_READER
                        post.poster.posterId?.let { it in own.hiddenPosterIds } == true -> HIDDEN_POSTER
                        else -> filters.reasonFor(post)
                    }
                reason?.let { post.id to it }
            }.toMap()
    val rows =
        projectReplyRows(
            posts,
            threadSource(),
            nested = settings.threadLayout == ThreadLayout.NESTED,
            foldedPaths = own.foldedPaths,
            hiddenReasons = reasons,
        )
    val visible =
        rows
            .filter { it.hiddenReason == null && !it.preview && it.path !in own.foldedPaths }
            .mapTo(HashSet()) { it.postId }
    return files.filter { it.postId in visible || it.postId in revealedPostIds }.mapTo(LinkedHashSet()) { it.index }
}

private fun Thread.threadSource(): String = "${key.provider.value}/${key.board.value}/${key.thread.value}"

private const val HIDDEN_BY_READER = "Hidden by you"
private const val HIDDEN_POSTER = "Hidden poster"
