package com.orbin.presentation.thread

import com.orbin.core.model.Bookmark
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.allowsSystemNetworkFeatures
import com.orbin.domain.link.LinkPolicy
import com.orbin.domain.media.viewerFiles
import com.orbin.presentation.copy.MessageKey

internal fun reduce(
    hold: ThreadHold,
    intent: ThreadIntent,
    now: Long,
): ThreadStep {
    val current = if (intent is ThreadIntent.JumpTo) hold else hold.copy(notice = null)
    return readingReduce(current, intent) ?: postedReduce(current, intent, now)
}

private fun postedReduce(
    current: ThreadHold,
    intent: ThreadIntent,
    now: Long,
): ThreadStep =
    when (intent) {
        ThreadIntent.Retry, ThreadIntent.Refresh -> reload(current)
        is ThreadIntent.SetCollapsed -> collapse(current, intent.postId, intent.collapsed)
        is ThreadIntent.Drag -> drag(current, intent.postId, intent.offsetDp, now)
        is ThreadIntent.Run -> runAction(current, intent.postId, intent.action, now)
        ThreadIntent.JumpNext -> jump(current, forward = true)
        ThreadIntent.JumpPrevious -> jump(current, forward = false)
        is ThreadIntent.SelectAdjacent -> selectAdjacent(current, intent.forward)
        is ThreadIntent.JumpTo -> jumpTo(current, intent.postId)
        is ThreadIntent.OpenMedia -> openMedia(current, intent.postId, intent.viewerIndex)
        is ThreadIntent.RevealMedia -> revealMedia(current, intent.postId, intent.viewerIndex)
        is ThreadIntent.RevealText -> ThreadStep(current.copy(revealedText = current.revealedText + intent.postId))
        is ThreadIntent.OpenLink -> openLink(current, intent.url)
        is ThreadIntent.Search -> ThreadStep(current.copy(search = intent.query))
        ThreadIntent.ToggleTextSelect -> ThreadStep(current.copy(textSelect = !current.textSelect))
        ThreadIntent.ConsumeEffect -> ThreadStep(current.copy(effect = null))
        is ThreadIntent.MarkSeen -> markSeen(current, intent.postId)
        is ThreadIntent.SaveAnchor -> anchor(current, intent.postId)
        ThreadIntent.Close -> close(current)
        is ThreadIntent.SetPane -> ThreadStep(current.copy(pane = intent.pane))
        is ThreadIntent.SetFileFilter -> ThreadStep(current.copy(fileFilter = intent.filter))
        ThreadIntent.Shown, ThreadIntent.Hidden -> ThreadStep(current)
        else -> ThreadStep(current)
    }

private fun reload(hold: ThreadHold): ThreadStep =
    ThreadStep(
        hold.copy(loading = true, failed = null, refreshError = null),
        ThreadWork.Reload,
    )

private fun collapse(
    hold: ThreadHold,
    postId: Long,
    collapsed: Boolean,
): ThreadStep {
    val key = foldKey(postId)
    val paths = if (collapsed) hold.memory.foldedPaths + key else hold.memory.foldedPaths - key
    return write(hold, hold.memory.copy(foldedPaths = paths))
}

private fun drag(
    hold: ThreadHold,
    postId: Long,
    offsetDp: Float,
    now: Long,
): ThreadStep {
    val action = swipeAction(hold, postId, offsetDp) ?: return ThreadStep(hold)
    return runAction(hold, postId, action, now)
}

private fun jump(
    hold: ThreadHold,
    forward: Boolean,
): ThreadStep {
    val id = jumpTarget(hold, forward) ?: return ThreadStep(hold)
    return see(hold, id).let { step ->
        step.copy(hold = step.hold.copy(highlight = id))
    }
}

internal fun jumpTo(
    hold: ThreadHold,
    postId: Long,
): ThreadStep {
    val blocked = jumpNotice(hold, postId)
    if (blocked != null) return ThreadStep(hold.copy(notice = blocked))
    val revealed = revealFolds(hold, postId)
    val visible = projectOrEmpty(hold.copy(memory = revealed)).any { it.id == postId }
    if (!visible) {
        val filtered = hold.search.isNotBlank() || hold.replyFilter != ThreadReplyFilter.All
        val notice = if (filtered) MessageKey.THREAD_REPLY_FILTERED else MessageKey.THREAD_REPLY_HIDDEN
        return ThreadStep(hold.copy(notice = notice))
    }
    val seen = revealed.copy(seenPostIds = revealed.seenPostIds + postId)
    return write(hold.copy(highlight = postId, notice = null, previewStack = emptyList()), seen)
}

internal fun jumpNotice(
    hold: ThreadHold,
    postId: Long,
): MessageKey? {
    val thread = hold.thread
    return when {
        thread == null || thread.allPosts.none { it.id.value == postId } -> MessageKey.THREAD_REPLY_MISSING
        postId in hold.memory.hiddenPostIds -> MessageKey.THREAD_REPLY_HIDDEN
        else -> null
    }
}

private fun openMedia(
    hold: ThreadHold,
    postId: Long,
    viewerIndex: Int,
): ThreadStep {
    val media =
        projectOrEmpty(hold).firstOrNull { it.id == postId }?.media?.firstOrNull { it.viewerIndex == viewerIndex }
            ?: return ThreadStep(hold)
    if (media.spoiler && !media.revealed) return ThreadStep(hold)
    val filter = if (hold.pane == ThreadPane.Files) hold.fileFilter else ThreadFileKindFilter.All
    return ThreadStep(
        hold.copy(
            effect =
                ThreadEffect.OpenViewer(
                    index = media.viewerIndex,
                    postId = postId,
                    url = media.url,
                    files = viewerFiles(hold),
                    filter = filter,
                ),
        ),
    )
}

private fun revealMedia(
    hold: ThreadHold,
    postId: Long,
    viewerIndex: Int,
): ThreadStep {
    // Spoilers are remembered by file key, so a reveal follows its file and not its position.
    val file =
        hold.thread
            ?.viewerFiles()
            ?.getOrNull(viewerIndex)
            ?.takeIf { it.postId.value == postId }
            ?: return ThreadStep(hold)
    return ThreadStep(hold.copy(revealedMedia = hold.revealedMedia + file.key))
}

private fun openLink(
    hold: ThreadHold,
    url: String,
): ThreadStep {
    if (!hold.settings.allowsSystemNetworkFeatures) return ThreadStep(hold)
    val safe = LinkPolicy.sanitize(url) ?: return ThreadStep(hold)
    return ThreadStep(hold.copy(effect = ThreadEffect.OpenLink(safe)))
}

private fun see(
    hold: ThreadHold,
    postId: Long,
): ThreadStep = write(hold.copy(highlight = postId), hold.memory.copy(seenPostIds = hold.memory.seenPostIds + postId))

private fun markSeen(
    hold: ThreadHold,
    postId: Long,
): ThreadStep {
    if (postId in hold.memory.seenPostIds) return ThreadStep(hold)
    return write(hold, hold.memory.copy(seenPostIds = hold.memory.seenPostIds + postId))
}

private fun anchor(
    hold: ThreadHold,
    postId: Long,
): ThreadStep = write(hold, hold.memory.copy(anchorPostId = postId))

private fun close(hold: ThreadHold): ThreadStep {
    val saved = hold.highlight?.let { anchor(hold, it) } ?: ThreadStep(hold)
    return saved.copy(hold = saved.hold.copy(effect = ThreadEffect.Close))
}

private fun runAction(
    hold: ThreadHold,
    postId: Long,
    action: ThreadAction,
    now: Long,
): ThreadStep =
    when (action) {
        ThreadAction.Watch -> bookmark(hold, watch = true, now = now)
        ThreadAction.Save -> bookmark(hold, watch = false, now = now)
        ThreadAction.Hide -> write(hold, hold.memory.copy(hiddenPostIds = hold.memory.hiddenPostIds + postId))
        ThreadAction.Collapse -> collapse(hold, postId, collapsed = foldKey(postId) !in hold.memory.foldedPaths)
        ThreadAction.Share -> ThreadStep(hold.copy(effect = ThreadEffect.Share(shareText(hold))))
        ThreadAction.OpenMedia -> firstMedia(hold, postId)
        ThreadAction.CopyLink -> copy(hold, linkText(hold, postId))
        ThreadAction.CopyText -> copy(hold, plainOf(hold, postId))
        ThreadAction.OpenBrowser -> openLink(hold, hold.webUrl.orEmpty())
    }

private fun bookmark(
    hold: ThreadHold,
    watch: Boolean,
    now: Long,
): ThreadStep {
    val existing = hold.bookmark
    val work =
        when {
            watch && existing == null -> ThreadWork.WriteBookmark(false, freshBookmark(hold, watched = true, now))
            watch && existing != null -> ThreadWork.WriteBookmark(false, existing.copy(isWatched = !existing.isWatched))
            existing == null -> ThreadWork.WriteBookmark(false, freshBookmark(hold, watched = false, now))
            existing.isWatched -> ThreadWork.None
            else -> ThreadWork.WriteBookmark(remove = true, bookmark = null)
        }
    val next =
        when (work) {
            is ThreadWork.WriteBookmark -> if (work.remove) null else work.bookmark
            else -> existing
        }
    return ThreadStep(hold.copy(bookmark = next), work)
}

private fun freshBookmark(
    hold: ThreadHold,
    watched: Boolean,
    now: Long,
): Bookmark =
    Bookmark(
        key = hold.key,
        title = hold.requestedTitle.ifBlank { hold.thread?.subject.orEmpty() },
        thumbnailUrl =
            hold.thread
                ?.originalPost
                ?.attachments
                ?.firstOrNull()
                ?.thumbnailUrl,
        createdAtMillis = now,
        isWatched = watched,
        latestReplyCount = hold.thread?.stats?.replyCount ?: 0,
    )

private fun write(
    hold: ThreadHold,
    memory: ThreadMemory,
): ThreadStep = ThreadStep(hold.copy(memory = memory), ThreadWork.WriteMemory(memory))

private fun copy(
    hold: ThreadHold,
    text: String,
): ThreadStep = if (text.isBlank()) ThreadStep(hold) else ThreadStep(hold.copy(effect = ThreadEffect.Copy(text)))

private fun firstMedia(
    hold: ThreadHold,
    postId: Long,
): ThreadStep {
    val media = projectOrEmpty(hold).firstOrNull { it.id == postId }?.media?.firstOrNull() ?: return ThreadStep(hold)
    return openMedia(hold, postId, media.viewerIndex)
}

private fun swipeAction(
    hold: ThreadHold,
    postId: Long,
    offsetDp: Float,
): ThreadAction? {
    val post = hold.thread?.allPosts?.firstOrNull { it.id.value == postId } ?: return null
    val target = if (post.isOriginalPost) SwipeTarget.POST else SwipeTarget.REPLY
    val settings = hold.settings.swipeSettings
    val resolved =
        if (settings.sequentialSet(target).enabled) {
            settings.resolveSequentialOffset(target, offsetDp)
        } else {
            settings.resolveEdgeOffset(target, offsetDp)
        }
    return toAction(resolved)
}

private fun selectAdjacent(
    hold: ThreadHold,
    forward: Boolean,
): ThreadStep {
    val rows = projectOrEmpty(hold)
    if (rows.isEmpty()) return ThreadStep(hold)
    val index = rows.indexOfFirst { it.id == hold.highlight }
    val next =
        when {
            index < 0 && forward -> 0
            index < 0 -> rows.lastIndex
            forward -> index + 1
            else -> index - 1
        }
    if (next !in rows.indices) return ThreadStep(hold)
    val id = rows[next].id
    if (id == hold.highlight) return ThreadStep(hold)
    return ThreadStep(hold.copy(highlight = id))
}

private fun jumpTarget(
    hold: ThreadHold,
    forward: Boolean,
): Long? {
    val rows = projectOrEmpty(hold)
    if (rows.isEmpty()) return null
    val fresh = rows.filter { it.fresh }
    val pool = fresh.ifEmpty { rows }
    val index = pool.indexOfFirst { it.id == hold.highlight }
    val next =
        if (forward) {
            if (index < 0) 0 else (index + 1) % pool.size
        } else if (index < 0) {
            pool.lastIndex
        } else {
            (index - 1 + pool.size) % pool.size
        }
    return pool[next].id
}
