package com.orbin.provider.common

import com.orbin.provider.api.ProviderException
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpHeaders
import io.ktor.http.fromHttpToGmtDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.time.Clock

/**
 * Runs [block] on [dispatcher] and reports every transport failure as a [ProviderException], so
 * callers of a provider never see Ktor, kotlinx-io or serialization types.
 *
 * - 404 is [ProviderException.NotFound]; 429 is [ProviderException.RateLimited] with `Retry-After`
 *   read as seconds or as an HTTP date; any other error status is [ProviderException.Http].
 * - An I/O failure is [ProviderException.Network]; a body that does not decode is [ProviderException.Parse].
 * - A [ProviderException] thrown by [block] passes through unchanged. Anything else, including
 *   cancellation and a rejected request argument, is not caught.
 */
suspend fun <T> providerCall(
    dispatcher: CoroutineDispatcher,
    block: suspend () -> T,
): T =
    withContext(dispatcher) {
        try {
            block()
        } catch (e: ProviderException) {
            throw e
        } catch (e: ResponseException) {
            throw e.toProviderException()
        } catch (e: IOException) {
            throw ProviderException.Network("Network error: ${e.message}", e)
        } catch (e: SerializationException) {
            throw ProviderException.Parse("Failed to parse response", e)
        }
    }

internal fun ResponseException.toProviderException(): ProviderException {
    val status = response.status
    return when (status.value) {
        HTTP_NOT_FOUND -> ProviderException.NotFound("Resource not found", this)
        HTTP_TOO_MANY_REQUESTS ->
            ProviderException.RateLimited(
                retryAfterSeconds(response.headers[HttpHeaders.RetryAfter]),
            )
        else -> ProviderException.Http(status.value, status.description, this)
    }
}

/**
 * Seconds to wait from a `Retry-After` value, which is either a number of seconds or an HTTP date.
 * A date in the past is zero; anything unreadable is null.
 */
fun retryAfterSeconds(
    header: String?,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
): Long? {
    val value = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    value.toLongOrNull()?.let { return it.coerceAtLeast(0) }
    return runCatching { ((value.fromHttpToGmtDate().timestamp - nowMillis) / MILLIS_PER_SECOND).coerceAtLeast(0) }
        .getOrNull()
}

private const val HTTP_NOT_FOUND = 404
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val MILLIS_PER_SECOND = 1_000L
