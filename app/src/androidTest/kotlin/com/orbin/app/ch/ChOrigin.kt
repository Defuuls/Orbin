package com.orbin.app.ch

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import java.io.Closeable
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * A scripted HTTPS origin for the CH scenarios. Each path is given a [Behavior]; every request is
 * recorded with its arrival time so a scenario can count origin fetches and measure retry waits.
 *
 * Paths that were not scripted answer 404.
 */
class ChOrigin : Closeable {
    /** What the origin does for one path. Bodies are served whole unless the behaviour says otherwise. */
    sealed interface Behavior {
        val body: ByteArray
        val contentType: String

        /** Answers ranges with 206, as a CDN normally does. */
        data class Normal(
            override val body: ByteArray,
            override val contentType: String = "video/mp4",
        ) : Behavior

        /** Promises the full length, then closes the connection halfway through the body, every time. */
        data class ClosesEarly(
            override val body: ByteArray,
            override val contentType: String = "video/mp4",
        ) : Behavior

        /** Sends [stallAfter] bytes, then nothing more for [stallMs] before closing. */
        data class Stalls(
            override val body: ByteArray,
            val stallAfter: Int,
            val stallMs: Long,
            override val contentType: String = "video/mp4",
        ) : Behavior

        /** The first request closes halfway through the body. Every later request ignores Range and sends 200 with the whole body. */
        data class IgnoresRangeOnResume(
            override val body: ByteArray,
            override val contentType: String = "video/mp4",
        ) : Behavior

        /** Always 429, with `Retry-After` when [retryAfterSeconds] is set. */
        data class RateLimited(
            val retryAfterSeconds: Int?,
            override val body: ByteArray = ByteArray(0),
            override val contentType: String = "text/plain",
        ) : Behavior

        /** Never sends response headers. */
        data class NoHeaders(
            override val body: ByteArray = ByteArray(0),
            override val contentType: String = "video/mp4",
        ) : Behavior

        /** Sends the body chunked, with no `Content-Length`, and ignores Range. */
        data class Chunked(
            override val body: ByteArray,
            override val contentType: String = "video/webm",
        ) : Behavior
    }

    data class Seen(
        val path: String,
        val range: String?,
        val atMs: Long,
    )

    private val behaviors = java.util.concurrent.ConcurrentHashMap<String, Behavior>()
    private val seen = CopyOnWriteArrayList<Seen>()
    private val startNanos = System.nanoTime()
    private val server = MockWebServer()

    init {
        server.useHttps(serverCertificates.sslSocketFactory(), false)
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = respond(request)
            }
        server.start(InetAddress.getLoopbackAddress(), 0)
    }

    /** Scripts [path] and returns its public HTTPS URL. */
    fun script(
        path: String,
        behavior: Behavior,
    ): String {
        require(path.startsWith("/")) { "path must start with /" }
        behaviors[path] = behavior
        return "https://$HOST:${server.port}$path"
    }

    fun requests(path: String): List<Seen> = seen.filter { it.path == path }

    fun elapsedMs(): Long = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos)

    override fun close() {
        server.shutdown()
    }

    private fun respond(request: RecordedRequest): MockResponse {
        val path = request.requestUrl?.encodedPath ?: request.path.orEmpty()
        val range = request.getHeader("Range")
        val earlier = requests(path).size
        seen += Seen(path, range, elapsedMs())
        val behavior = behaviors[path] ?: return MockResponse().setResponseCode(404)
        return when (behavior) {
            is Behavior.Normal -> ranged(behavior, range)
            is Behavior.ClosesEarly -> ranged(behavior, range).closingHalfway()
            is Behavior.Stalls ->
                ranged(
                    behavior,
                    range,
                ).throttleBody(behavior.stallAfter.toLong(), behavior.stallMs, TimeUnit.MILLISECONDS)
            is Behavior.IgnoresRangeOnResume ->
                if (earlier == 0) {
                    full(behavior).closingHalfway()
                } else {
                    full(behavior)
                }
            is Behavior.RateLimited ->
                MockResponse().setResponseCode(429).apply {
                    behavior.retryAfterSeconds?.let { setHeader("Retry-After", it.toString()) }
                }
            is Behavior.NoHeaders -> MockResponse().apply { socketPolicy = SocketPolicy.NO_RESPONSE }
            is Behavior.Chunked ->
                MockResponse()
                    .setHeader("Content-Type", behavior.contentType)
                    .setChunkedBody(Buffer().write(behavior.body), CHUNK)
        }
    }

    private fun full(behavior: Behavior): MockResponse =
        MockResponse()
            .setHeader("Content-Type", behavior.contentType)
            .setHeader("Accept-Ranges", "bytes")
            .setBody(Buffer().write(behavior.body))

    private fun ranged(
        behavior: Behavior,
        range: String?,
    ): MockResponse {
        val total = behavior.body.size
        val parsed = parseRange(range, total) ?: return full(behavior)
        val (start, endInclusive) = parsed
        if (start >= total || endInclusive < start) {
            return MockResponse().setResponseCode(416).setHeader("Content-Range", "bytes */$total")
        }
        return MockResponse()
            .setResponseCode(206)
            .setHeader("Content-Type", behavior.contentType)
            .setHeader("Accept-Ranges", "bytes")
            .setHeader("Content-Range", "bytes $start-$endInclusive/$total")
            .setBody(Buffer().write(behavior.body, start, endInclusive - start + 1))
    }

    /** MockWebServer keeps the advertised length and closes the socket after half the body. */
    private fun MockResponse.closingHalfway(): MockResponse =
        apply { socketPolicy = SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY }

    companion object {
        const val HOST = "ch-origin.test"
        private const val CHUNK = 16 * 1024

        private val certificate: HeldCertificate =
            HeldCertificate
                .Builder()
                .commonName(HOST)
                .addSubjectAlternativeName(HOST)
                .build()

        private val serverCertificates: HandshakeCertificates =
            HandshakeCertificates.Builder().heldCertificate(certificate).build()

        private val clientCertificates: HandshakeCertificates =
            HandshakeCertificates
                .Builder()
                .addPlatformTrustedCertificates()
                .addTrustedCertificate(certificate.certificate)
                .build()

        /** [base] plus trust in the origin's certificate and loopback DNS for [HOST]. Other hosts are unchanged. */
        fun trusting(base: OkHttpClient): OkHttpClient {
            val delegate = base.dns
            return base
                .newBuilder()
                .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
                .dns(
                    Dns { host ->
                        if (host == HOST) listOf(InetAddress.getLoopbackAddress()) else delegate.lookup(host)
                    },
                ).build()
        }

        /** `bytes=a-b`, `bytes=a-` and `bytes=-n`, first range only. Null when absent or unparseable. */
        internal fun parseRange(
            header: String?,
            total: Int,
        ): Pair<Int, Int>? {
            val spec = header?.removePrefix("bytes=")?.substringBefore(',')?.trim() ?: return null
            if (spec == header) return null
            val dash = spec.indexOf('-')
            if (dash < 0) return null
            val first = spec.substring(0, dash)
            val last = spec.substring(dash + 1)
            return when {
                first.isEmpty() -> last.toIntOrNull()?.let { n -> (total - n).coerceAtLeast(0) to total - 1 }
                last.isEmpty() -> first.toIntOrNull()?.let { it to total - 1 }
                else -> {
                    val a = first.toIntOrNull() ?: return null
                    val b = last.toIntOrNull() ?: return null
                    a to minOf(b, total - 1)
                }
            }
        }
    }
}
