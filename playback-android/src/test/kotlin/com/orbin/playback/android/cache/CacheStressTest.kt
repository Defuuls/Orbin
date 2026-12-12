package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.random.Random

/**
 * A seeded random sequence of everything a reader and the app can do to the cache, checking the
 * spec's invariants after every step. A failure names the seed and the step, so it can be replayed.
 */
class CacheStressTest {
    private val urls = (1..6).map { "https://cdn.example/s/$it.mp4" }

    @Test
    fun theSchedulingAndStorageInvariantsHoldUnderRandomUse() {
        for (seed in SEEDS) run(seed)
    }

    private fun run(seed: Int) =
        cacheTest {
            val random = Random(seed)
            urls.forEachIndexed { i, url ->
                origin.serve(
                    url,
                    FakeOrigin.Script(
                        media(20_000 + i * 7_000),
                        chunkBytes = 4_000,
                        readDelayMs = 5,
                        earlyCloses = if (i % 3 == 0) 1 else 0,
                        closeAfterBytes = 8_000,
                        chunked = i == 4,
                    ),
                )
            }
            val cache = cache(ceiling = 60_000)
            val watched = HashMap<String, Int>()
            val log = mutableListOf<String>()

            repeat(STEPS) { step ->
                val url = urls[random.nextInt(urls.size)]
                val action = act(cache, random, url, watched)
                log += action
                advance(0)
                check(cache, "seed $seed, step $step (${log.takeLast(3)})")
            }

            idle()
            val counts = cache.schedulerCounts()
            val where = "seed $seed at the end"
            assertWithMessage("$where: no download left running").that(counts.foregroundBusy).isFalse()
            assertWithMessage("$where: no incomplete file outlives its download")
                .that(files().filter { it.endsWith(CacheNames.PART_SUFFIX) })
                .isEmpty()
            val finishedOnDisk = folder.listFiles().orEmpty().filter { CacheNames.keyOfFinished(it.name) != null }
            assertWithMessage("$where: usage counts exactly the finished files")
                .that(cache.usageBytes())
                .isEqualTo(finishedOnDisk.sumOf { it.length() })
            val kept = counts.keptKeys
            val unkept = finishedOnDisk.filter { CacheNames.keyOfFinished(it.name) !in kept }.sumOf { it.length() }
            assertWithMessage(
                "$where: what is not kept open fits the ceiling",
            ).that(unkept).isAtMost(cache.ceilingBytes)
        }

    /** One random thing a reader or the app does. Returns what it did, for the failure message. */
    private suspend fun CacheHarness.act(
        cache: VideoCache,
        random: Random,
        url: String,
        watched: HashMap<String, Int>,
    ): String =
        when (random.nextInt(10)) {
            0, 1 -> {
                cache.watch(url)
                watched.merge(url, 1, Int::plus)
                "watch $url"
            }
            2 -> {
                if ((watched[url] ?: 0) > 0) {
                    cache.unwatch(url)
                    watched.computeIfPresent(url) { _, n -> (n - 1).takeIf { it > 0 } }
                }
                "unwatch $url"
            }
            3, 4 -> {
                cache.prefetch(url)
                "prefetch $url"
            }
            5 -> {
                cache.resolve(url)
                watched.merge(url, 1, Int::plus)
                "resolve $url"
            }
            6 -> {
                cache.setCeilingBytes(random.nextLong(0, 120_000))
                "ceiling ${cache.ceilingBytes}"
            }
            7 -> {
                when (random.nextInt(4)) {
                    0 -> cache.clearFinished()
                    1 -> cache.purgeNotOnScreen()
                    2 -> cache.drop(url)
                    else -> cache.cancelServerRetries(url)
                }
                "maintenance on $url"
            }
            else -> {
                advance(random.nextLong(1, 400))
                "advance"
            }
        }

    private suspend fun CacheHarness.check(
        cache: VideoCache,
        where: String,
    ) {
        val counts = cache.schedulerCounts()
        assertWithMessage("$where: at most two background downloads run")
            .that(counts.backgroundRunning)
            .isAtMost(VideoCache.MAX_BACKGROUND_RUNNING)
        if (counts.foregroundBusy) {
            assertWithMessage("$where: background pauses while a watched download is unfinished")
                .that(counts.backgroundRunning)
                .isEqualTo(0)
        }
        assertWithMessage("$where: at most six wait to start")
            .that(counts.backgroundWaiting)
            .isAtMost(VideoCache.MAX_BACKGROUND_WAITING)
        val finishedUsage = cache.usageBytes()
        val onDisk =
            folder
                .listFiles()
                .orEmpty()
                .filter {
                    CacheNames.keyOfFinished(
                        it.name,
                    ) != null
                }.sumOf { it.length() }
        assertWithMessage("$where: usage never counts incomplete files").that(finishedUsage).isAtMost(onDisk)
    }

    private companion object {
        val SEEDS = listOf(1, 2, 3, 7, 42, 1_234, 9_999, 20_261_212)
        const val STEPS = 150
    }
}
