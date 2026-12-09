package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.Thread

/**
 * What an archive response means.
 *
 * HTTP 429 is rate limited, including when the body is also a FoolFuuka error object. An HTTP 200
 * whose body is that error object is not found. A page that asks for a challenge cookie is not
 * found as well: the cookie is never stored, and the reader is told no archive has the thread.
 */
internal object FoolFuukaResponses {
    fun interpret(
        catalog: DeletedThreadArchiveCatalog,
        board: String,
        status: Int,
        body: String,
        retryAfterSeconds: Long?,
    ): OrbinResult<Thread> =
        when {
            status == HTTP_TOO_MANY_REQUESTS -> OrbinResult.Failure(DataError.RateLimited(retryAfterSeconds))
            isArchiveChallenge(body) -> OrbinResult.Failure(DataError.NotFound())
            status == HTTP_OK -> FoolFuukaThreadParser.parse(catalog, board, body)
            status == HTTP_NOT_FOUND -> OrbinResult.Failure(DataError.NotFound())
            else -> OrbinResult.Failure(DataError.Server(status))
        }

    /** An HTML interstitial that will not proceed without a cookie. JSON threads are not this. */
    fun isArchiveChallenge(body: String): Boolean {
        val sample = body.take(CHALLENGE_SCAN_CHARS).lowercase()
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

    private const val CHALLENGE_SCAN_CHARS = 8 * 1024

    private const val HTTP_OK = 200

    private const val HTTP_NOT_FOUND = 404

    private const val HTTP_TOO_MANY_REQUESTS = 429
}
