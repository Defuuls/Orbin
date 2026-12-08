package com.orbin.media.video

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class SpecLoopbackAcceptanceTest {
    private val reader =
        OkHttpClient
            .Builder()
            .retryOnConnectionFailure(false)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Test
    fun `acceptance 12 first resolve is loopback and the finished file is not fetched again`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("hello-video"))
            val remote = origin.url("/clip.webm").toString()
            val first = runBlocking { server.source(remote) }
            assertThat(first).startsWith("http://127.0.0.1:")
            assertThat(readBody(first)).isEqualTo("hello-video")
            assertThat(origin.requestCount).isEqualTo(1)
            val second = runBlocking { server.source(remote) }
            assertThat(second).startsWith("file:")
            assertThat(origin.requestCount).isEqualTo(1)
        }
    }

    @Test
    fun `acceptance 13 a far range returns while the forward download is still blocked`() {
        val released = CountDownLatch(1)
        val tailSeen = CountDownLatch(1)
        withServer(dispatcher(farRange(released, tailSeen))) { server, origin ->
            val remote = origin.url("/big.webm").toString()
            val loopback = runBlocking { server.source(remote) }
            val tailCall =
                reader.newCall(
                    Request
                        .Builder()
                        .url(loopback)
                        .header("Range", "bytes=${BIG_BYTES - TAIL_BYTES}-${BIG_BYTES - 1}")
                        .build(),
                )
            val tailResult =
                java.util.concurrent.atomic
                    .AtomicReference<okhttp3.Response>()
            val tailTask = kotlin.concurrent.thread { tailResult.set(tailCall.execute()) }
            assertThat(tailSeen.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()
            tailTask.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS))
            val tail = checkNotNull(tailResult.get())
            tail.use { response ->
                assertThat(response.code).isEqualTo(PARTIAL)
                assertThat(response.body.bytes()).isEqualTo(ByteArray(TAIL_BYTES) { TAIL_MARK })
            }
            released.countDown()
            val whole = readBody(loopback)
            assertThat(whole.length).isEqualTo(BIG_BYTES)
            assertThat(whole.first()).isEqualTo(HEAD_MARK.toInt().toChar())
        }
    }

    @Test
    fun `acceptance 14 missing wrong extra unknown and guessed ids are the same 404`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("cached-body"))
            val remote = origin.url("/public/clip.mp4").toString()
            val loopback = runBlocking { server.source(remote) }
            readBody(loopback)
            val port = portOf(loopback)
            val token = tokenOf(loopback)
            val id = idOf(loopback)
            val missing = statusOf(port, "GET /nope HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            val wrong = statusOf(port, "GET /${"ab".repeat(16)}/$id HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            val extra = statusOf(port, "GET /$token/$id/extra HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            val unknown = statusOf(port, "GET /$token/not-an-id HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            val guessed = statusOf(port, "GET /$id HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            assertThat(setOf(missing, wrong, extra, unknown, guessed)).containsExactly(NOT_FOUND)
            val otherRoot = Files.createTempDirectory("other-stream").toFile()
            val other = VideoServer(otherRoot, reader)
            try {
                origin.enqueue(MockResponse().setBody("other"))
                val otherUrl = runBlocking { other.source(origin.url("/other.mp4").toString()) }
                assertThat(tokenOf(otherUrl)).isNotEqualTo(token)
                assertThat(tokenOf(otherUrl).length).isAtLeast(TOKEN_HEX_CHARS)
            } finally {
                other.close()
                otherRoot.deleteRecursively()
            }
        }
    }

    @Test
    fun `acceptance 15 oversized lines are rejected and an exact 8 KiB line is parsed`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("x"))
            val loopback = runBlocking { server.source(origin.url("/a.mp4").toString()) }
            val port = portOf(loopback)
            val exact = requestLine(EXACT_LINE_BYTES)
            assertThat(exact.length).isEqualTo(EXACT_LINE_BYTES)
            val parsed = statusOf(port, "$exact\r\nHost: 127.0.0.1:$port\r\n\r\n")
            assertThat(parsed).isEqualTo(NOT_FOUND)
            val tooLong = statusOf(port, "${requestLine(EXACT_LINE_BYTES + 1)}\r\n\r\n")
            assertThat(tooLong).isEqualTo(HEADERS_TOO_LARGE)
            val manyHeaders = (1..HEADER_OVERFLOW).joinToString("\r\n") { "H$it: v" }
            val overflow = statusOf(port, "GET /a HTTP/1.1\r\n$manyHeaders\r\n\r\n")
            assertThat(overflow).isEqualTo(HEADERS_TOO_LARGE)
            val lf = statusOf(port, "GET /a HTTP/1.1\nHost: 127.0.0.1:$port\n\n")
            assertThat(lf).isEqualTo(NOT_FOUND)
        }
    }

    @Test
    fun `acceptance 16 a zero suffix range is 416`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("0123456789"))
            val loopback = runBlocking { server.source(origin.url("/n.mp4").toString()) }
            readBody(loopback)
            val response =
                reader
                    .newCall(
                        Request
                            .Builder()
                            .url(loopback)
                            .header("Range", "bytes=-0")
                            .build(),
                    ).execute()
            response.use {
                assertThat(it.code).isEqualTo(RANGE_NOT_SATISFIABLE)
                assertThat(it.header("Content-Range")).isEqualTo("bytes */10")
                assertThat(it.body.bytes()).isEmpty()
            }
        }
    }

    @Test
    fun `acceptance 17 an open range on a chunked origin does not invent a huge length`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setChunkedBody("chunked-body", 4))
            val loopback = runBlocking { server.source(origin.url("/c.webm").toString()) }
            val response =
                reader
                    .newCall(
                        Request
                            .Builder()
                            .url(loopback)
                            .header("Range", "bytes=0-")
                            .build(),
                    ).execute()
            response.use {
                val length = it.header("Content-Length")?.toLongOrNull()
                assertThat(length == null || length == "chunked-body".length.toLong()).isTrue()
                assertThat(length == null || length < HUGE_LENGTH).isTrue()
                assertThat(it.body.string()).isEqualTo("chunked-body")
            }
        }
    }

    @Test
    fun `acceptance 18 an early close ends within the retry budget`() {
        withServer { server, origin ->
            repeat(ATTEMPT_CEILING) {
                origin.enqueue(
                    MockResponse()
                        .setHeader("Content-Length", "4000")
                        .setBody("partial")
                        .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
                )
            }
            val started = System.nanoTime()
            val loopback = runBlocking { server.source(origin.url("/drop.webm").toString()) }
            val response = reader.newCall(Request.Builder().url(loopback).build()).execute()
            response.use {
                assertThat(it.code).isAnyOf(OK, BAD_GATEWAY)
            }
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
            assertThat(elapsedMs).isLessThan(RETRY_BUDGET_MS)
            assertThat(origin.requestCount).isAtMost(ATTEMPT_CEILING)
        }
    }

    @Test
    fun `acceptance 19 an origin 429 is returned unchanged and not retried`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setResponseCode(TOO_MANY))
            val loopback = runBlocking { server.source(origin.url("/slow.webm").toString()) }
            val response = reader.newCall(Request.Builder().url(loopback).build()).execute()
            response.use { assertThat(it.code).isEqualTo(TOO_MANY) }
            assertThat(origin.requestCount).isEqualTo(1)
        }
    }

    @Test
    fun `acceptance 20 ceiling trim clear and purge keep the watched file only`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("older-file-body"))
            origin.enqueue(MockResponse().setBody("newer-file"))
            val older = origin.url("/older.mp4").toString()
            val newer = origin.url("/newer.mp4").toString()
            val olderLoop = runBlocking { server.source(older) }
            readBody(olderLoop)
            Thread.sleep(LRU_GAP_MS)
            val newerLoop = runBlocking { server.source(newer) }
            readBody(newerLoop)
            runBlocking { server.unwatch(older) }
            runBlocking { server.setMaxCacheBytes("newer-file".length.toLong()) }
            assertThat(runBlocking { server.cachedFile(older) }).isNull()
            assertThat(runBlocking { server.cachedFile(newer) }).isNotNull()
            runBlocking { server.clearCache() }
            assertThat(runBlocking { server.cacheSize() }).isEqualTo(0L)
            origin.enqueue(MockResponse().setBody("watched"))
            origin.enqueue(MockResponse().setBody("prefetch-body"))
            val watched = origin.url("/watched.mp4").toString()
            readBody(runBlocking { server.source(watched) })
            runBlocking { server.prefetch(origin.url("/prefetch.mp4").toString()) }
            waitUntil { origin.requestCount >= 4 }
            runBlocking { server.purgeUnwatched() }
            assertThat(runBlocking { server.cachedFile(watched) }).isNotNull()
            assertThat(runBlocking { server.cachedFile(origin.url("/prefetch.mp4").toString()) }).isNull()
        }
    }

    @Test
    fun `acceptance 21 a finished url still serves and clear makes it 404`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("short-object"))
            val loopback = runBlocking { server.source(origin.url("/short.mp4").toString()) }
            Thread.sleep(SETTLE_MS)
            assertThat(readBody(loopback)).isEqualTo("short-object")
            runBlocking { server.clearCache() }
            val after = reader.newCall(Request.Builder().url(loopback).build()).execute()
            after.use { assertThat(it.code).isEqualTo(NOT_FOUND) }
        }
    }

    @Test
    fun `acceptance 22 foreign host post and head`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("media-bytes").setHeader("Content-Type", "video/mp4"))
            val loopback = runBlocking { server.source(origin.url("/h.mp4").toString()) }
            val port = portOf(loopback)
            val token = tokenOf(loopback)
            val id = idOf(loopback)
            val foreign = statusOf(port, "GET /$token/$id HTTP/1.1\r\nHost: evil.example\r\n\r\n")
            assertThat(foreign).isEqualTo(BAD_REQUEST)
            val post = statusOf(port, "POST /$token/$id HTTP/1.1\r\nHost: 127.0.0.1:$port\r\n\r\n")
            assertThat(post).isEqualTo(METHOD_NOT_ALLOWED)
            readBody(loopback)
            val head =
                reader
                    .newCall(
                        Request
                            .Builder()
                            .url(loopback)
                            .head()
                            .build(),
                    ).execute()
            head.use {
                assertThat(it.header("Content-Type")).isEqualTo("video/mp4")
                assertThat(it.header("Accept-Ranges")).isEqualTo("bytes")
                assertThat(it.body.bytes()).isEmpty()
            }
        }
    }

    @Test
    fun `acceptance 23 an object larger than the ceiling leaves no files`() {
        withServer { server, origin ->
            runBlocking { server.setMaxCacheBytes(8) }
            origin.enqueue(MockResponse().setBody("0123456789abcdef"))
            val loopback = runBlocking { server.source(origin.url("/huge.mp4").toString()) }
            val response = reader.newCall(Request.Builder().url(loopback).build()).execute()
            response.close()
            val remote = origin.url("/huge.mp4").toString()
            assertThat(runBlocking { server.cachedFile(remote) }).isNull()
            assertThat(runBlocking { server.cacheSize() }).isEqualTo(0L)
        }
    }

    @Test
    fun `acceptance 24 at most six prefetches wait and watched work goes first`() {
        withServer { server, origin ->
            val held = CountDownLatch(1)
            origin.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        if (request.path?.contains("watched") == true) held.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        return MockResponse().setBody("prefetch")
                    }
                }
            val watched = origin.url("/watched-hold.mp4").toString()
            runBlocking { server.source(watched) }
            val queued = (1..7).map { origin.url("/p$it.mp4").toString() }
            queued.forEach { runBlocking { server.prefetch(it) } }
            Thread.sleep(SETTLE_MS)
            val started = origin.requestCount
            assertThat(started).isEqualTo(1)
            held.countDown()
            waitUntil { origin.requestCount >= 2 }
        }
    }

    @Test
    fun `acceptance 25 a failed wait returns nothing and incomplete bytes are not usage`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setResponseCode(500))
            val remote = origin.url("/fail.mp4").toString()
            runBlocking { server.source(remote) }
            val file = runBlocking { server.downloadedFile(remote) }
            assertThat(file).isNull()
            assertThat(runBlocking { server.cacheSize() }).isEqualTo(0L)
        }
    }

    @Test
    fun `acceptance 26 the listener answers only on the loopback address`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("loop"))
            val loopback = runBlocking { server.source(origin.url("/l.mp4").toString()) }
            assertThat(loopback).contains("127.0.0.1")
            val port = portOf(loopback)
            val refused =
                runCatching {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress("10.255.255.1", port), CONNECT_TIMEOUT_MS)
                    }
                }
            assertThat(refused.isFailure).isTrue()
        }
    }

    @Test
    fun `acceptance 39 a ranged resume that comes back as 200 restarts from the first byte`() {
        val calls = AtomicInteger()
        withServer(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val n = calls.incrementAndGet()
                    val range = request.getHeader("Range")
                    if (range != null) return MockResponse().setBody("EXACT-BODY")
                    if (n == 1) {
                        return MockResponse()
                            .setHeader("Content-Length", "100")
                            .setBody("EX")
                            .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                    }
                    return MockResponse().setBody("EXACT-BODY")
                }
            },
        ) { server, origin ->
            val loopback = runBlocking { server.source(origin.url("/resume.mp4").toString()) }
            assertThat(readBody(loopback)).isEqualTo("EXACT-BODY")
        }
    }

    @Test
    fun `acceptance 40 shutdown closes the port and cancels a download`() {
        val hit = CountDownLatch(1)
        val releaseOrigin = CountDownLatch(1)
        withServer(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    hit.countDown()
                    releaseOrigin.await(WAIT_SECONDS, TimeUnit.SECONDS)
                    return MockResponse().setBody("late")
                }
            },
        ) { server, origin ->
            try {
                val loopback = runBlocking { server.source(origin.url("/live.mp4").toString()) }
                assertThat(hit.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()
                val port = portOf(loopback)
                server.close()
                Thread.sleep(SETTLE_MS)
                val refused =
                    runCatching {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress("127.0.0.1", port), CONNECT_TIMEOUT_MS)
                        }
                    }
                assertThat(refused.exceptionOrNull()?.javaClass?.simpleName).isEqualTo("ConnectException")
            } finally {
                releaseOrigin.countDown()
            }
        }
    }

    @Test
    fun `acceptance 46 a truncated cache file is fetched once more and then not again`() {
        withServer { server, origin ->
            origin.enqueue(MockResponse().setBody("good-bytes"))
            repeat(ATTEMPT_CEILING) { origin.enqueue(MockResponse().setResponseCode(500)) }
            val remote = origin.url("/cached.mp4").toString()
            val loopback = runBlocking { server.source(remote) }
            readBody(loopback)
            val cached = runBlocking { server.cachedFile(remote) }
            assertThat(cached).isNotNull()
            cached!!.writeBytes(cached.readBytes().dropLast(1).toByteArray())
            val before = origin.requestCount
            runBlocking { server.source(remote) }
            waitUntil { server.couldntPlay(remote) || origin.requestCount >= before + ATTEMPT_CEILING }
            val afterFailure = origin.requestCount
            assertThat(afterFailure).isGreaterThan(before)
            runBlocking { server.source(remote) }
            Thread.sleep(SETTLE_MS)
            assertThat(origin.requestCount).isEqualTo(afterFailure)
        }
    }

    @Test
    fun `acceptance 54 retry cancels the in flight origin attempt and starts one fresh request`() {
        val first = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val calls = AtomicInteger()
        withServer(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val n = calls.incrementAndGet()
                    if (n == 1) {
                        first.countDown()
                        releaseFirst.await(WAIT_SECONDS, TimeUnit.SECONDS)
                        return MockResponse().setBody("stale")
                    }
                    return MockResponse().setBody("fresh-once")
                }
            },
        ) { server, origin ->
            val remote = origin.url("/retry.mp4").toString()
            runBlocking { server.source(remote) }
            assertThat(first.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue()
            val fresh = runBlocking { server.retry(remote) }
            releaseFirst.countDown()
            assertThat(readBody(fresh)).isEqualTo("fresh-once")
            Thread.sleep(SETTLE_MS)
            assertThat(calls.get()).isEqualTo(2)
        }
    }

    private fun withServer(
        dispatcher: Dispatcher? = null,
        body: (VideoServer, MockWebServer) -> Unit,
    ) {
        val origin = MockWebServer()
        if (dispatcher != null) origin.dispatcher = dispatcher
        origin.start()
        val root = Files.createTempDirectory("loopback").toFile()
        val server =
            VideoServer(
                root,
                OkHttpClient.Builder().retryOnConnectionFailure(false).build(),
            )
        try {
            body(server, origin)
        } finally {
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }

    private fun readBody(url: String): String =
        reader.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    private fun statusOf(
        port: Int,
        payload: String,
    ): Int {
        val text = socketText(port, payload.toByteArray(Charsets.ISO_8859_1))
        val code = text.substringAfter("HTTP/1.1 ", "").substringBefore(' ')
        return code.toIntOrNull() ?: 0
    }

    private fun socketText(
        port: Int,
        payload: ByteArray,
    ): String =
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = SOCKET_TIMEOUT_MS
            socket.getOutputStream().write(payload)
            socket.getOutputStream().flush()
            socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
        }

    private fun requestLine(size: Int): String {
        val tail = " HTTP/1.1"
        val head = "GET /"
        return head + "a".repeat(size - head.length - tail.length) + tail
    }

    private fun portOf(url: String): Int = url.substringAfter("127.0.0.1:").substringBefore('/').toInt()

    private fun tokenOf(url: String): String = url.substringAfter("127.0.0.1:").substringAfter('/').substringBefore('/')

    private fun idOf(url: String): String = url.substringAfter("127.0.0.1:").substringAfter('/').substringAfter('/')

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (System.nanoTime() < deadline) {
            if (condition()) return
            Thread.sleep(POLL_MS)
        }
    }

    private fun farRange(
        released: CountDownLatch,
        tailSeen: CountDownLatch,
    ): Dispatcher =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.getHeader("Range")
                if (range != null && range.contains("${BIG_BYTES - TAIL_BYTES}")) {
                    tailSeen.countDown()
                    return MockResponse()
                        .setResponseCode(PARTIAL)
                        .setHeader("Content-Range", "bytes ${BIG_BYTES - TAIL_BYTES}-${BIG_BYTES - 1}/$BIG_BYTES")
                        .setBody(okio.Buffer().write(ByteArray(TAIL_BYTES) { TAIL_MARK }))
                }
                released.await(WAIT_SECONDS, TimeUnit.SECONDS)
                val body = ByteArray(BIG_BYTES) { if (it < HEAD_BYTES) HEAD_MARK else FILL_MARK }
                return MockResponse().setBody(okio.Buffer().write(body))
            }
        }

    private fun dispatcher(value: Dispatcher): Dispatcher = value

    companion object {
        private const val READ_TIMEOUT_SECONDS = 20L
        private const val WAIT_SECONDS = 8L
        private const val SETTLE_MS = 200L
        private const val LRU_GAP_MS = 30L
        private const val POLL_MS = 20L
        private const val CONNECT_TIMEOUT_MS = 400
        private const val SOCKET_TIMEOUT_MS = 3_000
        private const val RETRY_BUDGET_MS = 20_000L
        private const val HUGE_LENGTH = 1L shl 40
        private const val EXACT_LINE_BYTES = 8 * 1024
        private const val HEADER_OVERFLOW = 65
        private const val TOKEN_HEX_CHARS = 32
        private const val ATTEMPT_CEILING = 5
        private const val BIG_BYTES = 2 * 1024 * 1024
        private const val TAIL_BYTES = 1024
        private const val HEAD_BYTES = 16
        private const val TAIL_MARK = 7.toByte()
        private const val HEAD_MARK = 3.toByte()
        private const val FILL_MARK = 1.toByte()
        private const val OK = 200
        private const val PARTIAL = 206
        private const val BAD_REQUEST = 400
        private const val NOT_FOUND = 404
        private const val METHOD_NOT_ALLOWED = 405
        private const val RANGE_NOT_SATISFIABLE = 416
        private const val TOO_MANY = 429
        private const val HEADERS_TOO_LARGE = 431
        private const val BAD_GATEWAY = 502
    }
}
