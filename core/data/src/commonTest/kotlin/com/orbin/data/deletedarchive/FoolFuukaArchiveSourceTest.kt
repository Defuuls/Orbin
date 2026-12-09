package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchiveChallenge
import com.orbin.domain.archive.ArchivedThread
import com.orbin.domain.archive.DeletedThreadArchiveRegistry
import com.orbin.domain.archive.DeletedThreadArchiveSource
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FoolFuukaArchiveSourceTest {
    @Test
    fun retryAfterSecondsBlocksThatArchiveUntilTheDeadline() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val source = source(clock, header = "10") { calls += 1 }
            val first = source.thread("adv", 100L).errorOrNull()
            assertIs<DataError.RateLimited>(first)
            assertEquals(10L, first.retryAfterSeconds)
            source.thread("adv", 100L)
            clock.advance(9_000L)
            source.thread("adv", 100L)
            assertEquals(1, calls)
            clock.advance(1_000L)
            source.thread("adv", 100L)
            assertEquals(2, calls)
        }

    @Test
    fun retryAfterHttpDateUsesThatInstantAndAMissingHeaderWaitsSixtySeconds() =
        runTest {
            val clock = FakeClock(DATE_NOW)
            var calls = 0
            val dated = source(clock, header = "Wed, 09 Dec 2026 00:01:00 GMT") { calls += 1 }
            dated.thread("adv", 1L)
            clock.advance(59_000L)
            dated.thread("adv", 1L)
            assertEquals(1, calls)
            clock.advance(1_000L)
            dated.thread("adv", 1L)
            assertEquals(2, calls)

            calls = 0
            val clock2 = FakeClock(1_000_000L)
            val missing = source(clock2, header = null) { calls += 1 }
            missing.thread("adv", 1L)
            clock2.advance(DEFAULT_RETRY_MILLIS - 1)
            missing.thread("adv", 1L)
            assertEquals(1, calls)
            clock2.advance(1L)
            missing.thread("adv", 1L)
            assertEquals(2, calls)
        }

    @Test
    fun aNonChallenge403StopsTheArchiveForTheSession() =
        runTest {
            var calls = 0
            val transport =
                ArchiveTransport {
                    calls += 1
                    ArchiveHttpResult(FoolFuukaResponses.HTTP_FORBIDDEN, "blocked")
                }
            val source = FoolFuukaArchiveSource(fourplebs(), transport, enabled = true)
            val forbidden = source.thread("adv", 1L).errorOrNull()
            source.thread("adv", 1L)
            assertIs<DataError.Server>(forbidden)
            assertEquals(FoolFuukaResponses.HTTP_FORBIDDEN, forbidden.code)
            assertEquals(1, calls)
        }

    @Test
    fun aChallenge403DoesNotStopTheArchive() =
        runTest {
            var calls = 0
            val transport =
                ArchiveTransport {
                    calls += 1
                    ArchiveHttpResult(
                        FoolFuukaResponses.HTTP_FORBIDDEN,
                        FoolFuukaFixtures.challenge,
                    )
                }
            val source = FoolFuukaArchiveSource(fourplebs(), transport, enabled = true)
            val error = source.thread("adv", 1L).errorOrNull()
            source.thread("adv", 1L)
            assertIs<DataError.NotFound>(error)
            assertIs<ArchiveChallenge>(error.cause)
            assertEquals(2, calls)
        }

    @Test
    fun timeoutOfflineAndOversizedResponses() =
        runTest {
            val timedOut =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    ArchiveTransport { throw HttpRequestTimeoutException("https://archive.4plebs.org/x", 1_000L) },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Timeout>(timedOut)

            val offline =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    ArchiveTransport { throw IOException("connection refused") },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Offline>(offline)

            val oversized =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    ArchiveTransport { ArchiveHttpResult(FoolFuukaResponses.HTTP_OK, "", tooLarge = true) },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Parse>(oversized)
        }

    @Test
    fun aSuccessfulReadCarriesTheArchiveHost() =
        runTest {
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    ArchiveTransport { ArchiveHttpResult(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.normal) },
                    enabled = true,
                )
            val hit = source.thread("adv", 100L) as OrbinResult.Success
            assertEquals("archive.4plebs.org", hit.data.host)
            assertEquals("Daily check", hit.data.thread.subject)
        }

    private fun source(
        clock: FakeClock,
        header: String?,
        onCall: () -> Unit,
    ) = FoolFuukaArchiveSource(
        fourplebs(),
        ArchiveTransport {
            onCall()
            ArchiveHttpResult(FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS, FoolFuukaFixtures.RATE_LIMITED, header)
        },
        enabled = true,
        now = clock::now,
    )

    private fun OrbinResult<*>.errorOrNull(): DataError? = (this as? OrbinResult.Failure)?.error

    private class FakeClock(
        start: Long,
    ) {
        var millis: Long = start

        fun now(): Long = millis

        fun advance(by: Long) {
            millis += by
        }
    }

    private companion object {
        const val DATE_NOW = 1_796_774_400_000L
    }
}

class DeletedThreadArchiveLookupTest {
    @Test
    fun only4plebsShipsAndNothingIsSentWhileItIsOff() =
        runTest {
            var calls = 0
            val registry =
                ShippedDeletedThreadArchiveRegistry(
                    ArchiveTransport {
                        calls += 1
                        error("disabled archive")
                    },
                )
            assertEquals(listOf("archive.4plebs.org"), registry.all().map { it.host })
            assertTrue(registry.all().all { !it.enabled })
            assertEquals(
                setOf("adv", "f", "hr", "o", "pol", "s4s", "sp", "tg", "trv", "tv", "x"),
                registry.all().single().boards,
            )
            val missed = DeletedThreadArchiveLookup(registry).lookup("adv", 100L).errorOrNull()
            assertIs<DataError.NotFound>(missed)
            assertEquals(0, calls)
        }

    @Test
    fun aRateLimitStopsTheWalkAndAMissTriesTheNextArchive() =
        runTest {
            var calls = 0
            val first =
                script("one", "archive.4plebs.org") {
                    calls += 1
                    OrbinResult.Failure(DataError.RateLimited(5))
                }
            val second =
                script("two", "other.example") {
                    calls += 1
                    OrbinResult.Success(sampleHit("other.example"))
                }
            val limited = DeletedThreadArchiveLookup(ListRegistry(listOf(first, second))).lookup("adv", 1L)
            assertIs<DataError.RateLimited>(limited.errorOrNull())
            assertEquals(1, calls)

            calls = 0
            val miss =
                script("one", "archive.4plebs.org") {
                    calls += 1
                    OrbinResult.Failure(DataError.NotFound())
                }
            val hit =
                script("two", "other.example") {
                    calls += 1
                    OrbinResult.Success(sampleHit("other.example"))
                }
            val found = DeletedThreadArchiveLookup(ListRegistry(listOf(miss, hit))).lookup("adv", 1L)
            assertEquals("other.example", (found as OrbinResult.Success).data.host)
            assertEquals(2, calls)
        }

    private fun script(
        id: String,
        host: String,
        onThread: suspend () -> OrbinResult<ArchivedThread>,
    ): DeletedThreadArchiveSource =
        object : DeletedThreadArchiveSource {
            override val id = id
            override val displayName = id
            override val host = host
            override val enabled = true
            override val boards = setOf("adv")

            override suspend fun thread(
                board: String,
                number: Long,
            ) = onThread()
        }

    private fun sampleHit(host: String): ArchivedThread {
        val parsed =
            FoolFuukaResponses.interpret(
                fourplebs(),
                "adv",
                FoolFuukaResponses.HTTP_OK,
                FoolFuukaFixtures.normal,
                null,
                null,
            )
        val thread = (parsed as OrbinResult.Success).data
        return ArchivedThread(host, thread)
    }

    private fun OrbinResult<*>.errorOrNull(): DataError? = (this as? OrbinResult.Failure)?.error

    private class ListRegistry(
        private val sources: List<DeletedThreadArchiveSource>,
    ) : DeletedThreadArchiveRegistry {
        override fun all(): List<DeletedThreadArchiveSource> = sources
    }
}
