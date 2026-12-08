package com.orbin.media.video

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class SpecStorageAcceptanceTest {
    @Test
    fun `acceptance 29 a prefix warm is at most 1 MB and plain HTTP is refused`() {
        val cache = VideoPrefixCache()
        val tooBig = ByteArray(VideoPrefixCache.MAX_PREFIX_BYTES + 1)
        assertThat(cache.put("https://cdn.example/a.mp4", tooBig, tooBig.size.toLong(), emptyMap())).isFalse()
        val job =
            runBlocking {
                VideoPreloader(OkHttpClient(), cache).prefetch("http://example.com/a.mp4", this)
            }
        assertThat(job).isNull()
        assertThat(cache.get("https://cdn.example/a.mp4")).isNull()
        assertThat(VideoPrefixCache.MAX_PREFIX_BYTES).isEqualTo(1024 * 1024)
    }

    @Test
    fun `acceptance 9 a file prefetch does nothing and an https prefetch can finish on disk`() {
        val origin = MockWebServer()
        origin.enqueue(MockResponse().setBody("prefetched-bytes"))
        origin.start()
        val root = Files.createTempDirectory("prefetch").toFile()
        val server = VideoServer(root, OkHttpClient.Builder().retryOnConnectionFailure(false).build())
        try {
            val remote = origin.url("/next.mp4").toString()
            runBlocking { server.prefetch(remote) }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
            var file: File? = null
            while (System.nanoTime() < deadline && file == null) {
                file = runBlocking { server.cachedFile(remote) }
                if (file == null) Thread.sleep(20)
            }
            assertThat(file).isNotNull()
            assertThat(file!!.readBytes()).isEqualTo("prefetched-bytes".toByteArray())
            val before = origin.requestCount
            runBlocking { server.prefetch("file:///tmp/local.mp4") }
            Thread.sleep(50)
            assertThat(origin.requestCount).isEqualTo(before)
        } finally {
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }

    @Test
    fun `acceptance 44 startup deletes incomplete downloads`() {
        val origin = MockWebServer()
        origin.enqueue(MockResponse().setBody("x"))
        origin.start()
        val root = Files.createTempDirectory("partials").toFile()
        val partial = File(root, "partial")
        partial.mkdirs()
        val leftover = File(partial, "killed.part")
        leftover.writeBytes(byteArrayOf(9, 9, 9))
        val server = VideoServer(root, OkHttpClient())
        try {
            runBlocking { server.source(origin.url("/a.mp4").toString()) }
            assertThat(leftover.exists()).isFalse()
        } finally {
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }

    @Test
    fun `acceptance 45 a download with no free space fails and leaves no partial`() {
        val origin = MockWebServer()
        origin.enqueue(MockResponse().setBody("needs-space"))
        origin.start()
        val root = Files.createTempDirectory("full-disk").toFile()
        val server = VideoServer(root, OkHttpClient(), freeBytes = { 0L }, nowMs = { 0L })
        try {
            val remote = origin.url("/full.mp4").toString()
            val loopback = runBlocking { server.source(remote) }
            val response =
                OkHttpClient
                    .Builder()
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build()
                    .newCall(
                        okhttp3.Request
                            .Builder()
                            .url(loopback)
                            .build(),
                    ).execute()
            response.close()
            assertThat(runBlocking { server.cachedFile(remote) }).isNull()
            assertThat(runBlocking { server.cacheSize() }).isEqualTo(0L)
            assertThat(File(root, "partial").listFiles().orEmpty().filter { it.length() > 0L }).isEmpty()
        } finally {
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }

    @Test
    fun `acceptance 37 purge keeps only the video still on screen`() {
        val origin = MockWebServer()
        origin.enqueue(MockResponse().setBody("open-video"))
        origin.enqueue(MockResponse().setBody("background-video"))
        origin.start()
        val root = Files.createTempDirectory("lock").toFile()
        val server = VideoServer(root, OkHttpClient())
        try {
            val open = origin.url("/open.mp4").toString()
            val background = origin.url("/bg.mp4").toString()
            okhttp3
                .OkHttpClient()
                .newCall(
                    okhttp3.Request
                        .Builder()
                        .url(
                            runBlocking {
                                server.source(open)
                            },
                        ).build(),
                ).execute()
                .close()
            runBlocking { server.prefetch(background) }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
            while (System.nanoTime() < deadline &&
                runBlocking { server.cachedFile(background) } == null
            ) {
                Thread.sleep(20)
            }
            runBlocking { server.unwatch(background) }
            runBlocking { server.purgeUnwatched() }
            assertThat(runBlocking { server.cachedFile(open) }).isNotNull()
            assertThat(runBlocking { server.cachedFile(background) }).isNull()
        } finally {
            server.close()
            origin.shutdown()
            root.deleteRecursively()
        }
    }
}
