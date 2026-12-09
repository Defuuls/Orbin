package com.orbin.data.deletedarchive

import com.orbin.network.ktor.readBoundedBytes
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.headers
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import kotlinx.io.IOException

/** One archive HTTP call. No cookies are carried in or out. */
fun interface ArchiveTransport {
    suspend fun get(url: String): ArchiveHttpResult
}

data class ArchiveHttpResult(
    val status: Int,
    val body: String,
    /** Raw `Retry-After` header: a number of seconds, or an HTTP date. */
    val retryAfter: String? = null,
    /** The body was larger than [MAX_ARCHIVE_THREAD_BYTES] and was not kept. */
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
 * [MAX_ARCHIVE_THREAD_BYTES] is discarded.
 */
class KtorArchiveTransport(
    private val client: HttpClient,
    private val userAgent: String = archiveUserAgent(),
) : ArchiveTransport {
    override suspend fun get(url: String): ArchiveHttpResult =
        client
            .prepareGet(url) {
                headers {
                    remove(HttpHeaders.Cookie)
                }
                header(HttpHeaders.UserAgent, userAgent)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.CacheControl, "no-store")
            }.execute { response -> response.toArchiveResult() }

    private suspend fun HttpResponse.toArchiveResult(): ArchiveHttpResult {
        val retryAfter = headers[HttpHeaders.RetryAfter]
        val cfMitigated = headers[CF_MITIGATED]
        val bytes =
            try {
                readBoundedBytes(MAX_ARCHIVE_THREAD_BYTES)
            } catch (_: IOException) {
                return ArchiveHttpResult(
                    status.value,
                    body = "",
                    retryAfter = retryAfter,
                    tooLarge = true,
                    cfMitigated = cfMitigated,
                )
            }
        return ArchiveHttpResult(
            status = status.value,
            body = bytes.decodeToString(),
            retryAfter = retryAfter,
            cfMitigated = cfMitigated,
        )
    }
}

/** A FoolFuuka thread is one JSON document, not a media file. Four mebibytes is past any real one. */
const val MAX_ARCHIVE_THREAD_BYTES: Int = 4 * 1024 * 1024

private const val CONNECT_TIMEOUT_MS = 15_000L

private const val READ_TIMEOUT_MS = 20_000L

private const val CF_MITIGATED = "cf-mitigated"

/** The fixed client name for archive requests. Not the reader-editable user agent. */
internal expect fun archiveUserAgent(): String
