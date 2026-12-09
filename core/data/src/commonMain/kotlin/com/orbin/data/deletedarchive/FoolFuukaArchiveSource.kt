package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Thread
import com.orbin.domain.archive.DeletedThreadArchiveRegistry
import com.orbin.domain.archive.DeletedThreadArchiveSource
import kotlinx.coroutines.CancellationException

/**
 * One FoolFuuka archive. [thread] is the only method that contacts it, and it does not do so while
 * [enabled] is false or the board is outside the committed list. Nothing here runs at construction.
 */
internal class FoolFuukaArchiveSource(
    private val catalog: DeletedThreadArchiveCatalog,
    private val transport: ArchiveTransport,
    override val enabled: Boolean = false,
) : DeletedThreadArchiveSource {
    override val id: String = catalog.id

    override val displayName: String = catalog.name

    override val host: String = catalog.host

    override val boards: Set<String> = catalog.boards

    override suspend fun thread(
        board: String,
        number: Long,
    ): OrbinResult<Thread> {
        if (!canRequest(board, number)) return OrbinResult.Failure(DataError.NotFound())
        return when (val fetched = fetch(threadUrl(board, number))) {
            is OrbinResult.Failure -> fetched
            is OrbinResult.Success -> read(board, fetched.data)
        }
    }

    private fun canRequest(
        board: String,
        number: Long,
    ): Boolean = enabled && number > 0L && ARCHIVE_BOARD.matches(board) && board in boards

    private fun threadUrl(
        board: String,
        number: Long,
    ): String = "https://$host/_/api/chan/thread/?board=$board&num=$number"

    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetch(url: String): OrbinResult<ArchiveHttpResult> =
        try {
            OrbinResult.Success(transport.get(url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            OrbinResult.Failure(DataError.Offline(e))
        }

    private fun read(
        board: String,
        response: ArchiveHttpResult,
    ): OrbinResult<Thread> =
        if (response.tooLarge) {
            OrbinResult.Failure(DataError.Parse())
        } else {
            FoolFuukaResponses.interpret(
                catalog,
                board,
                response.status,
                response.body,
                response.retryAfterSeconds,
            )
        }
}

/**
 * Asks each enabled archive that publishes the board, and nobody when none are on.
 *
 * A rate limit stops the walk so a second archive is not contacted in the same tap. Not-found
 * moves on to the next enabled archive. Construction and [DeletedThreadArchiveRegistry.all] do
 * not call this.
 */
class DeletedThreadArchiveLookup(
    private val registry: DeletedThreadArchiveRegistry,
) {
    suspend fun lookup(
        board: String,
        number: Long,
    ): OrbinResult<Thread> {
        val sources = registry.enabledCovering(board)
        if (sources.isEmpty()) return OrbinResult.Failure(DataError.NotFound())
        var last: DataError = DataError.NotFound()
        for (source in sources) {
            when (val result = source.thread(board, number)) {
                is OrbinResult.Success -> return result
                is OrbinResult.Failure -> {
                    if (result.error is DataError.RateLimited) return result
                    last = result.error
                }
            }
        }
        return OrbinResult.Failure(last)
    }
}
