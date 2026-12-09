package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchivedThread
import com.orbin.domain.archive.DeletedThreadArchiveRegistry
import com.orbin.domain.archive.DeletedThreadArchiveSource
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * One FoolFuuka archive. [thread] is the only method that contacts it, and it does not do so while
 * [enabled] is false, the board is outside the committed list, a previous rate limit is still in
 * force, or a non-challenge 403 has already stopped this archive for the session.
 */
internal class FoolFuukaArchiveSource(
    private val catalog: DeletedThreadArchiveCatalog,
    private val transport: ArchiveTransport,
    override val enabled: Boolean = false,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : DeletedThreadArchiveSource {
    override val id: String = catalog.id

    override val displayName: String = catalog.name

    override val host: String = catalog.host

    override val boards: Set<String> = catalog.boards

    private val gate = Mutex()

    private var retryAtMillis: Long = 0L

    private var stoppedForSession: Boolean = false

    override suspend fun thread(
        board: String,
        number: Long,
    ): OrbinResult<ArchivedThread> {
        if (!enabled) return OrbinResult.Failure(DataError.Disabled())
        if (!canRequest(board, number)) return OrbinResult.Failure(DataError.NotFound())
        return gate.withLock { load(board, number) }
    }

    private suspend fun load(
        board: String,
        number: Long,
    ): OrbinResult<ArchivedThread> {
        coolingOrStopped()?.let { return it }
        return when (val fetched = fetch(threadUrl(board, number))) {
            is OrbinResult.Failure -> fetched
            is OrbinResult.Success -> read(board, fetched.data)
        }
    }

    private fun canRequest(
        board: String,
        number: Long,
    ): Boolean = number > 0L && ARCHIVE_BOARD.matches(board) && board in boards

    private fun coolingOrStopped(): OrbinResult<ArchivedThread>? {
        if (stoppedForSession) return OrbinResult.Failure(DataError.Server(FoolFuukaResponses.HTTP_FORBIDDEN))
        val nowMillis = now()
        if (nowMillis >= retryAtMillis) return null
        val waitMillis = retryAtMillis - nowMillis
        val seconds = (waitMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
        return OrbinResult.Failure(DataError.RateLimited(seconds))
    }

    private fun threadUrl(
        board: String,
        number: Long,
    ): String = "https://$host/_/api/chan/thread/?board=$board&num=$number"

    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetch(url: String): OrbinResult<ArchiveHttpResult> =
        try {
            transport.get(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            OrbinResult.Failure(e.toTransportError())
        }

    private fun read(
        board: String,
        response: ArchiveHttpResult,
    ): OrbinResult<ArchivedThread> {
        val challenge = FoolFuukaResponses.isArchiveChallenge(response.body, response.cfMitigated)
        val rateLimited = response.status == FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS
        if (response.tooLarge && !challenge && !rateLimited) return OrbinResult.Failure(DataError.Parse())
        val retryAfterSeconds = rememberBackoff(response, challenge)
        if (response.status == FoolFuukaResponses.HTTP_FORBIDDEN && !challenge) stoppedForSession = true
        val parsed =
            FoolFuukaResponses.interpret(
                catalog,
                board,
                response.status,
                response.body,
                retryAfterSeconds,
                response.cfMitigated,
            )
        return wrap(parsed)
    }

    private fun rememberBackoff(
        response: ArchiveHttpResult,
        challenge: Boolean,
    ): Long? {
        val rateLimited = response.status == FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS
        val unavailable = response.status == FoolFuukaResponses.HTTP_UNAVAILABLE
        if (!rateLimited && !challenge && !unavailable) return null
        val captured = now()
        retryAtMillis = retryDeadlineMillis(response.retryAfter, captured)
        val wait = (retryAtMillis - captured).coerceAtLeast(0L)
        return (wait + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
    }

    private fun wrap(parsed: OrbinResult<com.orbin.core.model.Thread>): OrbinResult<ArchivedThread> =
        when (parsed) {
            is OrbinResult.Success -> OrbinResult.Success(ArchivedThread(host, parsed.data))
            is OrbinResult.Failure -> parsed
        }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}

private fun Throwable.toTransportError(): DataError {
    if (this is CancellationException) throw this
    return when (this) {
        is HttpRequestTimeoutException,
        is ConnectTimeoutException,
        is SocketTimeoutException,
        -> DataError.Timeout(this)
        else -> DataError.Offline(this)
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
    ): OrbinResult<ArchivedThread> {
        val sources = registry.enabledCovering(board)
        if (sources.isEmpty()) return OrbinResult.Failure(DataError.Disabled())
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
