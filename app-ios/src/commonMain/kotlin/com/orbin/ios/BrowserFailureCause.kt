package com.orbin.ios

import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.Bookmark
import com.orbin.core.model.CatalogThread
import com.orbin.core.model.HistoryEntry
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.domain.filter.ContentPolicy
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderException
import io.ktor.http.HttpStatusCode
import com.orbin.core.reader.safeExternalLink as sharedSafeExternalLink

/** Stable causes for reader state titles; the provider's detail remains in the failure message. */
enum class BrowserFailureCause { NETWORK, NOT_FOUND, SERVER, UNKNOWN }

sealed interface Load<out T> {
    data object Loading : Load<Nothing>

    data class Ready<T>(
        val value: T,
    ) : Load<T>

    data class Failed(
        val message: String,
        val cause: BrowserFailureCause = BrowserFailureCause.UNKNOWN,
        val contentBlocked: Boolean = false,
    ) : Load<Nothing>
}

data class SiteBoard(
    val provider: ProviderId,
    val siteName: String,
    val board: Board,
)

/** A thread in the merged feed, with the site it came from. */
data class FeedThread(
    val provider: ProviderId,
    val thread: CatalogThread,
)

/** A site the app reads: its provider id and the name it goes by. */
data class Site(
    val id: ProviderId,
    val name: String,
)

data class FollowedBoard(
    val provider: ProviderId,
    val board: BoardId,
)

/** A one-line reason for the error view. Provider failures already carry a readable message. */
internal fun Throwable.readable(): String = message?.takeIf { it.isNotBlank() } ?: (this::class.simpleName ?: "Error")

internal fun Throwable.browserFailureCause(): BrowserFailureCause =
    when (this) {
        is ProviderException.Network -> BrowserFailureCause.NETWORK
        is ProviderException.NotFound, is ProviderException.Blocked -> BrowserFailureCause.NOT_FOUND
        is ProviderException.Http ->
            if (code == HttpStatusCode.NotFound.value) BrowserFailureCause.NOT_FOUND else BrowserFailureCause.SERVER
        is ProviderException.RateLimited -> BrowserFailureCause.SERVER
        else -> BrowserFailureCause.UNKNOWN
    }

// Filtering before adapting keeps both providers consistent with the Android directory.
internal suspend fun ImageBoardProvider.siteBoards(): List<SiteBoard> =
    ContentPolicy
        .visibleBoards(
            getBoards().ifEmpty {
                error("no boards returned")
            },
        ).map { SiteBoard(metadata.id, metadata.displayName, it) }

private val Thread.displayTitle: String get() = subject?.takeIf { it.isNotBlank() } ?: "/${key.board.value}/"

/** What a thread's bookmark stores, the same fields Android's thread screen writes. */
internal fun Thread.toBookmark(nowMillis: Long): Bookmark =
    Bookmark(
        key = key,
        title = displayTitle,
        thumbnailUrl = originalPost.attachments.firstOrNull()?.thumbnailUrl,
        createdAtMillis = nowMillis,
        isWatched = true,
        lastSeenReplyCount = stats.replyCount,
        latestReplyCount = stats.replyCount,
    )

/** The reading-history entry for opening a thread, as Android records it. */
internal fun Thread.toHistoryEntry(nowMillis: Long): HistoryEntry =
    HistoryEntry(
        key = key,
        title = displayTitle,
        thumbnailUrl = originalPost.attachments.firstOrNull()?.thumbnailUrl,
        lastVisitedMillis = nowMillis,
        lastReadPostId = originalPost.id,
    )

/** The shared HTTPS-only rule is used by both platform readers. */
internal fun safeExternalLink(url: String): String? = sharedSafeExternalLink(url)
