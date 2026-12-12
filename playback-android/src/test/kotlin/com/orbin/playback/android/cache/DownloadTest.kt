package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The fetch itself: retries, rate limits, ranges and readers, through the cache's public calls. */
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadTest {
    private val clip = "https://cdn.example/v/clip.webm"

    @Test
    fun theRetryLimitsAreTheSpecsOnes() {
        assertThat(ServerRetries.MAX_RETRIES).isEqualTo(4)
        assertThat(ServerRetries.waits.fold(Duration.ZERO, Duration::plus)).isAtMost(15.seconds)
        assertThat(ServerRetries.headersTimeout).isEqualTo(10.seconds)
    }

    @Test
    fun anEarlyCloseResumesFromTheStoredPrefixAndEndsByteExact() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(200_000), earlyCloses = 2, closeAfterBytes = 50_000))
            val cache = cache()
            cache.watch(clip)
            idle()

            assertThat(origin.requestsFor(clip).map { it.from }).containsExactly(0L, 50_000L, 100_000L).inOrder()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(media(200_000))
        }

    @Test
    fun earlyClosesStopAfterFourRetriesWithinFifteenSecondsOfWaiting() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(200_000), earlyCloses = 100, closeAfterBytes = 1_000))
            val cache = cache()
            cache.watch(clip)
            val wait = test.async { cache.awaitDownload(clip) }
            val started = test.testScheduler.currentTime
            idle()

            assertThat(wait.await()).isNull()
            assertThat(origin.requestsFor(clip)).hasSize(5)
            assertThat(test.testScheduler.currentTime - started).isAtMost(15_000)
            assertThat(files()).isEmpty()
        }

    @Test
    fun progressCanBeFollowedByAnotherAttemptInsideTheSameBudget() =
        cacheTest {
            // Each attempt makes progress and still closes early: the budget counts attempts, not progress.
            origin.serve(clip, FakeOrigin.Script(media(1_000_000), earlyCloses = 100, closeAfterBytes = 10_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(origin.requestsFor(clip)).hasSize(5)
        }

    @Test
    fun aConnectionFailureBeforeHeadersIsRetried() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(5_000), connectFailures = 2))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(cache.cachedFile(clip)).isNotNull()
            assertThat(origin.requestsFor(clip)).hasSize(3)
        }

    @Test
    fun aServerErrorIsRetriedButAClientErrorIsNot() =
        cacheTest {
            val gone = "https://cdn.example/gone.mp4"
            origin.serve(clip, FakeOrigin.Script(media(5_000), status = 503))
            origin.serve(gone, FakeOrigin.Script(media(5_000), status = 404))
            val cache = cache()
            cache.watch(clip)
            cache.watch(gone)
            idle()

            assertThat(origin.requestsFor(clip)).hasSize(5)
            assertThat(origin.requestsFor(gone)).hasSize(1)
        }

    @Test
    fun a429IsNotRetriedInsideTheServerAndCarriesItsRetryAfter() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(5_000), status = 429, retryAfter = "12", headerDelayMs = 100))
            val cache = cache()
            cache.watch(clip)
            runCurrentOnly()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            idle()

            assertThat(reader.state.value.failure).isEqualTo(DownloadFailure.RateLimited(12_000))
            assertThat(origin.requestsFor(clip)).hasSize(1)
            reader.close()
        }

    @Test
    fun anOriginThatNeverSendsHeadersEndsTheDownloadAfterTenSeconds() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(5_000), noHeaders = true))
            val cache = cache()
            cache.watch(clip)
            runCurrentOnly()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader

            advance(9_999)
            assertThat(reader.state.value.failure).isNull()
            advance(2)
            assertThat(reader.state.value.failure).isEqualTo(DownloadFailure.NoHeaders)
            assertThat(origin.requestsFor(clip)).hasSize(1)
            reader.close()
        }

    @Test
    fun t39_anOriginThatAnswers200ToARangedResumeStillLeavesAByteExactFile() =
        cacheTest {
            origin.serve(
                clip,
                FakeOrigin.Script(
                    media(300_000),
                    earlyCloses = 1,
                    closeAfterBytes = 70_000,
                    ignoreRangeOnResume = true,
                ),
            )
            val cache = cache()
            cache.watch(clip)
            idle()

            assertThat(origin.requestsFor(clip).map { it.from }).containsExactly(0L, 70_000L).inOrder()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(media(300_000))
        }

    @Test
    fun aChunkedBodyFinishesAtItsEnd() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(123_456), chunked = true))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(media(123_456))
        }

    @Test
    fun anEmptyObjectFinishesAsAnEmptyFile() =
        cacheTest {
            origin.serve(clip, ByteArray(0))
            val cache = cache()
            cache.watch(clip)
            idle()
            assertThat(cache.cachedFile(clip)?.length()).isEqualTo(0)
        }

    // Readers.

    @Test
    fun aReaderWaitsForBytesAndIsNeverGivenAHole() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(200_000), stallAfterBytes = 40_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            val buffer = ByteArray(10_000)

            assertThat(reader.read(0, buffer, 0, buffer.size)).isEqualTo(10_000)
            assertThat(buffer).isEqualTo(media(200_000).copyOfRange(0, 10_000))
            assertThat(reader.read(35_000, buffer, 0, buffer.size)).isEqualTo(5_000)

            val blocked = test.async { reader.read(40_000, buffer, 0, buffer.size) }
            idle()
            assertThat(blocked.isCompleted).isFalse()

            origin.release()
            idle()
            assertThat(blocked.await()).isGreaterThan(0)
            assertThat(reader.read(200_000, buffer, 0, buffer.size)).isEqualTo(-1)
            assertThat(reader.read(0, buffer, 0, 0)).isEqualTo(0)
            reader.close()
        }

    @Test
    fun aReaderStillReadsTheWholeObjectAfterTheDownloadFinishes() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 1_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            origin.release()
            idle()
            assertThat(cache.cachedFile(clip)).isNotNull()

            val all = ByteArray(100_000)
            var at = 0
            while (at < all.size) at += reader.read(at.toLong(), all, at, all.size - at)
            assertThat(all).isEqualTo(media(100_000))
            reader.close()
        }

    @Test
    fun aFarSeekIsFetchedOnItsOwnWhileTheForwardFetchContinues() =
        cacheTest {
            val bytes = media(5_000_000)
            origin.serve(clip, FakeOrigin.Script(bytes, stallAfterBytes = 100_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            val tail = ByteArray(1_024)

            val read = test.async { reader.read(bytes.size - 1_024L, tail, 0, tail.size) }
            idle()

            // The far fetch is a separate request, and it is not held behind the stalled forward fetch.
            assertThat(origin.requestsFor(clip).map { it.from }).contains(bytes.size - 1_024L)
            assertThat(read.await()).isEqualTo(1_024)
            assertThat(tail).isEqualTo(bytes.copyOfRange(bytes.size - 1_024, bytes.size))

            origin.release()
            idle()
            assertThat(cache.cachedFile(clip)?.readBytes()).isEqualTo(bytes)
            reader.close()
        }

    @Test
    fun aNewerFarSeekReplacesTheOlderOne() =
        cacheTest {
            val bytes = media(8_000_000)
            origin.serve(clip, FakeOrigin.Script(bytes, stallAfterBytes = 100_000, readDelayMs = 1))
            val cache = cache()
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            val buffer = ByteArray(1_024)

            val first = test.async { reader.read(4_000_000, buffer, 0, buffer.size) }
            advance(1)
            val second = test.async { reader.read(7_000_000, buffer, 0, buffer.size) }
            idle()

            assertThat(second.await()).isEqualTo(1_024)
            assertThat(origin.requestsFor(clip).map { it.from }).containsAtLeast(4_000_000L, 7_000_000L)
            first.cancel()
            origin.release()
            idle()
            reader.close()
        }

    @Test
    fun aRangeAtOrBeyondTheCeilingIsNotFetched() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(5_000_000), chunked = true, stallAfterBytes = 100_000))
            val cache = cache(ceiling = 3_000_000)
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            val buffer = ByteArray(1_024)

            val read = test.async { reader.read(3_500_000, buffer, 0, buffer.size) }
            idle()

            assertThat(origin.requestsFor(clip).map { it.from }).doesNotContain(3_500_000L)
            read.cancel()
            reader.close()
        }

    @Test
    fun aReaderOfAFailedDownloadIsToldWhy() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), earlyCloses = 100, closeAfterBytes = 1_000))
            val cache = cache()
            cache.watch(clip)
            runCurrentOnly()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            val buffer = ByteArray(10_000)
            val read = test.async { runCatching { reader.read(5_000, buffer, 0, buffer.size) } }
            idle()

            val error = read.await().exceptionOrNull()
            assertThat(error).isInstanceOf(DownloadFailedException::class.java)
            assertThat((error as DownloadFailedException).failure).isEqualTo(DownloadFailure.RetriesExhausted)
            reader.close()
        }

    @Test
    fun aClosedReaderCannotRead() =
        cacheTest {
            origin.serve(clip, FakeOrigin.Script(media(100_000), stallAfterBytes = 1_000))
            val cache = cache()
            cache.watch(clip)
            idle()
            val reader = (cache.open(CacheNames.key(clip)) as CacheSource.Streaming).reader
            reader.close()
            reader.close()
            assertThrows(IllegalStateException::class.java) {
                kotlinx.coroutines.runBlocking { reader.read(0, ByteArray(1), 0, 1) }
            }
            origin.release()
            idle()
        }

    @Test
    fun theFailureKindsAreDistinct() {
        assertThat(failureNames()).containsNoDuplicates()
    }

    private fun failureNames() =
        listOf(
            DownloadFailure.NoHeaders,
            DownloadFailure.RetriesExhausted,
            DownloadFailure.StorageFailed,
            DownloadFailure.TooLarge,
            DownloadFailure.Cancelled,
            DownloadFailure.RateLimited(null),
            DownloadFailure.Refused(404),
        ).map { it.toString() }

    private fun CacheHarness.runCurrentOnly() = advance(0)
}
