package com.orbin.provider.common

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.Probe
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HttpSiteDetectorTest {
    /** Matches when every one of its probes answered with [marker]. */
    private class Signature(
        override val engine: EngineKind,
        vararg paths: String,
        private val marker: String = engine.name,
    ) : EngineSignature {
        override val probes: List<Probe> = paths.map { Probe(listOf(it)) }

        override fun matches(bodies: Map<Probe, String>): Boolean = probes.all { bodies[it] == marker }
    }

    private val requested = mutableListOf<String>()
    private val site = (SiteAddress.parse("example.org") as SiteAddress.Parsed.Valid).address

    private fun TestScope.detector(
        vararg signatures: EngineSignature,
        maxBytes: Int = MAX_DETECTION_BYTES,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): HttpSiteDetector {
        val engine =
            MockEngine(
                MockEngineConfig().apply {
                    // Virtual time, so the overall limit can be tested without waiting for it.
                    dispatcher = UnconfinedTestDispatcher(testScheduler)
                    addHandler { request ->
                        requested += request.url.toString()
                        handler(request)
                    }
                },
            )
        return HttpSiteDetector(HttpClient(engine) { followRedirects = false }, signatures.toList(), maxBytes)
    }

    private fun MockRequestHandleScope.ok(body: String) = respond(body, HttpStatusCode.OK)

    @Test
    fun `one engine answering is found, asking each address once on the site's root over https`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a", "shared"), Signature(EngineKind.LYNXCHAN, "b", "shared")) {
                    ok("VICHAN")
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
            assertThat(requested)
                .containsExactly("https://example.org/a", "https://example.org/shared", "https://example.org/b")
        }

    @Test
    fun `probes carry their query`() =
        runTest {
            val withQuery =
                object : EngineSignature {
                    override val engine = EngineKind.LYNXCHAN
                    override val probes = listOf(Probe(listOf("boards.js"), mapOf("json" to "1")))

                    override fun matches(bodies: Map<Probe, String>) = bodies.isNotEmpty()
                }
            detector(withQuery) { ok("{}") }.detect(site)

            assertThat(requested).containsExactly("https://example.org/boards.js?json=1")
        }

    @Test
    fun `two engines answering is ambiguous`() =
        runTest {
            val detector =
                detector(
                    Signature(EngineKind.VICHAN, "a", marker = "yes"),
                    Signature(EngineKind.LYNXCHAN, "b", marker = "yes"),
                ) { ok("yes") }

            assertThat(detector.detect(site))
                .isEqualTo(SiteDetection.Ambiguous(listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)))
        }

    @Test
    fun `at most two requests are open at a time`() =
        runTest {
            var open = 0
            var peak = 0
            val detector =
                detector(Signature(EngineKind.VICHAN, "a", "b", "c", "d", "e")) {
                    open++
                    peak = maxOf(peak, open)
                    delay(100)
                    open--
                    ok("VICHAN")
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
            assertThat(peak).isEqualTo(HttpSiteDetector.MAX_PARALLEL_PROBES)
        }

    @Test
    fun `the whole look stops at the overall limit and judges what came back`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "fast"), Signature(EngineKind.LYNXCHAN, "slow")) { request ->
                    if (request.url.encodedPath == "/slow") awaitCancellation()
                    ok("VICHAN")
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
            assertThat(currentTime).isEqualTo(HttpSiteDetector.OVERALL_TIMEOUT.inWholeMilliseconds)
        }

    @Test
    fun `a site that never answers is unreachable`() =
        runTest {
            assertThat(detector(Signature(EngineKind.VICHAN, "a")) { awaitCancellation() }.detect(site))
                .isEqualTo(SiteDetection.Unreachable)
            assertThat(detector(Signature(EngineKind.VICHAN, "a")) { throw IOException("no route") }.detect(site))
                .isEqualTo(SiteDetection.Unreachable)
        }

    @Test
    fun `a site answering but not as any engine is not an image board`() =
        runTest {
            assertThat(detector(Signature(EngineKind.VICHAN, "a")) { ok("<html></html>") }.detect(site))
                .isEqualTo(SiteDetection.NotAnImageboard)
            assertThat(
                detector(Signature(EngineKind.VICHAN, "a")) { respond("", HttpStatusCode.NotFound) }.detect(site),
            ).isEqualTo(SiteDetection.NotAnImageboard)
        }

    @Test
    fun `an answer over the size cap does not count`() =
        runTest {
            val detector = detector(Signature(EngineKind.VICHAN, "a"), maxBytes = 4) { ok("VICHAN") }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.NotAnImageboard)
        }

    @Test
    fun `a browser challenge is reported as blocked`() =
        runTest {
            val cloudflare =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    respond("", HttpStatusCode.Forbidden, headersOf("cf-mitigated", "challenge"))
                }
            assertThat(cloudflare.detect(site)).isEqualTo(SiteDetection.Blocked)

            val shield =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    respond("", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.Server, "ddos-guard"))
                }
            assertThat(shield.detect(site)).isEqualTo(SiteDetection.Blocked)

            // A plain refusal from the same kind of server is not a challenge.
            val plain =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    respond("", HttpStatusCode.NotFound, headersOf(HttpHeaders.Server, "cloudflare"))
                }
            assertThat(plain.detect(site)).isEqualTo(SiteDetection.NotAnImageboard)
        }

    @Test
    fun `an engine that answers still wins over a challenge on another probe`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a"), Signature(EngineKind.LYNXCHAN, "b")) { request ->
                    if (request.url.encodedPath == "/a") {
                        ok("VICHAN")
                    } else {
                        respond("", HttpStatusCode.Forbidden, headersOf("cf-mitigated", "challenge"))
                    }
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
        }

    @Test
    fun `one redirect on the same host over https is followed`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a")) { request ->
                    when (request.url.encodedPath) {
                        "/a" -> respond("", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, "/a/"))
                        else -> ok("VICHAN")
                    }
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
            assertThat(requested).containsExactly("https://example.org/a", "https://example.org/a/").inOrder()
        }

    @Test
    fun `a chain of redirects is not followed past the first`() =
        runTest {
            var hop = 0
            val detector =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    hop++
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/hop$hop"))
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.NotAnImageboard)
            assertThat(requested).hasSize(2)
        }

    @Test
    fun `a redirect to another host is refused and reported`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    respond(
                        "",
                        HttpStatusCode.Found,
                        headersOf(HttpHeaders.Location, "https://Elsewhere.example.net/a"),
                    )
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Redirected("elsewhere.example.net"))
            assertThat(requested).containsExactly("https://example.org/a")
        }

    @Test
    fun `a redirect to a shield's challenge page is reported as blocked, not moved`() =
        runTest {
            listOf(
                "https://basedflare.com",
                "https://BasedFlare.com/challenge?x=1",
                "https://eu.basedflare.com/",
            ).forEach { to ->
                requested.clear()
                val detector =
                    detector(Signature(EngineKind.VICHAN, "a")) {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, to))
                    }

                assertWithMessage(to).that(detector.detect(site)).isEqualTo(SiteDetection.Blocked)
                // The challenge page itself is never requested.
                assertWithMessage(to).that(requested).containsExactly("https://example.org/a")
            }
        }

    @Test
    fun `hosts that only look like a shield are ordinary moves`() =
        runTest {
            mapOf(
                "https://notbasedflare.com/a" to "notbasedflare.com",
                "https://basedflare.com.example.net/a" to "basedflare.com.example.net",
            ).forEach { (to, host) ->
                val detector =
                    detector(Signature(EngineKind.VICHAN, "a")) {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, to))
                    }

                assertWithMessage(to).that(detector.detect(site)).isEqualTo(SiteDetection.Redirected(host))
            }
        }

    @Test
    fun `an engine that answers still wins over a shield redirect on another probe`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a"), Signature(EngineKind.LYNXCHAN, "b")) { request ->
                    if (request.url.encodedPath == "/a") {
                        ok("VICHAN")
                    } else {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://basedflare.com"))
                    }
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.Found(EngineKind.VICHAN))
        }

    @Test
    fun `a redirect down to plain http is refused`() =
        runTest {
            val detector =
                detector(Signature(EngineKind.VICHAN, "a")) {
                    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://example.org/a"))
                }

            assertThat(detector.detect(site)).isEqualTo(SiteDetection.NotAnImageboard)
            assertThat(requested).containsExactly("https://example.org/a")
        }

    @Test
    fun `a signature that throws on a malformed answer just doesn't match`() =
        runTest {
            val throwing =
                object : EngineSignature {
                    override val engine = EngineKind.VICHAN
                    override val probes = listOf(Probe(listOf("a")))

                    override fun matches(bodies: Map<Probe, String>): Boolean = error("malformed")
                }

            assertThat(detector(throwing) { ok("x") }.detect(site)).isEqualTo(SiteDetection.NotAnImageboard)
        }

    @Test
    fun `the client used for detection does not follow redirects itself`() =
        runTest {
            val engine =
                MockEngine(
                    MockEngineConfig().apply {
                        dispatcher = UnconfinedTestDispatcher(testScheduler)
                        addHandler { request ->
                            requested += request.url.toString()
                            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://example.org/b"))
                        }
                    },
                )
            val detector =
                HttpSiteDetector(
                    HttpSiteDetector.withoutRedirects(HttpClient(engine)),
                    listOf(Signature(EngineKind.VICHAN, "a")),
                )

            detector.detect(site)

            // The detector followed the one same-host hop itself; the client followed none.
            assertThat(requested).containsExactly("https://example.org/a", "https://example.org/b").inOrder()
        }
}
