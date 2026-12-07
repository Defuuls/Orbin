package com.orbin.provider.lynxchan

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.MediaType
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.provider.api.UriParts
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
private const val HEX_RADIX = 16
private const val NIBBLE_BITS = 4
private const val PERCENT_ESCAPE_LENGTH = 3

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
            title = LynxChanCommentParser.decodeEntities(dto.boardName),
            description = LynxChanCommentParser.decodeEntities(dto.boardDescription),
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
            subject = dto.subject?.takeIf { it.isNotBlank() }?.let(LynxChanCommentParser::decodeEntities),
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
        val url = site.resolveMediaLocation(thumb)
        return MediaAttachment(
            id = thumb,
            // Catalog previews don't expose the original filename or a full-resolution source; the
            // thumbnail is the only URL available until the thread itself is opened.
            originalFileName = sanitizeFileName(mediaFileName(thumb), "file"),
            extension = mime.toExtension(),
            type = mime.toMediaType(),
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
            subject = response.subject?.takeIf { it.isNotBlank() }?.let(LynxChanCommentParser::decodeEntities),
            comment = comment,
            poster =
                PosterInfo(
                    name = response.name?.takeIf { it.isNotBlank() }?.let(LynxChanCommentParser::decodeEntities),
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
            subject = dto.subject?.takeIf { it.isNotBlank() }?.let(LynxChanCommentParser::decodeEntities),
            comment = comment,
            poster =
                PosterInfo(
                    name = dto.name?.takeIf { it.isNotBlank() }?.let(LynxChanCommentParser::decodeEntities),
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
        val type = file.mime.toMediaType()
        val source = file.path.toSafeMediaLocation() ?: return null
        val thumbnail = (file.thumb ?: file.path).toSafeMediaLocation() ?: source
        return MediaAttachment(
            id = source,
            originalFileName = sanitizeFileName(file.originalName, mediaFileName(source).ifBlank { "file" }),
            extension =
                mediaFileName(source)
                    .substringAfterLast(
                        '.',
                        missingDelimiterValue = "",
                    ).ifBlank { file.mime.toExtension() },
            type = type,
            sourceUrl = site.resolveMediaLocation(source),
            thumbnailUrl = site.resolveMediaLocation(thumbnail),
            width = file.width,
            height = file.height,
            sizeBytes = file.size,
        )
    }

    private fun String?.parseIsoOrNull(): Long? =
        this?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }

    private fun String?.parseIsoOrZero(): Long = parseIsoOrNull() ?: 0L

    private fun String.toMediaType(): MediaType =
        when {
            startsWith("image/gif") -> MediaType.ANIMATED_IMAGE
            startsWith("image/") -> MediaType.IMAGE
            startsWith("video/") -> MediaType.VIDEO
            startsWith("audio/") -> MediaType.AUDIO
            else -> MediaType.UNKNOWN
        }

    private fun String.toExtension(): String =
        when (this) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "video/webm" -> "webm"
            "video/mp4" -> "mp4"
            "audio/mpeg" -> "mp3"
            "audio/ogg" -> "ogg"
            else -> substringAfter('/', missingDelimiterValue = "bin")
        }

    /**
     * A media location may not carry control characters, whitespace, or a backslash: each of
     * those either breaks URL resolution or is an escaping/traversal attempt.
     */
    private fun String.hasUnsafeCharacters(): Boolean = any { it.isISOControl() || it.isWhitespace() } || contains("\\")

    /**
     * LynxChan normally returns root-relative media paths, while some deployments/proxies return
     * absolute media URLs. Accept absolute URLs only for the provider's own host or a CDN host
     * explicitly allowlisted in [LynxChanSite], and reject traversal, protocol-relative URLs and
     * non-HTTPS schemes.
     */
    private fun String?.toSafeMediaLocation(): String? {
        val value = this?.trim().orEmpty()
        if (value.isEmpty() || value.hasUnsafeCharacters()) return null
        return if (value.startsWith('/')) {
            val lower = value.lowercase()
            val hasUnsafeRelative =
                value.startsWith("//") ||
                    value.contains('?') ||
                    value.contains('#') ||
                    lower.contains("%2f") ||
                    lower.contains("%5c")
            val decoded = if (hasUnsafeRelative) null else percentDecode(value)
            val isSafePath = decoded != null && decoded.split('/').none { it == "." || it == ".." }
            value.takeIf { isSafePath }
        } else {
            val uri = UriParts.parse(value)
            val host = uri?.host
            val decodedPath = uri?.path?.let(::percentDecode)
            val hasTraversal = decodedPath == null || decodedPath.split('/').any { it == "." || it == ".." }
            val isAllowedAbsoluteUrl =
                !hasTraversal &&
                    uri.scheme.equals("https", ignoreCase = true) &&
                    host != null &&
                    site.isAllowedMediaHost(host)
            value.takeIf { isAllowedAbsoluteUrl }
        }
    }

    private fun percentDecode(input: String): String? {
        if ('%' !in input) return input
        val out = StringBuilder(input.length)
        var i = 0
        var valid = true
        while (i < input.length && valid) {
            val ch = input[i]
            if (ch == '%') {
                val hi = input.getOrNull(i + 1)?.digitToIntOrNull(HEX_RADIX)
                val lo = input.getOrNull(i + 2)?.digitToIntOrNull(HEX_RADIX)
                if (hi == null || lo == null) {
                    valid = false
                } else {
                    out.append(((hi shl NIBBLE_BITS) or lo).toChar())
                    i += PERCENT_ESCAPE_LENGTH
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString().takeIf { valid }
    }

    private fun LynxChanSite.resolveMediaLocation(location: String): String =
        if (location.startsWith("https://", ignoreCase = true)) {
            location
        } else {
            siteUrl.trimEnd('/') + location
        }

    private fun mediaFileName(location: String): String =
        UriParts.parse(location)?.path.orEmpty().substringAfterLast('/').ifBlank {
            location.substringAfterLast('/')
        }

    private fun sanitizeFileName(
        raw: String?,
        fallback: String,
    ): String {
        val stripped =
            raw
                ?.replace('\\', '/')
                ?.substringAfterLast('/')
                ?.replace("..", "")
                ?.filterNot { it.isISOControl() }
                ?.trim()
                ?.trimStart('.')
        return stripped?.takeIf { it.isNotEmpty() } ?: fallback
    }
}
