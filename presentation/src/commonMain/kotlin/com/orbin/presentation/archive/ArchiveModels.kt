package com.orbin.presentation.archive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchivedThread

/** Asks one deleted-thread archive. The call is the only time a connection may open. */
fun interface ArchiveLookup {
    suspend fun lookup(
        board: String,
        number: Long,
    ): OrbinResult<ArchivedThread>
}

/** What the host passes so a deleted thread can offer an archived copy. */
class ArchiveAccess(
    val hostName: String,
    val lookup: ArchiveLookup,
)

/** A deleted thread the reader can ask an archive about. No exception text. */
data class ArchiveOffer(
    val board: String,
    val number: Long,
    val hostName: String,
)

/** One failure the archive screen can show. The sentences live in the UI resources. */
enum class ArchiveErrorKind {
    Offline,
    Timeout,
    NotFound,
    RateLimited,
    Server,
    Parse,
    Unknown,
}

/** A failure with the numbers a sentence may need. Exception text is not copied. */
data class ArchiveFailure(
    val kind: ArchiveErrorKind,
    val statusCode: Int? = null,
    val retryAfterSeconds: Long? = null,
)

/** What the archive screen is showing. */
sealed interface ArchiveState {
    data class Offer(
        val board: String,
        val number: Long,
        val hostName: String,
    ) : ArchiveState

    data object Loading : ArchiveState

    data class Copy(
        val host: String,
        val board: String,
        val number: Long,
        val title: String,
        val posts: List<ArchivePost>,
    ) : ArchiveState

    data class Failed(
        val failure: ArchiveFailure,
    ) : ArchiveState
}

/** One post in an archived copy, already plain text. */
data class ArchivePost(
    val id: Long,
    val author: String,
    val body: String,
)

sealed interface ArchiveIntent {
    data object LookUp : ArchiveIntent

    data object Retry : ArchiveIntent
}

/**
 * Maps every [DataError] onto an [ArchiveFailure]. The message and the cause are not copied, so
 * exception text cannot reach the screen.
 */
fun DataError.toArchiveFailure(): ArchiveFailure =
    when (this) {
        is DataError.Offline -> ArchiveFailure(ArchiveErrorKind.Offline)
        is DataError.Timeout -> ArchiveFailure(ArchiveErrorKind.Timeout)
        is DataError.NotFound -> ArchiveFailure(ArchiveErrorKind.NotFound)
        is DataError.RateLimited ->
            ArchiveFailure(ArchiveErrorKind.RateLimited, retryAfterSeconds = retryAfterSeconds)
        is DataError.Server -> ArchiveFailure(ArchiveErrorKind.Server, statusCode = code)
        is DataError.Parse -> ArchiveFailure(ArchiveErrorKind.Parse)
        is DataError.Unknown -> ArchiveFailure(ArchiveErrorKind.Unknown)
    }
