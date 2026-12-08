package com.orbin.provider.common

import com.google.common.truth.Truth.assertThat
import com.orbin.provider.api.ProviderException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.toHttpDate
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.io.IOException

class ProviderCallsTest {
    private val now = 1_700_000_000_000L

    private suspend fun failureOf(block: suspend () -> Unit): Throwable? =
        runCatching { providerCall(Dispatchers.Unconfined, block) }.exceptionOrNull()

    private fun client(
        status: HttpStatusCode,
        body: String = "",
        retryAfter: String? = null,
    ) = HttpClient(
        MockEngine {
            respond(body, status, retryAfter?.let { headersOf(HttpHeaders.RetryAfter, it) } ?: headersOf())
        },
    )

    private suspend fun HttpClient.numbers(maxBytes: Int = MAX_JSON_BYTES): List<Int> =
        getBoundedJson(
            Json,
            ListSerializer(Int.serializer()),
            "https://site.example/",
            listOf("a", "b.json"),
            maxBytes = maxBytes,
        )

    @Test
    fun `retry after reads seconds and HTTP dates`() {
        assertThat(retryAfterSeconds("120", now)).isEqualTo(120L)
        assertThat(retryAfterSeconds(" 5 ", now)).isEqualTo(5L)
        assertThat(retryAfterSeconds(GMTDate(now + 90_000).toHttpDate(), now)).isEqualTo(90L)
    }

    @Test
    fun `retry after never goes below zero and ignores what it cannot read`() {
        assertThat(retryAfterSeconds("-5", now)).isEqualTo(0L)
        assertThat(retryAfterSeconds(GMTDate(now - 60_000).toHttpDate(), now)).isEqualTo(0L)
        assertThat(retryAfterSeconds(null, now)).isNull()
        assertThat(retryAfterSeconds("", now)).isNull()
        assertThat(retryAfterSeconds("soon", now)).isNull()
    }

    @Test
    fun `statuses map to the provider contract`() =
        runTest {
            assertThat(failureOf { client(HttpStatusCode.NotFound).numbers() })
                .isInstanceOf(ProviderException.NotFound::class.java)
            val limited = failureOf { client(HttpStatusCode.TooManyRequests, retryAfter = "30").numbers() }
            assertThat((limited as ProviderException.RateLimited).retryAfterSeconds).isEqualTo(30L)
            val dated =
                failureOf {
                    client(
                        HttpStatusCode.TooManyRequests,
                        retryAfter = GMTDate(System.currentTimeMillis() + 120_000).toHttpDate(),
                    ).numbers()
                }
            assertThat((dated as ProviderException.RateLimited).retryAfterSeconds).isIn(100L..120L)
            val server = failureOf { client(HttpStatusCode.BadGateway).numbers() }
            assertThat((server as ProviderException.Http).code).isEqualTo(502)
        }

    @Test
    fun `transport and decoding failures map to Network and Parse`() =
        runTest {
            assertThat(failureOf { throw IOException("reset") }).isInstanceOf(ProviderException.Network::class.java)
            assertThat(
                failureOf { throw SerializationException("bad") },
            ).isInstanceOf(ProviderException.Parse::class.java)
            assertThat(failureOf { client(HttpStatusCode.OK, "not json").numbers() })
                .isInstanceOf(ProviderException.Parse::class.java)
        }

    @Test
    fun `provider failures pass through and other exceptions are not swallowed`() =
        runTest {
            val unsupported = ProviderException.Unsupported("boards")
            assertThat(failureOf { throw unsupported }).isSameInstanceAs(unsupported)
            assertThat(failureOf { throw IllegalArgumentException("bad board") })
                .isInstanceOf(IllegalArgumentException::class.java)
            assertThat(
                failureOf { throw CancellationException("gone") },
            ).isInstanceOf(CancellationException::class.java)
        }

    @Test
    fun `bounded read decodes a body within the cap and rejects one over it`() =
        runTest {
            assertThat(client(HttpStatusCode.OK, "[1,2,3]").numbers()).containsExactly(1, 2, 3).inOrder()
            assertThat(client(HttpStatusCode.OK, "[1,2,3]").numbers(maxBytes = 7)).hasSize(3)
            val error = failureOf { client(HttpStatusCode.OK, "[1,2,3]").numbers(maxBytes = 6) }
            assertThat(error).isInstanceOf(ProviderException.Parse::class.java)
        }

    @Test
    fun `bounded read requests the path under the base url with the query`() =
        runTest {
            var requested = ""
            val client =
                HttpClient(
                    MockEngine { request ->
                        requested = request.url.toString()
                        respond("ok", HttpStatusCode.OK)
                    },
                )
            client.getBoundedBytes("https://site.example/api/", listOf("g", "catalog.json"), mapOf("json" to "1"))
            assertThat(requested).isEqualTo("https://site.example/api/g/catalog.json?json=1")
        }

    @Test
    fun `board segments allow only letters digits underscore and hyphen`() {
        for (good in listOf("g", "tech_2", "a-b", "ñ")) requireSafeBoardSegment(good)
        for (bad in listOf("", "../etc", "a/b", "g?x=1", "a b", "%2e")) {
            assertThat(runCatching { requireSafeBoardSegment(bad) }.exceptionOrNull())
                .isInstanceOf(IllegalArgumentException::class.java)
        }
    }
}
