package com.orbin.presentation.feed

import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.UserContentFilters
import com.orbin.core.model.activityMillis
import com.orbin.core.model.comparator
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.core.model.matchesFilterTokens
import com.orbin.core.model.sortTitle
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import kotlinx.collections.immutable.toPersistentList

internal data class ReaderSnapshot(
    val catalog: FeedLayout = FeedLayout.Compact,
    val overrides: Map<String, FeedLayout> = emptyMap(),
    val hidePatterns: List<String> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val savedKeys: Set<ThreadKey> = emptySet(),
    val readKeys: Set<ThreadKey> = emptySet(),
) {
    /** A surface with no stored choice keeps the global catalog mode. */
    fun layoutFor(target: FeedTarget): FeedLayout = overrides[target.surfaceKey()] ?: catalog
}

internal data class LoadSnapshot(
    val sites: Map<com.orbin.core.model.ProviderId, SiteCatalog> = emptyMap(),
    val ready: Boolean = false,
    val noSites: Boolean = false,
    val target: FeedTarget = FeedTarget.Home,
)

private const val PREVIEW_CAP = 3
private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val HOURS_PER_DAY = 24L

internal fun projectFeed(
    load: LoadSnapshot,
    reader: ReaderSnapshot,
    session: FeedSession,
    now: Long,
): ScreenState<FeedContent> {
    val failures = load.sites.values.flatMap { it.failures }
    val selected = load.sites.values.sumOf { it.selectedBoards }
    earlyState(load, failures, selected)?.let { return it }
    val posts = projectPosts(load, reader, session, now)
    if (posts.isEmpty() && failures.isEmpty()) return ScreenState.Empty(MessageKey.FEED_EMPTY_NO_THREADS)
    return ScreenState.Content(
        data = feedContent(load.target, posts, reader, session),
        refreshing = session.refreshing,
        partialFailures = failures,
    )
}

private fun projectPosts(
    load: LoadSnapshot,
    reader: ReaderSnapshot,
    session: FeedSession,
    now: Long,
): List<FeedPost> {
    val marks = reader.bookmarks.associateBy { it.key }
    val patterns = UserContentFilters(threadPatterns = reader.hidePatterns)
    patterns.beginPass()
    return load.sites.values
        .flatMap { it.threads }
        .filter { thread -> keep(thread, reader, session, patterns) }
        .sortedWith(session.sort.toFeedSort().comparator())
        .map { thread -> toPost(thread, marks, reader, session, now) }
}

private fun keep(
    thread: CatalogThread,
    reader: ReaderSnapshot,
    session: FeedSession,
    patterns: UserContentFilters,
): Boolean {
    val hidden = postId(thread) in session.hidden
    val blocked = thread.matchesFilterTokens(emptySet()) || patterns.hidesThread(thread)
    val readHidden = session.hideRead && thread.key in reader.readKeys && !hidden
    return !blocked && !readHidden && (session.showHidden || !hidden)
}

private fun toPost(
    thread: CatalogThread,
    marks: Map<ThreadKey, Bookmark>,
    reader: ReaderSnapshot,
    session: FeedSession,
    now: Long,
): FeedPost {
    val id = postId(thread)
    val mark = marks[thread.key]
    val stamp = feedAge(now, thread.activityMillis())
    val watched = session.watched[id] ?: (mark?.isWatched == true)
    val saved = session.saved[id] ?: (thread.key in reader.savedKeys)
    val files = thread.feedFiles()
    return FeedPost(
        key = thread.key,
        title = thread.sortTitle(),
        board = "/${thread.key.board.value}/",
        replies = thread.stats.replyCount,
        images = thread.stats.imageCount,
        age = stamp.first,
        ageCount = stamp.second,
        media = files.firstOrNull(),
        saved = saved,
        watched = watched,
        unread = if (watched && mark != null) mark.unreadCount else 0,
        files = files.toPersistentList(),
        body = thread.originalPost.comment.plainText(),
        previews =
            thread.previewReplies
                .map { it.comment.plainText() }
                .filter { it.isNotEmpty() }
                .take(PREVIEW_CAP)
                .toPersistentList(),
    )
}

private fun feedContent(
    target: FeedTarget,
    posts: List<FeedPost>,
    reader: ReaderSnapshot,
    session: FeedSession,
): FeedContent =
    FeedContent(
        heading = heading(target),
        posts = posts.toPersistentList(),
        layout = reader.layoutFor(target),
        sort = session.sort,
        target = target,
        newCount = posts.sumOf { it.unread },
        hiddenCount = session.hidden.size,
        showingHidden = session.showHidden,
        hideRead = session.hideRead,
        revealed = session.revealed,
        menuPost = posts.firstOrNull { it.id == session.menuId },
        scrollToken = session.scrollToken,
        focusId = session.focusId,
        focusToken = session.focusToken,
        scopes = target !is FeedTarget.Board,
        layoutSheet = session.layoutSheet,
    )

private fun heading(target: FeedTarget): FeedHeading =
    when (target) {
        FeedTarget.Home -> FeedHeading.Home
        FeedTarget.Starred -> FeedHeading.Starred
        FeedTarget.All -> FeedHeading.All
        is FeedTarget.Board -> FeedHeading.Board(target.boardId.value)
    }

private fun earlyState(
    load: LoadSnapshot,
    failures: List<com.orbin.presentation.state.PartialFailure>,
    selected: Int,
): ScreenState<FeedContent>? =
    when {
        !load.ready -> ScreenState.Loading
        load.noSites -> ScreenState.Empty(MessageKey.EMPTY_NO_SITES)
        selected == 0 && failures.isEmpty() -> ScreenState.Empty(emptyReason(load.target))
        else -> null
    }

private fun emptyReason(target: FeedTarget): MessageKey =
    when (target) {
        FeedTarget.Home -> MessageKey.EMPTY_CHOOSE_BOARDS
        FeedTarget.Starred -> MessageKey.EMPTY_NO_STARS
        FeedTarget.All, is FeedTarget.Board -> MessageKey.FEED_EMPTY_NO_THREADS
    }

internal fun postId(thread: CatalogThread): String =
    "${thread.key.provider.value}/${thread.key.board.value}/${thread.key.thread.value}"

internal fun feedAge(
    now: Long,
    at: Long,
): Pair<FeedAge, Int> {
    val elapsed = (now - at).coerceAtLeast(0L)
    val hour = MILLIS_PER_MINUTE * MINUTES_PER_HOUR
    val day = hour * HOURS_PER_DAY
    return when {
        elapsed < MILLIS_PER_MINUTE -> FeedAge.Now to 0
        elapsed < hour -> FeedAge.Minutes to (elapsed / MILLIS_PER_MINUTE).toInt()
        elapsed < day -> FeedAge.Hours to (elapsed / hour).toInt()
        else -> FeedAge.Days to (elapsed / day).toInt().coerceAtLeast(1)
    }
}

private fun CatalogThread.feedFiles(): List<FeedMedia> =
    originalPost.attachments
        .filter { !it.isPermanentlyFiltered() && it.type != MediaType.AUDIO }
        .map { it.toFeedMedia() }

private fun MediaAttachment.toFeedMedia(): FeedMedia =
    FeedMedia(
        id = id,
        fileName = originalFileName,
        extension = extension,
        kind =
            when (type) {
                MediaType.VIDEO -> FeedMediaKind.Video
                MediaType.ANIMATED_IMAGE -> FeedMediaKind.Gif
                MediaType.IMAGE, MediaType.AUDIO, MediaType.UNKNOWN -> FeedMediaKind.Still
            },
        spoiler = isSpoiler,
        width = width,
        height = height,
        thumbnailUrl = thumbnailUrl,
        sourceUrl = sourceUrl,
        description = originalFileName.ifBlank { extension },
        durationMs = durationMs,
    )
