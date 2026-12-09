package com.orbin.data.deletedarchive

import com.google.common.truth.Truth.assertThat
import com.orbin.network.NetworkConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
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
}
