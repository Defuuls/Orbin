package com.orbin.provider.testing

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogRequest
import com.orbin.core.model.ThreadId
import com.orbin.provider.api.ImageBoardProvider
import com.orbin.provider.api.ProviderContract
import com.orbin.provider.api.ProviderException
import com.orbin.provider.api.UriParts
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.toHttpDate
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.io.Source
import org.junit.Test
import java.io.IOException

/**
 * What every engine must do, written once. An engine's test extends this, says how to build its
 * provider over a fake server, and supplies a small working site ([EngineFixture]); the suite then
 * checks decoding against the provider contract and every failure mapping.
 */
abstract class ProviderConformanceSuite {
    /** The engine's provider talking to [client], whose engine is a fake server. */
    protected abstract fun provider(client: HttpClient): ImageBoardProvider

    /** A tiny working site for the engine. */
    protected abstract val fixture: EngineFixture

    /**
     * Hosts the engine may send requests to. Defaults to the site's own host; an engine whose API
     * lives elsewhere (4chan's `a.4cdn.org`) adds it.
     */
    protected open fun requestHosts(provider: ImageBoardProvider): Set<String> =
        setOfNotNull(UriParts.parse(provider.metadata.baseUrl)?.host)

    /** The largest body the engine reads; one byte more must be refused. */
    protected open val maxBodyBytes: Int = DEFAULT_MAX_BODY_BYTES

    private val requested = mutableListOf<String>()

    private fun serving(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ImageBoardProvider =
        provider(
            HttpClient(
                MockEngine { request ->
                    requested += request.url.toString()
                    handler(request)
                },
            ),
        )

    private fun site(): ImageBoardProvider =
        serving { request ->
            val body = fixture.responses[request.url.encodedPathAndQuery()]
            if (body == null) respond("", HttpStatusCode.NotFound) else json(body)
        }

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    /** Every operation the suite drives, so each failure case is checked for all of them. */
    private val operations: List<Pair<String, suspend ImageBoardProvider.() -> Unit>> =
        listOf(
            "boards" to { getBoards() },
            "catalog" to { getCatalog(CatalogRequest(metadata.id, BoardId(fixture.board))) },
            "thread" to { getThread(BoardId(fixture.board), ThreadId(fixture.thread)) },
        )

    private suspend fun failures(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Map<String, Throwable?> {
        val provider = serving(handler)
        return operations.associate { (name, call) -> name to runCatching { provider.call() }.exceptionOrNull() }
    }

    @Test
    fun `metadata names an https site and an id`() {
        val metadata = site().metadata
        assertThat(metadata.id.value).isNotEmpty()
        assertThat(metadata.displayName).isNotEmpty()
        assertThat(UriParts.parse(metadata.baseUrl)?.scheme).isEqualTo("https")
    }

    @Test
    fun `a working site decodes into valid boards catalog and thread`() =
        runTest {
            val provider = site()
            val boards = provider.getBoards()
            ProviderContract.requireValidBoards(boards)
            assertThat(boards.map { it.id.value }).contains(fixture.board)

            val catalog = provider.getCatalog(CatalogRequest(provider.metadata.id, BoardId(fixture.board)))
            ProviderContract.requireValidCatalog(catalog)
            assertThat(catalog.map { it.key.thread.value }).contains(fixture.thread)

            val thread = provider.getThread(BoardId(fixture.board), ThreadId(fixture.thread))
            ProviderContract.requireValidThread(thread)
            assertThat(thread.key.thread.value).isEqualTo(fixture.thread)

            val media = (catalog.flatMap { it.originalPost.attachments } + thread.allPosts.flatMap { it.attachments })
            assertThat(media).isNotEmpty()
            for (file in media) {
                assertThat(provider.metadata.isOwnMediaUrl(file.sourceUrl)).isTrue()
                assertThat(provider.metadata.isOwnMediaUrl(file.thumbnailUrl)).isTrue()
            }
        }

    @Test
    fun `requests stay on the site's own hosts`() =
        runTest {
            val provider = site()
            operations.forEach { (_, call) -> provider.call() }
            assertThat(requested).isNotEmpty()
            val allowed = requestHosts(provider)
            for (url in requested) {
                assertWithMessage(url).that(UriParts.parse(url)?.scheme).isEqualTo("https")
                assertWithMessage(url).that(UriParts.parse(url)?.host).isIn(allowed)
            }
        }

    @Test
    fun `a 404 is NotFound`() =
        runTest {
            failures { respond("", HttpStatusCode.NotFound) }.forEach { (operation, error) ->
                assertWithMessage(operation).that(error).isInstanceOf(ProviderException.NotFound::class.java)
            }
        }

    @Test
    fun `a 429 is RateLimited with Retry-After in seconds or as a date`() =
        runTest {
            failures { respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "120")) }
                .forEach { (operation, error) ->
                    assertWithMessage(
                        operation,
                    ).that((error as ProviderException.RateLimited).retryAfterSeconds).isEqualTo(120L)
                }
            val retryAt = GMTDate(System.currentTimeMillis() + 120_000).toHttpDate()
            failures { respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, retryAt)) }
                .forEach { (operation, error) ->
                    assertWithMessage(operation).that((error as ProviderException.RateLimited).retryAfterSeconds).isIn(
                        100L..120L,
                    )
                }
        }

    @Test
    fun `other error statuses are Http with the code`() =
        runTest {
            failures { respond("", HttpStatusCode.InternalServerError) }.forEach { (operation, error) ->
                assertWithMessage(operation).that((error as ProviderException.Http).code).isEqualTo(500)
            }
        }

    @Test
    fun `a body that does not decode is Parse`() =
        runTest {
            failures { json("not json") }.forEach { (operation, error) ->
                assertWithMessage(operation).that(error).isInstanceOf(ProviderException.Parse::class.java)
            }
        }

    @Test
    fun `a transport failure is Network`() =
        runTest {
            failures { throw IOException("connection reset") }.forEach { (operation, error) ->
                assertWithMessage(operation).that(error).isInstanceOf(ProviderException.Network::class.java)
            }
        }

    @Test
    fun `an oversized body is refused without waiting for the rest`() =
        runTest {
            failures {
                val prefix = ByteReadChannel(ByteArray(maxBodyBytes + 1) { ' '.code.toByte() })
                val body =
                    object : ByteReadChannel by prefix {
                        override val isClosedForRead: Boolean = false

                        override suspend fun awaitContent(min: Int): Boolean {
                            if (prefix.awaitContent(min)) return true
                            // The server keeps the connection open after the oversized prefix.
                            awaitCancellation()
                        }
                    }
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }.forEach { (operation, error) ->
                assertWithMessage(operation).that(error).isInstanceOf(ProviderException.Parse::class.java)
            }
        }

    @OptIn(InternalAPI::class)
    @Test
    fun `error statuses are classified without reading their bodies`() =
        runTest {
            failures {
                val body =
                    object : ByteReadChannel by ByteReadChannel.Empty {
                        override val isClosedForRead: Boolean = false

                        override val readBuffer: Source
                            get() = error("Error response body must not be buffered")

                        override suspend fun awaitContent(min: Int): Boolean =
                            error("Error response body must not be read")
                    }
                respond(body, HttpStatusCode.NotFound)
            }.forEach { (operation, error) ->
                assertWithMessage(operation).that(error).isInstanceOf(ProviderException.NotFound::class.java)
            }
        }

    @Test
    fun `board codes that could change the request path are rejected before any request`() =
        runTest {
            val provider = site()
            for (bad in listOf("", "../etc", "a/b", "g?x=1", "a b")) {
                val catalog = runCatching { provider.getCatalog(CatalogRequest(provider.metadata.id, BoardId(bad))) }
                val thread = runCatching { provider.getThread(BoardId(bad), ThreadId(fixture.thread)) }
                assertWithMessage(
                    "catalog $bad",
                ).that(catalog.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
                assertWithMessage(
                    "thread $bad",
                ).that(thread.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
            }
            assertThat(requested).isEmpty()
        }

    private companion object {
        const val DEFAULT_MAX_BODY_BYTES = 16 * 1024 * 1024
    }
}

/**
 * A tiny working site: [responses] maps a request's path and query (e.g. `/g/catalog.json`) to the
 * JSON body served for it. The catalog and thread must include at least one file each.
 */
data class EngineFixture(
    val board: String,
    val thread: Long,
    val responses: Map<String, String>,
)

private fun io.ktor.http.Url.encodedPathAndQuery(): String =
    if (encodedQuery.isEmpty()) encodedPath else "$encodedPath?$encodedQuery"
