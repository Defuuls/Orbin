package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import org.junit.Test
import java.io.File
import java.io.IOException

class VideoCacheTest {
    private val clip = "https://cdn.example/v/clip.mp4"
    private val other = "https://cdn.example/v/other.webm"

    // Resolving.

    @Test
    fun aSourceThatIsNotHttpIsOpenedAsGiven() =
        cacheTest {
            val cache = cache()
            assertThat(cache.resolve("file:///sdcard/a.mp4")).isEqualTo(Resolution.AsGiven("file:///sdcard/a.mp4"))
            assertThat(cache.resolve("content://media/1")).isEqualTo(Resolution.AsGiven("content://media/1"))
            idle()
            assertThat(origin.requests).isEmpty()
        }

    @Test
    fun theFirstResolveStreamsAndALaterOneUsesTheFinishedFileWithoutTheOrigin() =
        cacheTest {
            origin.serve(clip, media(100_000))
            val cache = cache()

            assertThat(cache.resolve(clip)).isEqualTo(Resolution.Stream(CacheNames.key(clip)))
            idle()
            assertThat(origin.requestsFor(clip)).hasSize(1)

            val again = cache.resolve(clip)
            assertThat(again).isInstanceOf(Resolution.Finished::class.java)
            val file = (again as Resolution.Finished).file
            assertThat(file.readBytes()).isEqualTo(media(100_000))
            idle()
            assertThat(origin.requestsFor(clip)).hasSize(1)
        }

    @Test
    fun resolvingAFinishedFileUpdatesItsLastUsedTime() =
        cacheTest {
            origin.serve(clip, media(1_000))
            val cache = cache()
            cache.resolve(clip)
            idle()
            val file = cache.cachedFile(clip)!!
            val before = file.lastModified()

            advance(60_000)
            cache.resolve(clip)
            idle()

            assertThat(file.lastModified()).isGreaterThan(before)
        }

    // Prefetch.

    @Test
    fun t9_aPrefetchOfAFileUriDoesNothingAndAnHttpsPrefetchFinishesWithoutAPlayer() =
        cacheTest {
            origin.serve(clip, media(50_000))
            val cache = cache()

            cache.prefetch("file:///sdcard/local.mp4")
            idle()
            assertThat(origin.requests).isEmpty()
            assertThat(cache.usageBytes()).isEqualTo(0)

            cache.prefetch(clip)
            idle()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(media(50_000))
        }

    @Test
    fun aPrefetchOfSomethingFinishedOrKnownDoesNothing() =
        cacheTest {
            origin.serve(clip, media(1_000))
            val cache = cache()
            cache.prefetch(clip)
            cache.prefetch(clip)
            idle()
            cache.prefetch(clip)
            idle()
            assertThat(origin.requestsFor(clip)).hasSize(1)
        }

    // Scheduling.

    @Test
    fun t24_sevenWaitingPrefetchesLeaveAtMostSixQueued() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), stallAfterBytes = 100))
            val prefetched = (1..7).map { "https://cdn.example/p/$it.mp4" }
            prefetched.forEach { origin.serve(it, media(1_000)) }
            val cache = cache()
            cache.watch(clip)
            idle()

            prefetched.forEach { cache.prefetch(it) }
            idle()
            assertThat(prefetched.flatMap(origin::requestsFor)).isEmpty()

            origin.release()
            idle()
            val cached = prefetched.filter { cache.cachedFile(it) != null }
            assertThat(cached).hasSize(6)
            assertThat(cached).doesNotContain(prefetched.first())
        }

    @Test
    fun t24_backgroundWorkDoesNotRunAheadOfAWatchedDownload() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), stallAfterBytes = 100))
            origin.serve(other, media(1_000))
            val cache = cache()
            cache.watch(clip)
            cache.prefetch(other)
            idle()

            assertThat(origin.requestsFor(other)).isEmpty()
            assertThat(cache.cachedFile(other)).isNull()
            origin.release()
            idle()
            assertThat(cache.cachedFile(other)).isNotNull()
        }

    @Test
    fun t24_withNothingWatchedAtMostTwoBackgroundDownloadsRun() =
        cacheTest {
            val urls = (1..4).map { "https://cdn.example/b/$it.mp4" }
            urls.forEach { origin.serve(it, FakeOrigin.Script(media(10_000), stallAfterBytes = 100)) }
            val cache = cache()
            urls.forEach { cache.prefetch(it) }
            idle()

            assertThat(origin.requests.map { it.url }.distinct()).hasSize(2)
            origin.release()
            idle()
            urls.forEach { assertThat(cache.cachedFile(it)).isNotNull() }
        }

    @Test
    fun aBackgroundDownloadThatBecomesWatchedRunsEvenWhileAnotherIsWatched() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), stallAfterBytes = 100))
            origin.serve(other, media(1_000))
            val cache = cache()
            cache.watch(clip)
            cache.prefetch(other)
            idle()
            assertThat(cache.cachedFile(other)).isNull()

            cache.watch(other)
            idle()
            assertThat(cache.cachedFile(other)).isNotNull()
        }

    // Ceiling.

    @Test
    fun t20_loweringTheCeilingDeletesTheLeastRecentlyUsedFirstAndKeepsANewerOneThatFits() =
        cacheTest {
            val old = "https://cdn.example/old.mp4"
            val newer = "https://cdn.example/newer.mp4"
            origin.serve(old, media(4_000))
            origin.serve(newer, media(4_000))
            val cache = cache(ceiling = 100_000)
            cache.prefetch(old)
            idle()
            advance(1_000)
            cache.prefetch(newer)
            idle()

            cache.setCeilingBytes(5_000)

            assertThat(cache.cachedFile(old)).isNull()
            assertThat(cache.cachedFile(newer)).isNotNull()
            assertThat(cache.usageBytes()).isEqualTo(4_000)
            assertThat(cache.ceilingBytes).isEqualTo(5_000)
        }

    @Test
    fun ch15_lruEvictionKeepsWhatIsOnScreenEvenAboveTheCeiling() =
        cacheTest {
            val watchedOld = "https://cdn.example/watched.mp4"
            origin.serve(watchedOld, media(4_000))
            origin.serve(other, media(4_000))
            val cache = cache(ceiling = 100_000)
            cache.watch(watchedOld)
            idle()
            advance(1_000)
            cache.prefetch(other)
            idle()

            cache.setCeilingBytes(1_000)

            assertThat(cache.cachedFile(watchedOld)).isNotNull()
            assertThat(cache.cachedFile(other)).isNull()
            assertThat(cache.usageBytes()).isEqualTo(4_000)
        }

    @Test
    fun aNegativeCeilingIsStoredAsZeroAndZeroKeepsOnlyWhatIsOpen() =
        cacheTest {
            origin.serve(clip, media(2_000))
            val cache = cache()
            cache.setCeilingBytes(-5)
            assertThat(cache.ceilingBytes).isEqualTo(0)

            cache.watch(clip)
            idle()
            assertThat(cache.cachedFile(clip)).isNotNull()

            cache.unwatch(clip)
            idle()
            assertThat(cache.cachedFile(clip)).isNull()
            assertThat(cache.usageBytes()).isEqualTo(0)
        }

    @Test
    fun theDefaultCeilingAndChoicesAreTheSpecsOnes() {
        assertThat(VideoCache.DEFAULT_CEILING_BYTES).isEqualTo(300L * 1024 * 1024)
        assertThat(VideoCache.CEILING_CHOICES_MB).containsExactly(100, 300, 500, 1024).inOrder()
        assertThat(VideoCache.MAX_BACKGROUND_RUNNING).isEqualTo(2)
        assertThat(VideoCache.MAX_BACKGROUND_WAITING).isEqualTo(6)
    }

    @Test
    fun t23_anObjectLargerThanTheCeilingLeavesNoFinishedAndNoIncompleteFile() =
        cacheTest {
            origin.serve(clip, media(20_000))
            origin.serve(other, FakeOrigin.Script(media(20_000), chunked = true))
            val cache = cache(ceiling = 10_000)

            cache.watch(clip)
            cache.watch(other)
            idle()

            assertThat(cache.cachedFile(clip)).isNull()
            assertThat(cache.cachedFile(other)).isNull()
            assertThat(files()).isEmpty()
        }

    // Clear, purge, drop.

    @Test
    fun t20_clearingFinishedFilesReportsZeroAndLeavesAnActiveDownloadRunning() =
        cacheTest {
            origin.serve(clip, media(3_000))
            origin.serve(other, FakeOrigin.Script(media(10_000), stallAfterBytes = 100))
            val cache = cache()
            cache.prefetch(clip)
            idle()
            cache.watch(other)
            idle()

            cache.clearFinished()

            assertThat(cache.usageBytes()).isEqualTo(0)
            assertThat(cache.cachedFile(clip)).isNull()
            assertThat(cache.progressOf(clip).value).isNull()
            origin.release()
            idle()
            assertThat(cache.cachedFile(other)).isNotNull()
        }

    @Test
    fun t20_purgeKeepsTheWatchedFileDropsTheUnwatchedOneAndAPrefetchInProgress() =
        cacheTest {
            val unwatched = "https://cdn.example/unwatched.mp4"
            val inProgress = "https://cdn.example/progress.mp4"
            origin.serve(clip, media(3_000))
            origin.serve(unwatched, media(3_000))
            origin.serve(inProgress, FakeOrigin.Script(media(100_000), stallAfterBytes = 50_000))
            val cache = cache()
            cache.watch(clip)
            cache.prefetch(unwatched)
            idle()
            cache.prefetch(inProgress)
            idle()
            File(folder, "stray.txt").writeText("left by something else")

            cache.purgeNotOnScreen()
            origin.release()
            idle()

            assertThat(cache.cachedFile(clip)).isNotNull()
            assertThat(cache.cachedFile(unwatched)).isNull()
            assertThat(cache.cachedFile(inProgress)).isNull()
            val key = CacheNames.key(clip)
            assertThat(files().all { it.startsWith(key) }).isTrue()
        }

    @Test
    fun purgingAnEmptyFolderSucceeds() =
        cacheTest {
            val cache = cache()
            cache.purgeNotOnScreen()
            assertThat(files()).isEmpty()
        }

    @Test
    fun dropDeletesTheFilesAndClearsProgress() =
        cacheTest {
            origin.serve(clip, media(3_000))
            val cache = cache()
            cache.prefetch(clip)
            idle()
            assertThat(cache.progressOf(clip).value).isEqualTo(1f)

            cache.drop(clip)

            assertThat(cache.cachedFile(clip)).isNull()
            assertThat(files()).isEmpty()
            assertThat(cache.progressOf(clip).value).isNull()
        }

    @Test
    fun dropCancelsADownloadInProgress() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 50_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(files()).isNotEmpty()

            cache.drop(clip)
            origin.release()
            idle()

            assertThat(files()).isEmpty()
        }

    // Waiting.

    @Test
    fun t25_aWaitOnAFailedDownloadReturnsNothing() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), status = 404))
            val cache = cache()
            cache.watch(clip)
            val wait = test.async { cache.awaitDownload(clip) }
            idle()
            assertThat(wait.await()).isNull()
        }

    @Test
    fun t25_reportedSizeIgnoresIncompleteFiles() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 60_000))
            val cache = cache()
            cache.watch(clip)
            idle()

            assertThat(folder.listFiles()!!.sumOf { it.length() }).isAtLeast(60_000L)
            assertThat(cache.usageBytes()).isEqualTo(0)
            origin.release()
            idle()
        }

    @Test
    fun aWaitReturnsTheFinishedFileAndKeepsTheDownloadOnScreenMeanwhile() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), stallAfterBytes = 100))
            origin.serve(other, media(1_000))
            val cache = cache()
            cache.prefetch(clip)
            idle()
            val wait = test.async { cache.awaitDownload(clip) }
            idle()
            // Awaited counts as on screen, so other background work pauses behind it.
            cache.prefetch(other)
            idle()
            assertThat(origin.requestsFor(other)).isEmpty()

            origin.release()
            idle()
            assertThat(wait.await()?.readBytes()).isEqualTo(media(10_000))
        }

    @Test
    fun aWaitWithNoActiveDownloadReturnsTheFinishedFileOrNothing() =
        cacheTest {
            origin.serve(clip, media(1_000))
            val cache = cache()
            assertThat(cache.awaitDownload(clip)).isNull()
            cache.prefetch(clip)
            idle()
            assertThat(cache.awaitDownload(clip)).isNotNull()
        }

    // Progress.

    @Test
    fun progressIsUnknownUntilTheLengthIsKnownThenAFractionThenComplete() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 50_000))
            val cache = cache()
            assertThat(cache.progressOf(clip).value).isNull()
            assertThat(cache.loadedOf(clip).value).isEmpty()

            cache.watch(clip)
            idle()
            assertThat(cache.progressOf(clip).value).isWithin(0.001f).of(0.5f)
            assertThat(cache.loadedOf(clip).value).containsExactly(0f to 0.5f)

            origin.release()
            idle()
            assertThat(cache.progressOf(clip).value).isEqualTo(1f)
            assertThat(cache.loadedOf(clip).value).containsExactly(0f to 1f)
        }

    @Test
    fun progressOfAChunkedBodyStaysUnknownUntilItFinishes() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), chunked = true, stallAfterBytes = 50_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(cache.progressOf(clip).value).isNull()
            origin.release()
            idle()
            assertThat(cache.progressOf(clip).value).isEqualTo(1f)
        }

    @Test
    fun progressIsPublishedAtMostEveryHundredMillisecondsOrOnePercent() =
        cacheTest {
            // 1 MB in 1 KiB reads, one every millisecond: about 1,000 chunks over about one second.
            origin.serve(clip, FakeOrigin.Script(media(1_000_000), chunkBytes = 1_000, readDelayMs = 1))
            val cache = cache()
            val seen = mutableListOf<Float?>()
            val collector = test.backgroundScope.async { cache.progressOf(clip).collect { seen += it } }
            cache.watch(clip)
            idle()
            collector.cancel()

            assertThat(cache.progressOf(clip).value).isEqualTo(1f)
            // About one second at 100 ms or 1% each: never one update per chunk (about 1,000).
            assertThat(seen.size).isAtMost(110)
            assertThat(seen.size).isAtLeast(10)
        }

    // Failures.

    @Test
    fun aDiskThatFillsFailsTheDownloadAndRemovesItsIncompleteFile() =
        cacheTest {
            storage = fullAfter(bytes = 30_000)
            origin.serve(clip, media(100_000))
            val cache = cache()
            cache.watch(clip)
            val wait = test.async { cache.awaitDownload(clip) }
            idle()

            assertThat(wait.await()).isNull()
            assertThat(files()).isEmpty()
            assertThat(cache.usageBytes()).isEqualTo(0)
        }

    @Test
    fun aDownloadThatFailedIsStartedFreshByTheNextResolve() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(1_000), connectFailures = 5))
            val cache = cache()
            cache.resolve(clip)
            idle()
            assertThat(cache.cachedFile(clip)).isNull()

            cache.resolve(clip)
            idle()
            assertThat(cache.cachedFile(clip)).isNotNull()
        }

    @Test
    fun retryCancelsTheDownloadInFlightAndTheNextResolveIsOneFreshRequestFromTheStart() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(10_000), earlyCloses = 1, closeAfterBytes = 2_000))
            val cache = cache()
            cache.resolve(clip)
            // The first attempt closed early; the server is waiting to retry.
            advance(10)
            assertThat(origin.requestsFor(clip)).hasSize(1)

            cache.cancelServerRetries(clip)
            cache.resolve(clip)
            idle()

            assertThat(origin.requestsFor(clip).map { it.from }).containsExactly(0L, 0L).inOrder()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(media(10_000))
        }

    // After the process dies.

    @Test
    fun leftoverIncompleteFilesAreDeletedAtLaunchAndNeverCounted() =
        cacheTest {
            val key = CacheNames.key(clip)
            File(folder, "$key.mp4.part").writeBytes(media(5_000))
            File(folder, "$key.mp4.meta.tmp").writeText("5000\n")

            val cache = cache()

            assertThat(cache.usageBytes()).isEqualTo(0)
            assertThat(files()).isEmpty()
        }

    @Test
    fun finishedFilesSurviveARestartWithTheirType() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(2_000), contentType = "video/webm"))
            val first = cache()
            first.prefetch(clip)
            idle()
            first.shutdown()

            val second = cache()
            assertThat(second.usageBytes()).isEqualTo(2_000)
            val source = second.open(CacheNames.key(clip)) as CacheSource.Finished
            assertThat(source.contentType).isEqualTo("video/webm")
            assertThat(source.length).isEqualTo(2_000)
            assertThat(second.resolve(clip)).isInstanceOf(Resolution.Finished::class.java)
        }

    @Test
    fun aTruncatedOrUndocumentedFinishedFileIsDiscardedAtLaunch() =
        cacheTest {
            origin.serve(clip, media(2_000))
            origin.serve(other, media(2_000))
            val first = cache()
            first.prefetch(clip)
            first.prefetch(other)
            idle()
            first.shutdown()
            val truncated = CacheNames.finished(folder, clip)
            truncated.writeBytes(media(1_000))
            CacheNames.meta(CacheNames.finished(folder, other)).delete()

            val second = cache()

            assertThat(second.usageBytes()).isEqualTo(0)
            assertThat(files()).isEmpty()
        }

    @Test
    fun aMetaWithoutItsFileIsTidiedAndStraysAreLeftForPurge() =
        cacheTest {
            val key = CacheNames.key(clip)
            File(folder, "$key.mp4.meta").writeText("10\nvideo/mp4\n")
            File(folder, "stray.dat").writeText("x")

            val cache = cache()
            cache.usageBytes()

            assertThat(files()).containsExactly("stray.dat")
        }

    @Test
    fun aResolveBeforeTheIndexLoadsStreamsAndDoesNotFetchAFileAlreadyOnDisk() =
        cacheTest {
            origin.serve(clip, media(2_000))
            val first = cache()
            first.prefetch(clip)
            idle()
            first.shutdown()

            val second = cache()
            // The index has not loaded yet: the snapshot is empty, so this streams.
            assertThat(second.resolve(clip)).isInstanceOf(Resolution.Stream::class.java)
            idle()

            assertThat(origin.requestsFor(clip)).hasSize(1)
            assertThat(second.open(CacheNames.key(clip))).isInstanceOf(CacheSource.Finished::class.java)
        }

    // Serving.

    @Test
    fun anUnknownKeyIsNotServed() =
        cacheTest {
            assertThat(cache().open("0".repeat(64))).isNull()
        }

    @Test
    fun aFinishedFileDeletedBehindTheCachesBackIsForgotten() =
        cacheTest {
            origin.serve(clip, media(2_000))
            val cache = cache()
            cache.prefetch(clip)
            idle()
            CacheNames.finished(folder, clip).delete()

            assertThat(cache.open(CacheNames.key(clip))).isNull()
            assertThat(cache.usageBytes()).isEqualTo(0)
        }

    @Test
    fun shutdownCancelsDownloads() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 1_000))
            val cache = cache()
            cache.watch(clip)
            idle()

            cache.shutdown()
            idle()

            assertThat(files()).isEmpty()
        }

    private fun fullAfter(bytes: Long): CacheStorage =
        CacheStorage { file ->
            val real = CacheStorage.Files.openPart(file)
            object : PartFile by real {
                override fun write(
                    position: Long,
                    buffer: ByteArray,
                    offset: Int,
                    length: Int,
                ) {
                    if (position + length > bytes) throw IOException("No space left on device")
                    real.write(position, buffer, offset, length)
                }
            }
        }
}
