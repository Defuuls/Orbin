package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray

/** One archive HTTP call. No cookies are carried in or out. A failure is a [DataError], not a throw. */
fun interface ArchiveTransport {
    suspend fun get(url: String): OrbinResult<ArchiveHttpResult>
}

/** Wraps a finished HTTP result. Callers that throw still throw. */
internal fun replying(body: suspend () -> ArchiveHttpResult): ArchiveTransport =
    ArchiveTransport { OrbinResult.Success(body()) }

/**
 * The transport used while every shipped archive is off.
 * It returns [DataError.Disabled] and does not open a connection.
 */
fun disabledArchiveTransport(): ArchiveTransport = ArchiveTransport { OrbinResult.Failure(DataError.Disabled()) }

data class ArchiveHttpResult(
    val status: Int,
    val body: String,
    /** Raw `Retry-After` header: a number of seconds, or an HTTP date. */
    val retryAfter: String? = null,
    /**
     * The body was larger than [MAX_ARCHIVE_THREAD_BYTES]. [body] is then only the bounded prefix
     * already read, long enough to recognize a challenge page and no further.
     */
    val tooLarge: Boolean = false,
    /** Cloudflare's `cf-mitigated` header, when the response is a challenge instead of JSON. */
    val cfMitigated: String? = null,
)

/**
 * A client for archive requests. It does not install a cookie store. The [engine] must not have
 * one either: on Android the shared client's cookie jar is left off the archive client.
 */
fun archiveHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = READ_TIMEOUT_MS
            socketTimeoutMillis = READ_TIMEOUT_MS
        }
    }

/**
 * GET with the app's user agent, no `Cookie` header, and no use of `Set-Cookie`. A body over
 * [MAX_ARCHIVE_THREAD_BYTES] is not kept past the challenge-page prefix already read.
 */
class KtorArchiveTransport(
    private val client: HttpClient,
    private val userAgent: String = archiveUserAgent(),
) : ArchiveTransport {
    override suspend fun get(url: String): OrbinResult<ArchiveHttpResult> =
        OrbinResult.Success(
            client
                .prepareGet(url) {
                    headers {
                        remove(HttpHeaders.Cookie)
                    }
                    header(HttpHeaders.UserAgent, userAgent)
                    header(HttpHeaders.Accept, "application/json")
                    header(HttpHeaders.CacheControl, "no-store")
                }.execute { response -> response.toArchiveResult() },
        )

    @Suppress("TooGenericExceptionCaught")
    private suspend fun HttpResponse.toArchiveResult(): ArchiveHttpResult {
        val retryAfter = headers[HttpHeaders.RetryAfter]
        val cfMitigated = headers[CF_MITIGATED]
        val channel = bodyAsChannel()
        val bytes =
            try {
                readArchiveBytes(channel)
            } catch (e: CancellationException) {
                channel.cancel(e)
                throw e
            } catch (e: Exception) {
                channel.cancel(null)
                throw ArchiveBodyInterrupted(e)
            }
        val tooLarge = bytes.size > MAX_ARCHIVE_THREAD_BYTES
        if (tooLarge) channel.cancel(null)
        val kept =
            if (tooLarge) {
                bytes.copyOf(minOf(bytes.size, FoolFuukaResponses.ARCHIVE_CHALLENGE_SCAN_CHARS))
            } else {
                bytes
            }
        return ArchiveHttpResult(
            status = status.value,
            body = kept.decodeToString(),
            retryAfter = retryAfter,
            tooLarge = tooLarge,
            cfMitigated = cfMitigated,
        )
    }
}

/**
 * Reads the body, or throws when the stream fails after the headers.
 * A partial buffer is not returned: the caller must not parse or store it.
 */
private suspend fun readArchiveBytes(channel: ByteReadChannel): ByteArray {
    val bytes = channel.readBuffer((MAX_ARCHIVE_THREAD_BYTES + 1).toLong()).readByteArray()
    val cause = channel.closedCause
    if (cause is CancellationException) throw cause
    if (cause != null) throw bodyFailure(cause)
    return bytes
}

private fun bodyFailure(cause: Throwable): Exception =
    if (cause is ArchiveBodyInterrupted) cause else ArchiveBodyInterrupted(cause)

/** The body ended after the headers, before a complete document was read. */
internal class ArchiveBodyInterrupted(
    cause: Throwable,
) : Exception("The archive response stopped.", cause)

/** A FoolFuuka thread is one JSON document, not a media file. Four mebibytes is past any real one. */
const val MAX_ARCHIVE_THREAD_BYTES: Int = 4 * 1024 * 1024

private const val CONNECT_TIMEOUT_MS = 15_000L

private const val READ_TIMEOUT_MS = 20_000L

private const val CF_MITIGATED = "cf-mitigated"

/** The fixed client name for archive requests. Not the reader-editable user agent. */
internal expect fun archiveUserAgent(): String
