package com.orbin.provider.lynxchan

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.provider.common.HtmlText
import com.orbin.provider.common.MediaMapping
import com.orbin.provider.lynxchan.api.LynxChanBoard
import com.orbin.provider.lynxchan.api.LynxChanBoardsResponse
import com.orbin.provider.lynxchan.api.LynxChanCatalogThread
import com.orbin.provider.lynxchan.api.LynxChanFile
import com.orbin.provider.lynxchan.api.LynxChanPost
import com.orbin.provider.lynxchan.api.LynxChanThreadResponse
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Instant

/**
 * Maps LynxChan wire DTOs to Orbin domain models for a specific [site]. All URL construction and
 * engine-specific quirks live here, so the rest of the app stays engine-agnostic.
 */
private val SAFE_BOARD_CODE = Regex("^[A-Za-z0-9_-]+$")

class LynxChanMapper(
    private val site: LynxChanSite,
) {
    fun mapBoards(response: LynxChanBoardsResponse): List<Board> =
        response.data.boards
            .filterNot { it.inactive }
            .mapNotNull(::mapBoard)

    private fun mapBoard(dto: LynxChanBoard): Board? {
        if (!SAFE_BOARD_CODE.matches(dto.boardUri)) return null
        return Board(
            id = BoardId(dto.boardUri),
            title = HtmlText.decodeEntities(dto.boardName),
            description = HtmlText.decodeEntities(dto.boardDescription),
            isNsfw = site.nsfwByDefault,
        )
    }

    fun mapCatalog(
        board: BoardId,
        threads: List<LynxChanCatalogThread>,
    ): List<CatalogThread> =
        threads.mapNotNull { dto ->
            if (dto.threadId <= 0L) return@mapNotNull null
            val threadId = ThreadId(dto.threadId)
            CatalogThread(
                key = ThreadKey(site.providerId, board, threadId),
                originalPost = mapCatalogPost(board, threadId, dto),
                stats = mapCatalogStats(dto),
            )
        }

    private fun mapCatalogStats(dto: LynxChanCatalogThread): ThreadStats =
        ThreadStats(
            replyCount = dto.postCount,
            imageCount = dto.fileCount,
            isSticky = dto.pinned,
            isClosed = dto.locked,
            lastModifiedMillis = dto.lastBump.parseIsoOrZero(),
        )

    private fun mapCatalogPost(
        board: BoardId,
        threadId: ThreadId,
        dto: LynxChanCatalogThread,
    ): Post {
        val comment = LynxChanCommentParser.parse(dto.markdown, board.value, site.siteUrl)
        return Post(
            id = PostId(dto.threadId),
            board = board,
            threadId = threadId,
            isOriginalPost = true,
            subject = dto.subject?.takeIf { it.isNotBlank() }?.let(HtmlText::decodeEntities),
            comment = comment,
            createdAtMillis = dto.creation.parseIsoOrNull() ?: dto.lastBump.parseIsoOrZero(),
            attachments = mapCatalogAttachments(dto),
            repliesTo = comment.quotedPosts.toImmutableList(),
            backlinks = persistentListOf(),
        )
    }

    private fun mapCatalogAttachments(dto: LynxChanCatalogThread): ImmutableList<MediaAttachment> {
        val mappedFiles = dto.files.mapNotNull(::mapFile)
        if (mappedFiles.isNotEmpty()) return mappedFiles.toImmutableList()
        return listOfNotNull(catalogThumbAttachment(dto)).toImmutableList()
    }

    private fun catalogThumbAttachment(dto: LynxChanCatalogThread): MediaAttachment? {
        val thumb = dto.thumb.toSafeMediaLocation() ?: return null
        val mime = dto.mime.orEmpty()
        val url = MediaMapping.resolveLocation(site.siteUrl, thumb)
        return MediaAttachment(
            id = thumb,
            // Catalog previews don't expose the original filename or a full-resolution source; the
            // thumbnail is the only URL available until the thread itself is opened.
            originalFileName = MediaMapping.cleanFileName(MediaMapping.fileNameOf(thumb), "file"),
            extension = MediaMapping.extensionFromMime(mime),
            type = MediaMapping.typeFromMime(mime),
            sourceUrl = url,
            thumbnailUrl = url,
        )
    }

    fun mapThread(
        board: BoardId,
        response: LynxChanThreadResponse,
    ): Thread {
        require(response.threadId > 0L) { "Invalid thread id: ${response.threadId}" }
        val threadId = ThreadId(response.threadId)
        val op = mapOriginalPost(board, threadId, response)
        val replies = response.posts.mapNotNull { if (it.postId <= 0L) null else mapReplyPost(board, threadId, it) }
        return Thread(
            key = ThreadKey(site.providerId, board, threadId),
            originalPost = op,
            replies = replies.toImmutableList(),
            stats =
                ThreadStats(
                    replyCount = replies.size,
                    imageCount = response.files.size + response.posts.sumOf { it.files.size },
                    uniquePosterCount = response.uniquePosters ?: 0,
                    isSticky = response.pinned,
                    isClosed = response.locked,
                    isArchived = response.archived,
                    lastModifiedMillis =
                        maxOf(
                            op.createdAtMillis,
                            replies.maxOfOrNull { it.createdAtMillis } ?: 0L,
                        ),
                ),
        )
    }

    private fun mapOriginalPost(
        board: BoardId,
        threadId: ThreadId,
        response: LynxChanThreadResponse,
    ): Post {
        val comment = LynxChanCommentParser.parse(response.markdown, board.value, site.siteUrl)
        return Post(
            id = PostId(response.threadId),
            board = board,
            threadId = threadId,
            isOriginalPost = true,
            subject = response.subject?.takeIf { it.isNotBlank() }?.let(HtmlText::decodeEntities),
            comment = comment,
            poster =
                PosterInfo(
                    name = response.name?.takeIf { it.isNotBlank() }?.let(HtmlText::decodeEntities),
                    posterId = response.id,
                    capcode = response.signedRole,
                ),
            createdAtMillis = response.creation.parseIsoOrZero(),
            attachments = response.files.mapNotNull(::mapFile).toImmutableList(),
            repliesTo = comment.quotedPosts.toImmutableList(),
            backlinks = persistentListOf(),
        )
    }

    private fun mapReplyPost(
        board: BoardId,
        threadId: ThreadId,
        dto: LynxChanPost,
    ): Post {
        val comment = LynxChanCommentParser.parse(dto.markdown, board.value, site.siteUrl)
        return Post(
            id = PostId(dto.postId),
            board = board,
            threadId = threadId,
            isOriginalPost = false,
            subject = dto.subject?.takeIf { it.isNotBlank() }?.let(HtmlText::decodeEntities),
            comment = comment,
            poster =
                PosterInfo(
                    name = dto.name?.takeIf { it.isNotBlank() }?.let(HtmlText::decodeEntities),
                    posterId = dto.id,
                    capcode = dto.signedRole,
                ),
            createdAtMillis = dto.creation.parseIsoOrZero(),
            attachments = dto.files.mapNotNull(::mapFile).toImmutableList(),
            repliesTo = comment.quotedPosts.toImmutableList(),
            backlinks = persistentListOf(),
        )
    }

    private fun mapFile(file: LynxChanFile): MediaAttachment? {
        val type = MediaMapping.typeFromMime(file.mime)
        val source = file.path.toSafeMediaLocation() ?: return null
        val thumbnail = (file.thumb ?: file.path).toSafeMediaLocation() ?: source
        return MediaAttachment(
            id = source,
            originalFileName =
                MediaMapping.cleanFileName(
                    file.originalName,
                    MediaMapping.fileNameOf(source).ifBlank { "file" },
                ),
            extension =
                MediaMapping
                    .fileNameOf(source)
                    .substringAfterLast('.', missingDelimiterValue = "")
                    .ifBlank { MediaMapping.extensionFromMime(file.mime) },
            type = type,
            sourceUrl = MediaMapping.resolveLocation(site.siteUrl, source),
            thumbnailUrl = MediaMapping.resolveLocation(site.siteUrl, thumbnail),
            width = file.width,
            height = file.height,
            sizeBytes = file.size,
        )
    }

    private fun String?.parseIsoOrNull(): Long? =
        this?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }

    private fun String?.parseIsoOrZero(): Long = parseIsoOrNull() ?: 0L

    private fun String?.toSafeMediaLocation(): String? = MediaMapping.safeLocation(this, site::isAllowedMediaHost)
}
