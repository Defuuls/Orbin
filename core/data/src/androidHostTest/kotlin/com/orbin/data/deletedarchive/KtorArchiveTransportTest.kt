package com.orbin.data.deletedarchive

import com.google.common.truth.Truth.assertThat
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchivedThread
import com.orbin.network.NetworkConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Test

class KtorArchiveTransportTest {
    @Test
    fun requestsCarryNoCookieAndDoNotReplaySetCookie() =
        runTest {
            val cookies = mutableListOf<String?>()
            val agents = mutableListOf<String?>()
            val engine =
                MockEngine {
                    cookies += it.headers[HttpHeaders.Cookie]
                    agents += it.headers[HttpHeaders.UserAgent]
                    respond(
                        content = """{"error":"Thread not found."}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.SetCookie, "cf_clearance=1; Path=/"),
                    )
                }
            archiveHttpClient(engine).use { client ->
                val transport = KtorArchiveTransport(client)
                transport.get("https://archive.4plebs.org/_/api/chan/thread/?board=adv&num=1")
                transport.get("https://archive.4plebs.org/_/api/chan/thread/?board=adv&num=2")
            }

            assertThat(cookies).containsExactly(null, null)
            assertThat(agents).containsExactly(
                NetworkConfig.DEFAULT_USER_AGENT,
                NetworkConfig.DEFAULT_USER_AGENT,
            )
        }

    @Test
    fun anOversizedBodyKeepsOnlyTheChallengePrefix() =
        runTest {
            val prefix = FoolFuukaFixtures.challenge.encodeToByteArray()
            val overflow = prefix + ByteArray(MAX_ARCHIVE_THREAD_BYTES)
            val engine =
                MockEngine {
                    respond(
                        content = overflow,
                        status = HttpStatusCode.OK,
                        headers = headersOf("cf-mitigated", "challenge"),
                    )
                }
            archiveHttpClient(engine).use { client ->
                val result =
                    (KtorArchiveTransport(client).get("https://archive.4plebs.org/thread") as OrbinResult.Success).data
                assertThat(result.tooLarge).isTrue()
                assertThat(result.cfMitigated).isEqualTo("challenge")
                assertThat(result.body.length).isAtMost(FoolFuukaResponses.ARCHIVE_CHALLENGE_SCAN_CHARS)
                assertThat(result.body).contains("Just a moment")
            }
        }

    @Test
    fun anInterruptedBodyIsOfflineAndLeavesNothingBehind() =
        runTest {
            val marker = "PARTIAL_THREAD_MARKER"
            val cache = linkedMapOf<String, ByteArray>()
            val persisted = mutableListOf<ArchivedThread>()
            val engine =
                MockEngine {
                    val channel = ByteChannel()
                    channel.writeFully("""{"100":{"op":{"title":"$marker"""".encodeToByteArray())
                    channel.cancel(IOException("connection reset"))
                    respond(
                        content = channel,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            archiveHttpClient(engine).use { client ->
                val source =
                    FoolFuukaArchiveSource(
                        fourplebs(),
                        KtorArchiveTransport(client),
                        enabled = true,
                    )
                val first = source.thread("adv", 1L)
                rememberIfEmitted(first, cache, persisted)
                val failure = first as OrbinResult.Failure
                assertThat(failure.error).isInstanceOf(DataError.Offline::class.java)
                assertThat(failure.error.message).doesNotContain(marker)
                assertThat(failure.error.cause?.message ?: "").doesNotContain(marker)
                assertThat(cache).isEmpty()
                assertThat(persisted).isEmpty()
                assertThat(engine.requestHistory).hasSize(1)
                assertThat(engine.requestHistory.first().headers[HttpHeaders.CacheControl]).isEqualTo("no-store")

                val second = source.thread("adv", 1L)
                rememberIfEmitted(second, cache, persisted)
                assertThat(second).isInstanceOf(OrbinResult.Failure::class.java)
                assertThat((second as OrbinResult.Failure).error).isNotInstanceOf(DataError.RateLimited::class.java)
                assertThat(engine.requestHistory).hasSize(2)
                assertThat(cache).isEmpty()
                assertThat(persisted).isEmpty()
            }
        }

    @Test
    fun anEngineCancelledBodyWithALiveCallerIsOffline() =
        runTest {
            val engine =
                MockEngine {
                    val channel = ByteChannel()
                    channel.writeFully("""{"100":{"op":{"title":"cut"""".encodeToByteArray())
                    channel.cancel(CancellationException("engine"))
                    respond(
                        content = channel,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            archiveHttpClient(engine).use { client ->
                val source =
                    FoolFuukaArchiveSource(
                        fourplebs(),
                        KtorArchiveTransport(client),
                        enabled = true,
                    )
                val result = source.thread("adv", 1L)
                val failure = result as OrbinResult.Failure
                assertThat(failure.error).isInstanceOf(DataError.Offline::class.java)
            }
        }
}

private fun rememberIfEmitted(
    result: OrbinResult<ArchivedThread>,
    cache: MutableMap<String, ByteArray>,
    persisted: MutableList<ArchivedThread>,
) {
    if (result is OrbinResult.Success) {
        cache[result.data.host] =
            result.data.thread.subject
                .orEmpty()
                .encodeToByteArray()
        persisted += result.data
    }
}
