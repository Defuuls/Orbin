package com.orbin.presentation.thread

import com.orbin.core.model.JumpButtonEdge
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.SwipeAction
import com.orbin.core.model.SwipeTarget
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.media.ThreadFile
import com.orbin.domain.media.viewerFiles
import com.orbin.domain.thread.replyDepths
import com.orbin.presentation.copy.MessageKey

/**
 * Remembers which posts this visit saw, without treating a first visit as new.
 * [ThreadMemory.seenPostIds] is pruned to posts that are still in the thread.
 * Returns [memory] unchanged when the stored sets already match.
 */
internal fun recordKnown(
    memory: ThreadMemory,
    thread: Thread,
): ThreadMemory {
    val ids = thread.allPosts.mapTo(mutableSetOf()) { it.id.value }
    val seen = (memory.seenPostIds intersect ids) + thread.originalPost.id.value
    if (memory.knownPostIds == ids && memory.seenPostIds == seen) return memory
    return memory.copy(knownPostIds = ids, seenPostIds = seen)
}

private const val FOLD_PREFIX = "post:"

/** Visual nesting stops here. Deeper replies keep their logical depth for collapse and show a parent link. */
internal const val VISUAL_DEPTH_CAP = 4

/** The fold key stored beside the old reader's paths, which this screen does not reuse. */
internal fun foldKey(postId: Long): String = "$FOLD_PREFIX$postId"

internal fun foldedIds(memoryPaths: Set<String>): Set<Long> =
    memoryPaths
        .mapNotNull { path ->
            path.removePrefix(FOLD_PREFIX).toLongOrNull()?.takeIf { path.startsWith(FOLD_PREFIX) }
        }.toSet()

internal fun projectThread(hold: ThreadHold): ThreadContent {
    val thread = requireNotNull(hold.thread)
    val posts = thread.allPosts
    val depths = replyDepths(posts)
    val folded = foldedIds(hold.memory.foldedPaths)
    val hidden = hold.memory.hiddenPostIds
    val files = thread.viewerFiles().groupBy { it.postId }
    val known = posts.mapTo(HashSet()) { it.id.value }
    val seen = hold.memory.seenPostIds
    val baseline = hold.visitBaseline
    val parents = parentIds(posts, depths)
    val opPoster = thread.originalPost.poster.posterId
    val visible = visiblePosts(hold, posts, depths, folded, hidden)
    val facts = RowFacts(depths, files, known, seen, folded, baseline, parents, opPoster)
    val rows =
        visible.map { (post, hiddenChildren) ->
            postRow(hold, post, facts, hiddenChildren)
        }
    val shown =
        if (hold.replyFilter ==
            ThreadReplyFilter.All
        ) {
            rows
        } else {
            rows.map { it.copy(depth = 0, parentId = null) }
        }
    val previewId = hold.previewStack.lastOrNull()
    val preview =
        previewId?.let { id -> posts.firstOrNull { it.id.value == id } }?.let { post ->
            postRow(hold, post, facts, hiddenChildren = 0)
        }
    return ThreadContent(
        title = hold.requestedTitle.ifBlank { thread.subject.orEmpty() }.ifBlank { "/${thread.key.board.value}/" },
        board = thread.key.board.value,
        posts = shown,
        newCount = shown.count { it.fresh },
        highlightId = hold.highlight,
        search = hold.search,
        textSelect = hold.textSelect,
        saved = hold.bookmark != null,
        watched = hold.bookmark?.isWatched == true,
        fromSavedCopy = hold.fromSaved,
        refreshError = hold.refreshError,
        effect = hold.effect,
        notice = hold.notice?.text(),
        pane = hold.pane,
        files = fileTiles(hold),
        fileFilter = hold.fileFilter,
        playback = playbackOf(hold),
        replyFilter = hold.replyFilter,
        preview = preview,
        jumpAtStart = hold.settings.threadReading.jumpButtonEdge == JumpButtonEdge.START,
        volumeKeys = hold.settings.threadReading.volumeKeyNavigation,
        autoCollapse = hold.autoCollapse,
        canSavePage = hold.canSavePage,
        canAutoCollapse = hold.canAutoCollapse,
    )
}

private fun parentIds(
    posts: List<Post>,
    depths: Map<PostId, Int>,
): Map<Long, Long> =
    posts.associate { post ->
        val parent =
            post.repliesTo
                .mapNotNull { quoted -> depths[quoted]?.let { quoted.value to it } }
                .minByOrNull { it.second }
                ?.first
        post.id.value to (parent ?: post.id.value)
    }

private data class RowFacts(
    val depths: Map<PostId, Int>,
    val files: Map<PostId, List<ThreadFile>>,
    val known: Set<Long>,
    val seen: Set<Long>,
    val folded: Set<Long>,
    val baseline: Set<Long>,
    val parents: Map<Long, Long>,
    val opPoster: String?,
)

private fun postRow(
    hold: ThreadHold,
    post: Post,
    facts: RowFacts,
    hiddenChildren: Int,
): ThreadPost {
    val id = post.id.value
    val fresh = facts.baseline.isNotEmpty() && !post.isOriginalPost && id !in facts.baseline && id !in facts.seen
    val parent = facts.parents[id]?.takeIf { it != id }
    val known = facts.known
    val folded = facts.folded
    val depths = facts.depths
    val opPoster = facts.opPoster
    return ThreadPost(
        id = id,
        opening = post.isOriginalPost,
        author = post.poster.name?.takeIf { it.isNotBlank() } ?: MessageKey.THREAD_ANONYMOUS.text(),
        time = formatLibraryTime(post.createdAtMillis),
        depth = depths[post.id] ?: 0,
        originalPoster = post.isOriginalPost || (opPoster != null && post.poster.posterId == opPoster),
        fresh = fresh,
        parentId = parent?.takeIf { (depths[post.id] ?: 0) > VISUAL_DEPTH_CAP },
        collapsed = id in folded,
        hiddenChildren = hiddenChildren,
        body = bodyRuns(post, known, hold.revealedText.contains(id)),
        plain = post.comment.plainText(),
        media = mediaOf(facts.files[post.id].orEmpty(), hold.revealedMedia),
        actions = actionsFor(if (post.isOriginalPost) SwipeTarget.POST else SwipeTarget.REPLY, hold),
        backlinks = post.backlinks.map { it.value }.filter { it in known },
    )
}

private fun actionsFor(
    target: SwipeTarget,
    hold: ThreadHold,
): List<ThreadAction> {
    val settings = hold.settings.swipeSettings
    val sequential = settings.sequentialSet(target)
    val configured =
        if (sequential.enabled) {
            sequential.activeActions(target)
        } else {
            settings.edgeSet(target).configuredActions()
        }
    return configured.mapNotNull(::toAction)
}

internal fun toAction(action: SwipeAction): ThreadAction? =
    when (action) {
        SwipeAction.WATCH -> ThreadAction.Watch
        SwipeAction.SAVE -> ThreadAction.Save
        SwipeAction.HIDE -> ThreadAction.Hide
        SwipeAction.COLLAPSE -> ThreadAction.Collapse
        SwipeAction.SHARE -> ThreadAction.Share
        SwipeAction.OPEN_MEDIA -> ThreadAction.OpenMedia
        SwipeAction.COPY_LINK -> ThreadAction.CopyLink
        SwipeAction.COPY_TEXT -> ThreadAction.CopyText
        SwipeAction.OPEN_IN_BROWSER -> ThreadAction.OpenBrowser
        else -> null
    }

private fun keepsReply(
    hold: ThreadHold,
    opening: Post?,
    post: Post,
): Boolean {
    val fresh =
        hold.visitBaseline.isNotEmpty() &&
            !post.isOriginalPost &&
            post.id.value !in hold.visitBaseline &&
            post.id.value !in hold.memory.seenPostIds
    return when (hold.replyFilter) {
        ThreadReplyFilter.All -> true
        ThreadReplyFilter.OriginalPoster ->
            post.isOriginalPost ||
                opening?.let { samePoster(it.poster, post.poster) } == true
        ThreadReplyFilter.Fresh -> post.isOriginalPost || fresh
    }
}

private fun samePoster(
    opening: PosterInfo,
    reply: PosterInfo,
): Boolean {
    val opId = opening.posterId
    val id = reply.posterId
    val opTrip = opening.tripcode
    val trip = reply.tripcode
    return when {
        !opId.isNullOrBlank() && !id.isNullOrBlank() -> opId == id
        !opTrip.isNullOrBlank() && !trip.isNullOrBlank() -> opTrip == trip
        else -> false
    }
}

private fun visiblePosts(
    hold: ThreadHold,
    posts: List<Post>,
    depths: Map<PostId, Int>,
    folded: Set<Long>,
    hidden: Set<Long>,
): List<Pair<Post, Int>> {
    val opening = posts.firstOrNull()
    val query = hold.search.trim()
    val filtering = query.isNotEmpty() || hold.replyFilter != ThreadReplyFilter.All
    if (filtering) {
        return posts
            .filter { post ->
                post.id.value !in hidden &&
                    keepsReply(hold, opening, post) &&
                    (
                        query.isEmpty() ||
                            post.comment.plainText().contains(query, ignoreCase = true) ||
                            post.poster.name
                                .orEmpty()
                                .contains(query, ignoreCase = true)
                    )
            }.map { it to 0 }
    }
    val rows = mutableListOf<Pair<Post, Int>>()
    var skipBelow: Int? = null
    var hiddenCount = 0
    var parent = -1
    posts.forEach { post ->
        if (post.id.value in hidden) return@forEach
        val depth = depths[post.id] ?: 0
        val skipping = skipBelow
        if (skipping != null && depth > skipping) {
            hiddenCount += 1
            return@forEach
        }
        if (skipping != null && parent >= 0) {
            val previous = rows[parent]
            rows[parent] = previous.first to hiddenCount
            skipBelow = null
            hiddenCount = 0
        }
        rows.add(post to 0)
        if (post.id.value in folded) {
            skipBelow = depth
            hiddenCount = 0
            parent = rows.lastIndex
        }
    }
    if (skipBelow != null && parent >= 0) {
        val previous = rows[parent]
        rows[parent] = previous.first to hiddenCount
    }
    return rows
}

/** [files] are this post's files in the shared numbering; [revealed] holds the keys of uncovered spoilers. */
private fun mediaOf(
    files: List<ThreadFile>,
    revealed: Set<String>,
): List<ThreadMedia> =
    files.map { entry ->
        val file = entry.attachment
        ThreadMedia(
            viewerIndex = entry.index,
            width = file.width,
            height = file.height,
            kind = file.threadKind(),
            spoiler = file.isSpoiler,
            revealed = entry.key in revealed,
            description = file.originalFileName.ifBlank { file.extension },
            url = file.sourceUrl,
        )
    }

internal fun MediaAttachment.threadKind(): ThreadMediaKind =
    when (type) {
        MediaType.VIDEO -> ThreadMediaKind.Video
        MediaType.ANIMATED_IMAGE -> ThreadMediaKind.Gif
        MediaType.IMAGE, MediaType.AUDIO, MediaType.UNKNOWN -> ThreadMediaKind.Still
    }

private fun bodyRuns(
    post: Post,
    known: Set<Long>,
    spoilersOpen: Boolean,
): List<ThreadRun> {
    if (post.comment.nodes.isEmpty()) {
        val plain = post.comment.plainText()
        return if (plain.isEmpty()) emptyList() else listOf(ThreadRun.Words(plain, ThreadStyle.Plain))
    }
    return buildList { appendNodes(post.comment.nodes, ThreadStyle.Plain, known, spoilersOpen) }
}

private fun MutableList<ThreadRun>.appendNodes(
    nodes: List<PostNode>,
    style: ThreadStyle,
    known: Set<Long>,
    spoilersOpen: Boolean,
) {
    nodes.forEach { node ->
        when (node) {
            is PostNode.Text -> add(ThreadRun.Words(node.text, style))
            PostNode.LineBreak -> add(ThreadRun.Break)
            is PostNode.QuoteLink -> add(quoteRun(node, known))
            is PostNode.Link -> add(ThreadRun.Web(node.url, linkLabel(node)))
            is PostNode.Styled -> appendStyled(node, style, known, spoilersOpen)
        }
    }
}

private fun MutableList<ThreadRun>.appendStyled(
    node: PostNode.Styled,
    outer: ThreadStyle,
    known: Set<Long>,
    spoilersOpen: Boolean,
) {
    val next = node.style.toThreadStyle(outer)
    if (next == ThreadStyle.Spoiler && !spoilersOpen) {
        add(ThreadRun.Words("", ThreadStyle.Spoiler))
    } else {
        appendNodes(node.children, next, known, spoilersOpen)
    }
}

private fun com.orbin.core.model.InlineStyle.toThreadStyle(outer: ThreadStyle): ThreadStyle =
    when (this) {
        com.orbin.core.model.InlineStyle.GREENTEXT -> ThreadStyle.Green
        com.orbin.core.model.InlineStyle.SPOILER -> ThreadStyle.Spoiler
        com.orbin.core.model.InlineStyle.BOLD,
        com.orbin.core.model.InlineStyle.HEADING,
        -> ThreadStyle.Strong
        else -> outer
    }

private fun quoteRun(
    node: PostNode.QuoteLink,
    known: Set<Long>,
): ThreadRun.Quote {
    val board =
        node.board
            ?.value
            ?.let { "/$it/" }
            .orEmpty()
    val marker = if (node.isOp) " (OP)" else ""
    return ThreadRun.Quote(
        postId = node.target.value,
        label = ">>$board${node.target.value}$marker",
        reachable = node.target.value in known && !node.isDead,
    )
}

private fun linkLabel(node: PostNode.Link): String {
    val text =
        node.children
            .filterIsInstance<PostNode.Text>()
            .joinToString(separator = "") { it.text }
            .trim()
    return text.ifBlank { node.url }
}
