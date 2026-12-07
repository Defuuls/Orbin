package com.orbin.ui.spike

import androidx.compose.runtime.Immutable
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.MediaAttachment
import com.orbin.core.model.Post
import com.orbin.core.model.ThreadId
import com.orbin.core.model.isPermanentlyFiltered
import com.orbin.provider.api.ImageBoardProvider
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** One file, sized so a box can be laid out before its image arrives. */
@Immutable
data class SpikeMedia(
    val id: String,
    val thumbnailUrl: String,
    val url: String,
    val isVideo: Boolean,
    val width: Int,
    val height: Int,
    val isSpoiler: Boolean,
) {
    /** Width over height, falling back to square when the site did not say. */
    val aspectRatio: Float get() = if (width > 0 && height > 0) width.toFloat() / height else 1f

    /** [aspectRatio] kept to a box a list can show: very tall or wide files are cropped to it. */
    val listRatio: Float get() = aspectRatio.coerceIn(MIN_LIST_RATIO, MAX_LIST_RATIO)

    private companion object {
        const val MIN_LIST_RATIO = 0.6f
        const val MAX_LIST_RATIO = 1.9f
    }
}

@Immutable
data class SpikeThread(
    val id: Long,
    val title: String,
    val excerpt: String,
    val replies: Int,
    val files: Int,
    val media: SpikeMedia?,
)

@Immutable
data class SpikePost(
    val id: Long,
    val name: String,
    val text: String,
    val media: SpikeMedia?,
    val isOriginal: Boolean,
)

/** Where the spike reads from: one board of one site, or bundled fixtures. */
interface SpikeSource {
    val label: String

    suspend fun catalog(): ImmutableList<SpikeThread>

    suspend fun posts(threadId: Long): ImmutableList<SpikePost>
}

/**
 * A live board through the app's own provider, so requests keep the app's client, encrypted DNS
 * and identification. The child-abuse filter applies here as everywhere else.
 */
class ProviderSpikeSource(
    private val provider: ImageBoardProvider,
    private val board: BoardId,
) : SpikeSource {
    override val label: String = "${provider.metadata.displayName} /${board.value}/"

    override suspend fun catalog(): ImmutableList<SpikeThread> =
        provider
            .getCatalog(CatalogRequest(provider.metadata.id, board))
            .filterNot { it.isPermanentlyFiltered() }
            .map { thread ->
                val op = thread.originalPost
                SpikeThread(
                    id = thread.key.thread.value,
                    title = op.subject?.takeIf { it.isNotBlank() } ?: op.comment.plainText().take(TITLE_CHARS),
                    excerpt = op.comment.plainText().take(EXCERPT_CHARS),
                    replies = thread.stats.replyCount,
                    files = thread.stats.imageCount + op.attachments.size,
                    media = op.attachments.firstOrNull()?.toSpike(),
                )
            }.toImmutableList()

    override suspend fun posts(threadId: Long): ImmutableList<SpikePost> =
        provider
            .getThread(board, ThreadId(threadId))
            .allPosts
            .filterNot { it.isPermanentlyFiltered() }
            .map { it.toSpike() }
            .toImmutableList()

    private companion object {
        const val TITLE_CHARS = 80
        const val EXCERPT_CHARS = 240
    }
}

internal fun MediaAttachment.toSpike(): SpikeMedia =
    SpikeMedia(
        id = id,
        thumbnailUrl = thumbnailUrl,
        url = sourceUrl,
        isVideo = isPlayable,
        width = width,
        height = height,
        isSpoiler = isSpoiler,
    )

internal fun Post.toSpike(): SpikePost =
    SpikePost(
        id = id.value,
        name = poster.name ?: "Anonymous",
        text = listOfNotNull(subject?.takeIf { it.isNotBlank() }, comment.plainText()).joinToString("\n"),
        media = attachments.firstOrNull()?.toSpike(),
        isOriginal = isOriginalPost,
    )

/**
 * Deterministic fixtures for tests and screenshots: varied aspect ratios, spoilers, videos, long
 * titles and text-only threads. URLs point nowhere, so images fall back to their placeholder.
 */
class FixtureSpikeSource(
    private val threadCount: Int = 40,
    private val postsPerThread: Int = 30,
) : SpikeSource {
    override val label: String = "Fixtures"

    override suspend fun catalog(): ImmutableList<SpikeThread> =
        (1..threadCount)
            .map { i ->
                SpikeThread(
                    id = i.toLong(),
                    title = if (i % 7 == 0) LONG_TITLE else "Fixture thread $i",
                    excerpt = "A fixture post for measuring the layout, number $i.",
                    replies = i * 3,
                    files = if (i % 5 == 0) 0 else i % 6 + 1,
                    media = if (i % 5 == 0) null else fixtureMedia(i),
                )
            }.toImmutableList()

    override suspend fun posts(threadId: Long): ImmutableList<SpikePost> =
        (0 until postsPerThread)
            .map { i ->
                val n = (threadId * 1000 + i).toInt()
                SpikePost(
                    id = n.toLong(),
                    name = "Anonymous",
                    text = if (i == 0) "Opening post of thread $threadId" else replyText(i),
                    media = if (i % 3 == 0) fixtureMedia(n) else null,
                    isOriginal = i == 0,
                )
            }.toImmutableList()

    private fun replyText(i: Int) = "Reply $i. " + "Text ".repeat(i % TEXT_LENGTHS + 1)

    private fun fixtureMedia(i: Int): SpikeMedia {
        val (w, h) = SIZES[i % SIZES.size]
        return SpikeMedia(
            id = "fixture-$i",
            thumbnailUrl = "https://fixture.invalid/$i/thumb.jpg",
            url = "https://fixture.invalid/$i/file." + if (i % 4 == 0) "mp4" else "jpg",
            isVideo = i % 4 == 0,
            width = w,
            height = h,
            isSpoiler = i % 11 == 0,
        )
    }

    private companion object {
        const val TEXT_LENGTHS = 9
        val SIZES = listOf(1920 to 1080, 1080 to 1920, 800 to 800, 3000 to 600, 600 to 3000, 0 to 0)
        const val LONG_TITLE =
            "A very long fixture title that wraps onto several lines so the card has to handle " +
                "text that is much longer than any sensible subject line would ever be"
    }
}

/** The site and board the spike reads live: a video board, so every swipe has a video to time. */
internal const val SPIKE_LIVE_PROVIDER = "fourchan"
internal val SpikeLiveBoard = BoardId("wsg")

/** The live board from the app's providers, or null (fixtures) when that site is not registered. */
fun spikeLiveSource(providers: List<ImageBoardProvider>): SpikeSource? =
    providers.firstOrNull { it.metadata.id.value == SPIKE_LIVE_PROVIDER }?.let {
        ProviderSpikeSource(
            it,
            SpikeLiveBoard,
        )
    }
