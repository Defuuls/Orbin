package com.orbin.app.ch

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.orbin.app.ch.ChOrigin.Behavior
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.delay
import org.junit.Test
import org.junit.runner.RunWith
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * CH scenarios that need only the loopback server and cache: CH-06, 07, 08, 10, 15 and 16 in
 * `docs/media/video-playback-spec.md`. Each records inputs, observable outputs and timings.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ChServerScenariosTest : ChScenarioTest() {
    @Test
    fun ch06_originClosesEarly() =
        forEachSubject { subject, server ->
            val payload = body(2 * MIB, seed = 6)
            val url = origin.script("/ch06-early-close.mp4", Behavior.ClosesEarly(payload))
            val loopback = server.source(url)
            val reply = ChLoopbackClient.request(loopback, readTimeoutMs = OBSERVE_MS)
            recorder("CH-06", "origin closes early", subject)
                .input("objectBytes", payload.size)
                .input("originBehavior", "promises full length, closes halfway, every attempt")
                .output("sourceScheme", URI(loopback).scheme)
                .output("loopback", reply.summary())
                .output(
                    "bodyMatchesOriginPrefix",
                    payload.take(reply.body.size).toByteArray().contentEquals(reply.body),
                ).output(
                    "originRequests",
                    origin.requests("/ch06-early-close.mp4").map {
                        mapOf(
                            "range" to it.range,
                            "atMs" to it.atMs,
                        )
                    },
                ).timing("untilLoopbackResponseEnded", reply.elapsedMs)
                .timing("retryWindow", retryWindow("/ch06-early-close.mp4"))
                .note("Viewer text is not recorded here; it needs the screen and is part of the device recordings.")
                .write()
        }

    @Test
    fun ch06_originNeverSendsHeaders() =
        forEachSubject { subject, server ->
            val url = origin.script("/ch06-no-headers.mp4", Behavior.NoHeaders())
            val loopback = server.source(url)
            val reply = ChLoopbackClient.request(loopback, readTimeoutMs = OBSERVE_MS)
            recorder("CH-06", "origin never sends headers", subject)
                .output("loopback", reply.summary())
                .output("originRequests", origin.requests("/ch06-no-headers.mp4").size)
                .timing("untilLoopbackResponseEnded", reply.elapsedMs)
                .write()
        }

    @Test
    fun ch07_originStallsMidBody() =
        forEachSubject { subject, server ->
            val payload = body(2 * MIB, seed = 7)
            val url =
                origin.script(
                    "/ch07-stall.mp4",
                    Behavior.Stalls(payload, stallAfter = 256 * KIB, stallMs = 120_000),
                )
            val loopback = server.source(url)
            val reply = ChLoopbackClient.request(loopback, readTimeoutMs = OBSERVE_MS)
            recorder("CH-07", "origin stalls mid-body", subject)
                .input("objectBytes", payload.size)
                .input("originBehavior", "sends 256 KiB, then nothing for 120 s")
                .input("observedForMs", OBSERVE_MS)
                .output("loopback", reply.summary())
                .output("stillOpenWhenObservationEnded", !reply.closedByServer)
                .output("originRequests", origin.requests("/ch07-stall.mp4").size)
                .timing("untilLoopbackResponseEndedOrObservationEnded", reply.elapsedMs)
                .write()
        }

    @Test
    fun ch08_originIgnoresRangeOnResume() =
        forEachSubject { subject, server ->
            val payload = body(3 * MIB, seed = 8)
            val path = "/ch08-ignores-range.mp4"
            val url = origin.script(path, Behavior.IgnoresRangeOnResume(payload))
            // Waiting does not start a download (spec: "Wait for one download"); resolving does.
            server.source(url)
            val result = timed(OBSERVE_MS.toLong()) { server.downloadedFile(url) }
            val file = result.value
            recorder("CH-08", "origin ignores range on resume", subject)
                .input("objectBytes", payload.size)
                .input(
                    "originBehavior",
                    "first answer closes halfway; later answers are 200 with the whole body, whatever the Range",
                ).output("finishedFile", file != null)
                .output("finishedBytes", file?.length())
                .output("byteExact", file?.let { sha256(it.readBytes()) == sha256(payload) })
                .output("error", result.error)
                .output("originRequests", origin.requests(path).map { mapOf("range" to it.range, "atMs" to it.atMs) })
                .timing("untilWaitReturned", result.elapsedMs)
                .write()
        }

    @Test
    fun ch10_rateLimitedWithRetryAfter() = rateLimited(retryAfterSeconds = 7)

    @Test
    fun ch10_rateLimitedWithoutRetryAfter() = rateLimited(retryAfterSeconds = null)

    private fun rateLimited(retryAfterSeconds: Int?) =
        forEachSubject { subject, server ->
            val path = "/ch10-429-${retryAfterSeconds ?: "none"}.mp4"
            val url = origin.script(path, Behavior.RateLimited(retryAfterSeconds))
            val loopback = server.source(url)
            val reply = ChLoopbackClient.request(loopback, readTimeoutMs = OBSERVE_MS)
            // Leave time for any retry the server makes on its own, then count origin requests.
            delay(RATE_LIMIT_QUIET_MS)
            recorder("CH-10", "rate limited, Retry-After ${retryAfterSeconds ?: "absent"}", subject)
                .input("retryAfterSeconds", retryAfterSeconds)
                .input("quietWindowMs", RATE_LIMIT_QUIET_MS)
                .output("loopback", reply.summary())
                .output("originRequests", origin.requests(path).map { it.atMs })
                .timing("untilLoopbackResponseEnded", reply.elapsedMs)
                .note(
                    "Server level only. The viewer countdown, reload count and jitter need the screen; they are recorded on the emulator in the player scenarios.",
                ).write()
        }

    @Test
    fun ch15_lowerCeilingEvictsLeastRecentlyUsed() =
        forEachSubject { subject, server ->
            server.setMaxCacheBytes(300L * MIB)
            val urls =
                (0 until 3).map {
                    origin.script(
                        "/ch15-lru-$it.mp4",
                        Behavior.Normal(body(MIB, seed = 150 + it)),
                    )
                }
            urls.forEach { finish(server, it) }
            val before = urls.map { server.cachedFile(it) != null }
            val sizeBefore = server.cacheSize()
            server.setMaxCacheBytes(2L * MIB + MIB / 2)
            recorder("CH-15", "lower ceiling, nothing watched", subject)
                .input("files", "three finished 1 MiB files, downloaded in order 0, 1, 2")
                .input("ceilingBefore", 300L * MIB)
                .input("ceilingAfter", 2L * MIB + MIB / 2)
                .output("cachedBefore", before)
                .output("cacheSizeBefore", sizeBefore)
                .output("cachedAfter", urls.map { server.cachedFile(it) != null })
                .output("cacheSizeAfter", server.cacheSize())
                .output("maxCacheBytesAfter", server.maxCacheBytes())
                .write()
        }

    @Test
    fun ch15_lowerCeilingKeepsWatched() =
        forEachSubject { subject, server ->
            server.setMaxCacheBytes(300L * MIB)
            val urls =
                (0 until 3).map {
                    origin.script(
                        "/ch15-watched-$it.mp4",
                        Behavior.Normal(
                            body(
                                MIB,
                                seed =
                                    155 + it,
                            ),
                        ),
                    )
                }
            urls.forEach { finish(server, it) }
            server.watch(urls[0])
            server.setMaxCacheBytes(MIB.toLong())
            val after = urls.map { server.cachedFile(it) != null }
            server.unwatch(urls[0])
            recorder("CH-15", "lower ceiling, oldest file watched", subject)
                .input("files", "three finished 1 MiB files, downloaded in order 0, 1, 2; file 0 watched")
                .input("ceilingAfter", MIB.toLong())
                .output("cachedAfter", after)
                .output("cacheSizeAfter", server.cacheSize())
                .write()
        }

    @Test
    fun ch16_loopbackProbes() =
        forEachSubject { subject, server ->
            val payload = body(256 * KIB, seed = 16)
            val url = origin.script("/ch16/probe-clip.mp4", Behavior.Normal(payload))
            val loopback = URI(server.source(url))
            val record = recorder("CH-16", "loopback probes", subject).output("sourceScheme", loopback.scheme)
            if (loopback.scheme != "http") {
                record.note("The first resolve did not return a loopback URL, so the probes could not run.").write()
                return@forEachSubject
            }
            val base = "http://${loopback.host}:${loopback.port}"
            val segments = loopback.rawPath.trim('/').split('/')

            fun path(parts: List<String>) = "$base/" + parts.joinToString("/")

            fun randomLike(segment: String) =
                UUID
                    .randomUUID()
                    .toString()
                    .replace(
                        "-",
                        "",
                    ).padEnd(segment.length, '0')
                    .take(segment.length.coerceAtLeast(1))

            val probes = linkedMapOf<String, ChLoopbackClient.Reply>()
            probes["valid GET"] = ChLoopbackClient.request(loopback.toString())
            probes["valid HEAD"] = ChLoopbackClient.request(loopback.toString(), method = "HEAD")
            probes["POST to valid stream"] = ChLoopbackClient.request(loopback.toString(), method = "POST")
            probes["lowercase get"] = ChLoopbackClient.request(loopback.toString(), method = "get")
            probes["first segment dropped"] = ChLoopbackClient.request(path(segments.drop(1).ifEmpty { listOf("") }))
            probes["first segment replaced"] =
                ChLoopbackClient.request(path(listOf(randomLike(segments.first())) + segments.drop(1)))
            probes["last segment replaced"] =
                ChLoopbackClient.request(path(segments.dropLast(1) + randomLike(segments.last())))
            probes["last segment guessed from public URL"] =
                ChLoopbackClient.request(path(segments.dropLast(1) + "probe-clip.mp4"))
            probes["public path on loopback"] = ChLoopbackClient.request("$base/ch16/probe-clip.mp4")
            probes["extra segment"] = ChLoopbackClient.request(path(segments + "extra"))
            probes["empty last segment"] = ChLoopbackClient.request(path(segments.dropLast(1) + ""))
            probes["foreign Host"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Host" to "example.com"))
            probes["localhost Host"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Host" to "localhost:${loopback.port}"))
            probes["LF-only line endings"] =
                ChLoopbackClient.request(
                    loopback.toString(),
                    raw = "GET ${loopback.rawPath} HTTP/1.1\nHost: ${loopback.host}:${loopback.port}\n\n".toByteArray(),
                )
            probes["request line exactly 8 KiB"] =
                ChLoopbackClient.request(loopback.toString(), raw = requestLine(loopback, 8 * KIB))
            probes["request line 8 KiB plus 1"] =
                ChLoopbackClient.request(loopback.toString(), raw = requestLine(loopback, 8 * KIB + 1))
            probes["64 header lines"] = ChLoopbackClient.request(loopback.toString(), headers = filler(63))
            probes["65 header lines"] = ChLoopbackClient.request(loopback.toString(), headers = filler(64))
            probes["not a request line"] =
                ChLoopbackClient.request(loopback.toString(), raw = "\u0016\u0003\u0001garbage\r\n\r\n".toByteArray())
            probes["range bytes=-0"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Range" to "bytes=-0"))
            probes["range past end"] =
                ChLoopbackClient.request(
                    loopback.toString(),
                    headers = listOf("Range" to "bytes=${payload.size + 10}-"),
                )
            probes["range end before start"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Range" to "bytes=500-100"))
            probes["range last 1024"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Range" to "bytes=-1024"))
            probes["range middle"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Range" to "bytes=100-199"))
            probes["two ranges"] =
                ChLoopbackClient.request(loopback.toString(), headers = listOf("Range" to "bytes=0-9,20-29"))

            record
                .input("objectBytes", payload.size)
                .output("pathSegmentCount", segments.size)
                .output("firstSegmentLength", segments.first().length)
                .output("probes", probes.mapValues { it.value.summary() })
                .output(
                    "lastRangeBytesMatch",
                    probes.getValue("range last 1024").body.contentEquals(
                        payload.copyOfRange(
                            payload.size - 1024,
                            payload.size,
                        ),
                    ),
                ).output(
                    "middleRangeBytesMatch",
                    probes.getValue("range middle").body.contentEquals(payload.copyOfRange(100, 200)),
                ).output(
                    "idleConnectionClosedAfterMs",
                    ChLoopbackClient.idleCloseMs(loopback.host, loopback.port, waitMs = 15_000),
                ).output("concurrentIdleConnections", concurrentIdle(loopback.host, loopback.port, count = 24))
                .output("nonLoopbackInterface", nonLoopbackConnect(loopback.port))
                .note("The token and id are not recorded. Only segment counts and lengths are.")
                .write()
        }

    /** Resolves [url] so it downloads, waits for the finished file, then clears its on-screen mark. */
    private suspend fun finish(
        server: ChServer,
        url: String,
    ) {
        server.source(url)
        server.downloadedFile(url)
        server.unwatch(url)
    }

    /** For each of [count] connections opened at once and left idle: whether the server closed it within 2 s. */
    private fun concurrentIdle(
        host: String,
        port: Int,
        count: Int,
    ): Map<String, Int> {
        val pool = Executors.newFixedThreadPool(count)
        try {
            val results =
                (0 until count).map {
                    pool.submit<Long?> {
                        ChLoopbackClient.idleCloseMs(
                            host,
                            port,
                            waitMs = 2_000,
                        )
                    }
                }
            val closed = results.count { runCatching { it.get(10, TimeUnit.SECONDS) }.getOrNull() != null }
            return mapOf("opened" to count, "closedWithin2s" to closed, "stillOpenAfter2s" to count - closed)
        } finally {
            pool.shutdownNow()
        }
    }

    /** Whether the loopback port accepts a connection on the device's first non-loopback IPv4 address. */
    private fun nonLoopbackConnect(port: Int): Map<String, Any?> {
        val address =
            NetworkInterface
                .getNetworkInterfaces()
                .toList()
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?: return mapOf("tested" to false, "reason" to "no non-loopback IPv4 address")
        val accepted = runCatching { Socket().use { it.connect(InetSocketAddress(address, port), 2_000) } }.isSuccess
        return mapOf("tested" to true, "accepted" to accepted)
    }

    private fun requestLine(
        loopback: URI,
        length: Int,
    ): ByteArray {
        val prefix = "GET ${loopback.rawPath}?pad="
        val suffix = " HTTP/1.1"
        val pad = "a".repeat((length - prefix.length - suffix.length).coerceAtLeast(0))
        return "$prefix$pad$suffix\r\nHost: ${loopback.host}:${loopback.port}\r\n\r\n".toByteArray()
    }

    /** [count] filler headers; with the Host header the request has [count] + 1 header lines. */
    private fun filler(count: Int) = (1..count).map { "X-Filler-$it" to "x" }

    /** Milliseconds between the first and last origin request for [path], or 0 with one request. */
    private fun retryWindow(path: String): Long {
        val times = origin.requests(path).map { it.atMs }
        return if (times.size < 2) 0 else times.last() - times.first()
    }

    private companion object {
        const val OBSERVE_MS = 30_000
        const val RATE_LIMIT_QUIET_MS = 15_000L
    }
}
