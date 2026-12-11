package com.orbin.presentation.thread

import com.orbin.presentation.copy.MessageKey

/**
 * Quote previews, reply filters, anchored collapse, saving a page, and per-board auto-collapse.
 * Returns null for every other intent so [reduce] keeps those.
 */
internal fun readingReduce(
    hold: ThreadHold,
    intent: ThreadIntent,
): ThreadStep? =
    when (intent) {
        is ThreadIntent.Preview -> preview(hold, intent.postId)
        ThreadIntent.ClosePreview -> ThreadStep(hold.copy(previewStack = hold.previewStack.dropLast(1)))
        is ThreadIntent.SetReplyFilter ->
            ThreadStep(hold.copy(replyFilter = intent.filter, previewStack = emptyList()))
        is ThreadIntent.AnchorBranch -> anchorBranch(hold, intent.postId)
        ThreadIntent.SavePage -> ThreadStep(hold, ThreadWork.SavePage)
        is ThreadIntent.SetAutoCollapse -> ThreadStep(hold, ThreadWork.SetAutoCollapse(intent.enabled))
        else -> null
    }

private fun preview(
    hold: ThreadHold,
    postId: Long,
): ThreadStep {
    if (!hold.settings.threadReading.quotePreviews) return jumpTo(hold, postId)
    val known = hold.thread?.allPosts?.any { it.id.value == postId } == true
    if (!known) return ThreadStep(hold.copy(notice = MessageKey.THREAD_REPLY_MISSING))
    return ThreadStep(hold.copy(previewStack = pushPreview(hold.previewStack, postId), notice = null))
}

private fun anchorBranch(
    hold: ThreadHold,
    postId: Long,
): ThreadStep {
    val blocked = jumpNotice(hold, postId)
    if (blocked != null) return ThreadStep(hold.copy(notice = blocked))
    val memory = anchoredFolds(hold, postId)
    val visible = projectOrEmpty(hold.copy(memory = memory)).any { it.id == postId }
    if (!visible) return ThreadStep(hold.copy(notice = MessageKey.THREAD_REPLY_HIDDEN))
    val seen = memory.copy(seenPostIds = memory.seenPostIds + postId)
    return writeMemory(hold.copy(highlight = postId, notice = null, previewStack = emptyList()), seen)
}

private fun writeMemory(
    hold: ThreadHold,
    memory: com.orbin.core.model.ThreadMemory,
): ThreadStep = ThreadStep(hold.copy(memory = memory), ThreadWork.WriteMemory(memory))
