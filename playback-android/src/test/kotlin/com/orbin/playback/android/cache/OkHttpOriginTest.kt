package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class OkHttpOriginTest {
    private val server = MockWebServer()
    private val origin = OkHttpOrigin(OkHttpClient(), Dispatchers.IO)

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.shutdown()

    private fun url() = server.url("/v/clip.mp4").toString()

    private suspend fun OriginResponse.readAll(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        while (true) {
            val n = body.read(buffer, 0, buffer.size)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    @Test
    fun aWholeObjectAsksForNoRangeAndReportsItsLengthAndType() =
        runBlocking {
            server.enqueue(MockResponse().setBody(Buffer().write(media(5_000))).setHeader("Content-Type", "video/mp4"))

            origin.open(url(), 0).use { response ->
                assertThat(response.status).isEqualTo(200)
                assertThat(response.totalLength).isEqualTo(5_000)
                assertThat(response.bodyStart).isEqualTo(0)
                assertThat(response.contentType).isEqualTo("video/mp4")
                assertThat(response.readAll()).isEqualTo(media(5_000))
            }
            assertThat(server.takeRequest().getHeader("Range")).isNull()
        }

    @Test
    fun aResumeAsksForTheRestAndReadsTheTotalFromContentRange() =
        runBlocking {
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes 1000-4999/5000")
                    .setBody(Buffer().write(media(5_000).copyOfRange(1_000, 5_000))),
            )

            origin.open(url(), 1_000).use { response ->
                assertThat(response.status).isEqualTo(206)
                assertThat(response.totalLength).isEqualTo(5_000)
                assertThat(response.bodyStart).isEqualTo(1_000)
                assertThat(response.readAll()).hasLength(4_000)
            }
            assertThat(server.takeRequest().getHeader("Range")).isEqualTo("bytes=1000-")
        }

    @Test
    fun anOriginThatIgnoresTheRangeIsReportedAsAWholeBodyFromZero() =
        runBlocking {
            server.enqueue(MockResponse().setBody(Buffer().write(media(5_000))))
            origin.open(url(), 1_000).use { response ->
                assertThat(response.status).isEqualTo(200)
                assertThat(response.bodyStart).isEqualTo(0)
                assertThat(response.totalLength).isEqualTo(5_000)
            }
        }

    @Test
    fun aChunkedBodyHasNoLength() =
        runBlocking {
            server.enqueue(MockResponse().setChunkedBody(Buffer().write(media(5_000)), 1_000))
            origin.open(url(), 0).use { response ->
                assertThat(response.totalLength).isNull()
                assertThat(response.readAll()).isEqualTo(media(5_000))
            }
        }

    @Test
    fun a429CarriesItsRetryAfter() =
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "30"))
            origin.open(url(), 0).use { response ->
                assertThat(response.status).isEqualTo(429)
                assertThat(response.retryAfter).isEqualTo("30")
            }
        }

    @Test
    fun aRefusedConnectionIsAnIOException() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertThrows(IOException::class.java) { runBlocking { origin.open(url(), 0) } }
    }

    @Test
    fun theTotalIsReadOnlyFromAWellFormedContentRange() {
        assertThat(OkHttpOrigin.totalFromContentRange("bytes 0-99/1234")).isEqualTo(1_234)
        assertThat(OkHttpOrigin.totalFromContentRange("bytes 0-99/*")).isNull()
        assertThat(OkHttpOrigin.totalFromContentRange("bytes 0-99")).isNull()
        assertThat(OkHttpOrigin.totalFromContentRange("bytes 0-99/-5")).isNull()
        assertThat(OkHttpOrigin.totalFromContentRange(null)).isNull()
    }
}
