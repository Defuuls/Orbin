package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Thread
import com.orbin.domain.archive.ArchiveChallenge

/**
 * What an archive response means.
 *
 * HTTP 429 is rate limited, including when the body is also a FoolFuuka error object. An HTTP 200
 * whose body is that error object is not found. A page that needs a challenge cookie, including
 * one marked with `cf-mitigated`, is not found with [ArchiveChallenge] as the cause: the cookie
 * is never stored, and that failure is not offered as another archive lookup.
 */
internal object FoolFuukaResponses {
    fun interpret(
        catalog: DeletedThreadArchiveCatalog,
        board: String,
        status: Int,
        body: String,
        retryAfterSeconds: Long?,
        cfMitigated: String?,
    ): OrbinResult<Thread> =
        when {
            status == HTTP_TOO_MANY_REQUESTS -> OrbinResult.Failure(DataError.RateLimited(retryAfterSeconds))
            isArchiveChallenge(body, cfMitigated) ->
                OrbinResult.Failure(DataError.NotFound(cause = ArchiveChallenge()))
            status == HTTP_UNAVAILABLE -> OrbinResult.Failure(DataError.RateLimited(retryAfterSeconds))
            status == HTTP_OK -> FoolFuukaThreadParser.parse(catalog, board, body)
            status == HTTP_NOT_FOUND -> OrbinResult.Failure(DataError.NotFound())
            else -> OrbinResult.Failure(DataError.Server(status))
        }

    /**
     * True when the archive will not proceed without a clearance cookie. A `cf-mitigated` header
     * is enough on its own. Otherwise the body has to be an HTML interstitial, not a JSON thread.
     */
    fun isArchiveChallenge(
        body: String,
        cfMitigated: String?,
    ): Boolean {
        if (!cfMitigated.isNullOrBlank()) return true
        val sample = body.take(ARCHIVE_CHALLENGE_SCAN_CHARS).lowercase()
        val html = "<html" in sample || "<!doctype html" in sample
        return html && CHALLENGE_MARKERS.any { it in sample }
    }

    private val CHALLENGE_MARKERS =
        listOf(
            "just a moment",
            "enable javascript and cookies",
            "challenge-error-text",
            "cf-chl",
            "performing security verification",
        )

    internal const val ARCHIVE_CHALLENGE_SCAN_CHARS = 8 * 1024

    internal const val HTTP_OK = 200

    internal const val HTTP_FORBIDDEN = 403

    internal const val HTTP_NOT_FOUND = 404

    internal const val HTTP_TOO_MANY_REQUESTS = 429

    internal const val HTTP_UNAVAILABLE = 503
}
