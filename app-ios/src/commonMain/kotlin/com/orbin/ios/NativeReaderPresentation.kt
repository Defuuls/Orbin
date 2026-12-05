package com.orbin.ios

import com.orbin.core.model.AppSettings
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.core.model.activityMillis
import com.orbin.provider.api.ProviderMetadata

/*
 * What the native SwiftUI reader shows, built from the app's own models without touching the
 * network or storage: iosMain loads the data and hands it here, Swift only draws the records.
 */

data class NativeBoardRecord(
    val id: String,
    val providerId: String,
    val code: String,
    val title: String,
    val siteLabel: String,
    val isFavorite: Boolean,
)

data class NativeFeedRecord(
    val id: String,
    val providerId: String,
    val boardCode: String,
    val threadId: Long,
    val siteLabel: String,
    val title: String,
    val excerpt: String,
    val timeLabel: String,
    val replyCount: Int,
    val fileCount: Int,
    val isWatched: Boolean,
    val isSaved: Boolean,
    val isUnread: Boolean,
    val thumbnailUrl: String?,
    val webUrl: String?,
    /**
     * The opening post's file when it plays (video, WebM or audio), so a tap on the thumbnail
     * plays it; null for an image or no file. Built as the thread viewer builds its pages, so the
     * spoiler and violent-media covers and the permanent filter apply the same way.
     */
    val video: NativeViewerMediaItem? = null,
    /**
     * The opening post's file is behind a cover (spoilered by the poster, or labelled violent or
     * NSFW while those covers are on): the thumbnail is not shown until the file is opened.
     */
    val isCovered: Boolean = false,
)

data class NativePostRecord(
    val id: Long,
    val author: String,
    val isOP: Boolean,
    val timeLabel: String,
    val body: String,
    val bodySpans: List<NativeTextSpan>,
    val depth: Int,
    val isUnread: Boolean,
    val mediaUrl: String?,
    val isVideo: Boolean,
    val thumbnailUrl: String? = null,
    /** The post's file is behind a cover; its thumbnail is not shown until the file is opened. */
    val isCovered: Boolean = false,
)

/** The site's boards the native board list shows, with the user's favorites marked. */
fun nativeBoardRecords(
    meta: ProviderMetadata,
    boards: List<Board>,
    favorites: Set<BoardId>,
): List<NativeBoardRecord> =
    boards.filter { nativeShowsBoard(it) }.map { board ->
        NativeBoardRecord(
            id = "${meta.id.value}/${board.id.value}",
            providerId = meta.id.value,
            code = board.id.value,
            title = board.title,
            siteLabel = meta.displayName,
            isFavorite = board.id in favorites,
        )
    }

/**
 * The boards a feed loads, at most [NATIVE_BOARDS_PER_REFRESH]: one board when [boardCode] is set;
 * for All ([everyBoard]) the first boards the site lists that may show; otherwise Home: the
 * followed boards, then the starred [favorites]. The native reader has no follow action, so a
 * new reader fills Home by starring boards.
 */
fun nativeFeedBoards(
    boardCode: String?,
    everyBoard: Boolean,
    followed: Set<BoardId>,
    favorites: Set<BoardId>,
    directory: Collection<Board>,
): List<BoardId> =
    when {
        boardCode != null -> listOf(BoardId(boardCode))
        everyBoard ->
            directory
                .filter { nativeShowsBoard(it) }
                .map { it.id }
        else -> (followed + favorites).toList()
    }.take(NATIVE_BOARDS_PER_REFRESH)

/** One board's feed rows: the filtered catalog, capped, with watch, save and unread marks. */
fun nativeFeedRecords(
    meta: ProviderMetadata,
    board: Board?,
    threads: List<CatalogThread>,
    bookmarks: Map<ThreadKey, Bookmark>,
    settings: AppSettings,
    nowMillis: Long,
): List<NativeFeedRecord> =
    nativeFeedThreads(board, threads, settings).take(NATIVE_THREADS_PER_BOARD).map { thread ->
        val key = thread.key
        val bookmark = bookmarks[key]
        val opPost = thread.originalPost
        val plain = opPost.comment.plainText()
        NativeFeedRecord(
            id = nativeThreadId(key),
            providerId = key.provider.value,
            boardCode = key.board.value,
            threadId = key.thread.value,
            siteLabel = meta.displayName,
            title = opPost.subject ?: plain.take(TITLE_FALLBACK_CHARS),
            excerpt = plain.take(EXCERPT_CHARS),
            timeLabel = nativeRelativeTime(thread.activityMillis(), nowMillis),
            replyCount = thread.stats.replyCount,
            fileCount = thread.stats.imageCount,
            isWatched = bookmark?.isWatched == true,
            isSaved = bookmark != null,
            isUnread = bookmark?.hasUnread == true,
            thumbnailUrl = opPost.attachments.firstOrNull()?.thumbnailUrl,
            webUrl = nativeThreadWebUrl(meta, key),
            video = nativeFeedVideo(opPost),
            isCovered = opPost.attachments.firstOrNull()?.isSpoiler == true,
        )
    }

/** The opening post's first file when it plays, as the viewer's page for it; null otherwise. */
internal fun nativeFeedVideo(opPost: Post): NativeViewerMediaItem? =
    nativeViewerThreadMedia(listOf(opPost))
        .firstOrNull { it.postId == opPost.id.value }
        ?.takeIf { it.kind in NATIVE_PLAYABLE_KINDS }

private val NATIVE_PLAYABLE_KINDS =
    setOf(NativeViewerMediaKind.VIDEO.name, NativeViewerMediaKind.WEBM.name, NativeViewerMediaKind.AUDIO.name)

/** A thread's posts in reply order, nested by depth, with rich bodies and new-since-last-visit marks. */
fun nativePostRecords(
    key: ThreadKey,
    posts: List<Post>,
    memory: ThreadMemory,
    nowMillis: Long,
): List<NativePostRecord> {
    val opId = posts.firstOrNull()?.id
    return nativeThreadRows(posts, nativeThreadId(key)).map { row ->
        val post = row.post
        val media = post.attachments.firstOrNull()
        val rich = nativeRichText(post.comment)
        NativePostRecord(
            id = post.id.value,
            author = post.poster.name ?: "Anonymous",
            isOP = post.id == opId,
            timeLabel = nativeRelativeTime(post.createdAtMillis, nowMillis),
            body = rich.text,
            bodySpans = rich.spans,
            depth = row.depth,
            isUnread = nativePostIsUnread(post.id.value, memory),
            mediaUrl = media?.sourceUrl,
            isVideo = media?.type == MediaType.VIDEO,
            thumbnailUrl = media?.thumbnailUrl,
            isCovered = media?.isSpoiler == true,
        )
    }
}

/** Opening a thread reads it: the next visit marks only what arrived after this one. */
fun nativeMemoryAfterVisit(
    memory: ThreadMemory,
    posts: List<Post>,
): ThreadMemory {
    val ids = posts.map { it.id.value }
    return memory.copy(knownPostIds = memory.knownPostIds + ids, seenPostIds = memory.seenPostIds + ids)
}

internal fun nativeThreadId(key: ThreadKey): String = "${key.provider.value}/${key.board.value}/${key.thread.value}"

/** Followed boards the feed loads per refresh. */
const val NATIVE_BOARDS_PER_REFRESH = 5
private const val NATIVE_THREADS_PER_BOARD = 20
private const val TITLE_FALLBACK_CHARS = 80
private const val EXCERPT_CHARS = 180
