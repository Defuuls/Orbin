package com.orbin.playback.android.cache

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files

/** A cache on a real temporary folder, a scripted origin, and virtual time for every wait. */
@OptIn(ExperimentalCoroutinesApi::class)
class CacheHarness(
    val test: TestScope,
    val folder: File,
) {
    val origin = FakeOrigin()
    var storage: CacheStorage = CacheStorage.Files
    private val made = mutableListOf<VideoCache>()

    fun cache(ceiling: Long = VideoCache.DEFAULT_CEILING_BYTES): VideoCache =
        VideoCache(
            folder = folder,
            origin = origin,
            io = StandardTestDispatcher(test.testScheduler),
            initialCeilingBytes = ceiling,
            storage = storage,
            wallClockMs = { EPOCH_MS + test.testScheduler.currentTime },
            monotonicMs = { test.testScheduler.currentTime },
        ).also { made += it }

    fun idle() = test.advanceUntilIdle()

    fun advance(ms: Long) {
        test.advanceTimeBy(ms)
        test.runCurrent()
    }

    fun files(): List<String> =
        folder
            .listFiles()
            .orEmpty()
            .map { it.name }
            .sorted()

    suspend fun shutdownAll() = made.forEach { it.shutdown() }

    companion object {
        const val EPOCH_MS = 1_700_000_000_000L
    }
}

fun cacheTest(body: suspend CacheHarness.() -> Unit) =
    runTest {
        val folder = Files.createTempDirectory("video-cache").toFile()
        val harness = CacheHarness(this, folder)
        try {
            harness.body()
        } finally {
            harness.shutdownAll()
            folder.deleteRecursively()
        }
    }
