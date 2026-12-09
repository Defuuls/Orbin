package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.BoardId
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.Post
import com.orbin.core.model.PostId
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadStats
import com.orbin.domain.filter.ContentPolicy
import com.orbin.provider.api.ProviderException
import com.orbin.provider.common.HtmlText
import com.orbin.provider.common.MediaMapping
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Reads one FoolFuuka thread body into a [Thread].
 *
 * Every thread then passes through [ContentPolicy.visibleThread], and every media URL through
 * [MediaMapping.safeLocation]. A URL that is not safe is dropped; the post stays, without that file.
 * Ghost posts (`subnum` above zero) are omitted: a post id is a single number and cannot name one.
 */
internal object FoolFuukaThreadParser {
    fun parse(
        catalog: DeletedThreadArchiveCatalog,
        board: String,
        body: String,
    ): OrbinResult<Thread> {
        val root = body.readObject()
        val built =
            if (root != null && "error" !in root) {
                root.threadObject()?.let { mapThread(catalog, board, it) }
            } else {
                null
            }
        return when {
            root == null -> OrbinResult.Failure(DataError.Parse())
            "error" in root -> OrbinResult.Failure(DataError.NotFound())
            built == null -> OrbinResult.Failure(DataError.Parse())
            else -> applyPolicy(built)
        }
    }

    private fun applyPolicy(thread: Thread): OrbinResult<Thread> {
        val visible = ContentPolicy.visibleThread(thread)
        return if (visible == null) {
            OrbinResult.Failure(
                DataError.NotFound(ContentPolicy.BLOCKED_THREAD_MESSAGE, ProviderException.Blocked()),
            )
        } else {
            OrbinResult.Success(visible)
        }
    }

    private fun String.readObject(): JsonObject? =
        try {
            Json.parseToJsonElement(this) as? JsonObject
        } catch (_: SerializationException) {
            null
        }

    private fun JsonObject.threadObject(): JsonObject? =
        values.firstNotNullOfOrNull { value ->
            (value as? JsonObject)?.takeIf { it.obj("op") != null }
        }

    private fun mapThread(
        catalog: DeletedThreadArchiveCatalog,
        board: String,
        thread: JsonObject,
    ): Thread? {
        val opJson = thread.obj("op")
        val opNum = opJson?.long("num") ?: 0L
        val op =
            if (ARCHIVE_BOARD.matches(board) && opJson != null && opNum > 0L) {
                mapPost(catalog, BoardId(board), ThreadId(opNum), opJson, isOp = true)
            } else {
                null
            }
        if (op == null || opJson == null) return null
        val boardId = BoardId(board)
        val threadId = ThreadId(opNum)
        val replies =
            thread
                .postList()
                .mapNotNull { mapPost(catalog, boardId, threadId, it, isOp = false) }
                .filter { it.id != op.id }
                .distinctBy { it.id }
                .sortedBy { it.id.value }
                .toImmutableList()
        val posts = listOf(op) + replies
        return Thread(
            key = ThreadKey(catalog.providerId, boardId, threadId),
            originalPost = op,
            replies = replies,
            stats =
                ThreadStats(
                    replyCount = replies.size,
                    imageCount = posts.sumOf { it.attachments.size },
                    isSticky = opJson.flag("sticky"),
                    isClosed = opJson.flag("locked"),
                    lastModifiedMillis = posts.maxOf { it.createdAtMillis },
                ),
        )
    }

    private fun mapPost(
        catalog: DeletedThreadArchiveCatalog,
        board: BoardId,
        threadId: ThreadId,
        json: JsonObject,
        isOp: Boolean,
    ): Post? {
        val subnum = json.long("subnum") ?: 0L
        val num = json.long("num") ?: return null
        if (subnum > 0L || num <= 0L) return null
        val comment = FoolFuukaComment.parse(json.text("comment_processed") ?: json.text("comment"))
        val media = json.obj("media")?.let { mapMedia(catalog, num, it) }
        return Post(
            id = PostId(num),
            board = board,
            threadId = threadId,
            isOriginalPost = isOp,
            subject = (json.text("title_processed") ?: json.text("title"))?.let(HtmlText::decodeEntities),
            comment = comment,
            poster = poster(json),
            createdAtMillis = epochMillis(json.long("timestamp") ?: 0L),
            attachments = listOfNotNull(media).toImmutableList(),
            repliesTo = comment.quotedPosts.toImmutableList(),
        )
    }

    private fun poster(json: JsonObject): PosterInfo =
        PosterInfo(
            name = (json.text("name_processed") ?: json.text("name"))?.let(HtmlText::decodeEntities),
            tripcode = json.text("trip_processed") ?: json.text("trip"),
            capcode = json.text("capcode")?.takeUnless { it.equals("N", ignoreCase = true) },
            countryCode = json.text("poster_country"),
            countryName = json.text("poster_country_name")?.takeUnless { it.equals("false", ignoreCase = true) },
        )

    private fun mapMedia(
        catalog: DeletedThreadArchiveCatalog,
        postNum: Long,
        media: JsonObject,
    ): MediaAttachment? {
        val source = resolve(catalog, media.text("media_link") ?: media.text("remote_media_link")) ?: return null
        val thumb = resolve(catalog, media.text("thumb_link")) ?: source
        val fileName =
            MediaMapping.cleanFileName(
                media.text("media_filename_processed") ?: media.text("media_filename"),
                postNum.toString(),
            )
        val extension = fileName.substringAfterLast('.', missingDelimiterValue = "")
        val id = media.text("safe_media_hash") ?: media.long("media_id")?.toString() ?: postNum.toString()
        return MediaAttachment(
            id = id,
            originalFileName = fileName,
            extension = extension,
            type = MediaMapping.typeFromExtension(extension),
            sourceUrl = source,
            thumbnailUrl = thumb,
            width = media.long("media_w").pixels(),
            height = media.long("media_h").pixels(),
            thumbnailWidth = media.long("preview_w").pixels(),
            thumbnailHeight = media.long("preview_h").pixels(),
            sizeBytes = media.long("media_size") ?: 0L,
            isSpoiler = media.flag("spoiler"),
        )
    }

    private fun resolve(
        catalog: DeletedThreadArchiveCatalog,
        raw: String?,
    ): String? {
        val safe = MediaMapping.safeLocation(raw, catalog::allowsMediaHost) ?: return null
        return MediaMapping.resolveLocation(catalog.origin, safe)
    }

    private fun epochMillis(timestamp: Long): Long =
        if (timestamp > ALREADY_MILLIS) timestamp else timestamp * MILLIS_PER_SECOND

    private fun Long?.pixels(): Int = (this ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    private const val MILLIS_PER_SECOND = 1000L

    private const val ALREADY_MILLIS = 10_000_000_000L
}
