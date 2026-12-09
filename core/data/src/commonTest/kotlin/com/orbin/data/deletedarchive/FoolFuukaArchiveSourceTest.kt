package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchiveChallenge
import com.orbin.domain.archive.ArchivedThread
import com.orbin.domain.archive.DeletedThreadArchiveRegistry
import com.orbin.domain.archive.DeletedThreadArchiveSource
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FoolFuukaArchiveSourceTest {
    @Test
    fun aServiceUnavailableHonorsRetryAfterIncludingZeroAndTheCap() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val zero =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(FoolFuukaResponses.HTTP_UNAVAILABLE, "busy", retryAfter = "0")
                    },
                    enabled = true,
                    now = clock::now,
                )
            val limited = zero.thread("adv", 1L).errorOrNull()
            assertIs<DataError.RateLimited>(limited)
            assertEquals(60L, limited.retryAfterSeconds)
            clock.advance(DEFAULT_RETRY_MILLIS - 1)
            zero.thread("adv", 1L)
            assertEquals(1, calls)
            clock.advance(1L)
            zero.thread("adv", 1L)
            assertEquals(2, calls)

            calls = 0
            val clock2 = FakeClock(1_000_000L)
            val capped =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(
                            FoolFuukaResponses.HTTP_UNAVAILABLE,
                            "busy",
                            retryAfter = "999999999",
                        )
                    },
                    enabled = true,
                    now = clock2::now,
                )
            val huge = capped.thread("adv", 1L).errorOrNull()
            assertIs<DataError.RateLimited>(huge)
            assertEquals(MAX_RETRY_SECONDS, huge.retryAfterSeconds)
            clock2.advance(MAX_RETRY_SECONDS * 1_000L - 1)
            capped.thread("adv", 1L)
            assertEquals(1, calls)
        }

    @Test
    fun retryAfterZeroWaitsTheDefaultInsteadOfRetryingImmediately() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val source = source(clock, header = "0") { calls += 1 }
            source.thread("adv", 1L)
            source.thread("adv", 1L)
            assertEquals(1, calls)
            clock.advance(DEFAULT_RETRY_MILLIS - 1)
            source.thread("adv", 1L)
            assertEquals(1, calls)
            clock.advance(1L)
            source.thread("adv", 1L)
            assertEquals(2, calls)
        }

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
                replying {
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
    fun aChallenge403BacksOffInsteadOfStoppingForTheSession() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(FoolFuukaResponses.HTTP_FORBIDDEN, FoolFuukaFixtures.challenge)
                    },
                    enabled = true,
                    now = clock::now,
                )
            val error = source.thread("adv", 1L).errorOrNull()
            val cooled = source.thread("adv", 1L).errorOrNull()
            assertIs<DataError.NotFound>(error)
            assertIs<ArchiveChallenge>(error.cause)
            assertIs<DataError.RateLimited>(cooled)
            assertEquals(1, calls)
            clock.advance(DEFAULT_RETRY_MILLIS)
            source.thread("adv", 1L)
            assertEquals(2, calls)
        }

    @Test
    fun aChallengeOn200WithCfMitigatedBacksOff() =
        runTest {
            assertChallengeBacksOff(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.ERROR, "challenge")
        }

    @Test
    fun aChallengeOn503WithCfMitigatedBacksOff() =
        runTest {
            assertChallengeBacksOff(HTTP_UNAVAILABLE, FoolFuukaFixtures.ERROR, "challenge")
        }

    @Test
    fun anHtmlChallengeOn200BacksOff() =
        runTest {
            assertChallengeBacksOff(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.challenge, null)
        }

    @Test
    fun anOversized403WithCfMitigatedBacksOff() =
        runTest {
            assertChallengeBacksOff(
                FoolFuukaResponses.HTTP_FORBIDDEN,
                "",
                "challenge",
                tooLarge = true,
            )
        }

    @Test
    fun anOversized200WithCfMitigatedBacksOff() =
        runTest {
            assertChallengeBacksOff(
                FoolFuukaResponses.HTTP_OK,
                "",
                "challenge",
                tooLarge = true,
            )
        }

    @Test
    fun anOversizedChallengePageBacksOffFromTheBodyPrefix() =
        runTest {
            assertChallengeBacksOff(
                FoolFuukaResponses.HTTP_OK,
                FoolFuukaFixtures.challenge,
                null,
                tooLarge = true,
            )
        }

    @Test
    fun anOversizedNormalResponseStaysTooLarge() =
        runTest {
            var calls = 0
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(
                            FoolFuukaResponses.HTTP_OK,
                            FoolFuukaFixtures.normal,
                            tooLarge = true,
                        )
                    },
                    enabled = true,
                )
            assertIs<DataError.Parse>(source.thread("adv", 1L).errorOrNull())
            assertIs<DataError.Parse>(source.thread("adv", 1L).errorOrNull())
            assertEquals(2, calls)
        }

    @Test
    fun anOversizedNonChallenge429BacksOffInsteadOfParsing() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(
                            FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS,
                            FoolFuukaFixtures.normal,
                            retryAfter = "999999",
                            tooLarge = true,
                        )
                    },
                    enabled = true,
                    now = clock::now,
                )
            val limited = source.thread("adv", 1L).errorOrNull()
            assertIs<DataError.RateLimited>(limited)
            assertEquals(MAX_RETRY_SECONDS, limited.retryAfterSeconds)
            clock.advance(MAX_RETRY_SECONDS * 1_000L - 1)
            val cooled = source.thread("adv", 1L).errorOrNull()
            assertIs<DataError.RateLimited>(cooled)
            assertEquals(1, calls)
        }

    @Test
    fun aChallenge403HonorsRetryAfter() =
        runTest {
            val clock = FakeClock(1_000_000L)
            var calls = 0
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        ArchiveHttpResult(
                            FoolFuukaResponses.HTTP_FORBIDDEN,
                            FoolFuukaFixtures.challenge,
                            retryAfter = "10",
                        )
                    },
                    enabled = true,
                    now = clock::now,
                )
            source.thread("adv", 1L)
            clock.advance(9_000L)
            source.thread("adv", 1L)
            assertEquals(1, calls)
            clock.advance(1_000L)
            source.thread("adv", 1L)
            assertEquals(2, calls)
        }

    @Test
    fun twoCallsDuringACooldownShareOneNetworkRequest() =
        runTest {
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            var calls = 0
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        calls += 1
                        entered.complete(Unit)
                        release.await()
                        ArchiveHttpResult(
                            FoolFuukaResponses.HTTP_TOO_MANY_REQUESTS,
                            FoolFuukaFixtures.RATE_LIMITED,
                            "30",
                        )
                    },
                    enabled = true,
                    now = { 1_000_000L },
                )
            val first = async { source.thread("adv", 1L) }
            entered.await()
            val second = async { source.thread("adv", 1L) }
            repeat(8) { yield() }
            assertEquals(1, calls)
            release.complete(Unit)
            val results = listOf(first.await().errorOrNull(), second.await().errorOrNull())
            assertTrue(results.all { it is DataError.RateLimited })
            assertEquals(1, calls)
        }

    @Test
    fun anOuterTimeoutIsRethrown() =
        runTest {
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying {
                        delay(60_000)
                        error("the outer timeout should have cancelled this request")
                    },
                    enabled = true,
                )
            assertFailsWith<TimeoutCancellationException> {
                withTimeout(20) { source.thread("adv", 1L) }
            }
        }

    @Test
    fun timeoutOfflineAndOversizedResponses() =
        runTest {
            val timedOut =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying { throw HttpRequestTimeoutException("https://archive.4plebs.org/x", 1_000L) },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Timeout>(timedOut)

            val connect =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying { throw ConnectTimeoutException("connect timed out") },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Timeout>(connect)

            val socket =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying { throw SocketTimeoutException("socket timed out") },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Timeout>(socket)

            val offline =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying { throw IOException("connection refused") },
                    enabled = true,
                ).thread("adv", 1L).errorOrNull()
            assertIs<DataError.Offline>(offline)

            val oversized =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    replying { ArchiveHttpResult(FoolFuukaResponses.HTTP_OK, "", tooLarge = true) },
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
                    replying { ArchiveHttpResult(FoolFuukaResponses.HTTP_OK, FoolFuukaFixtures.normal) },
                    enabled = true,
                )
            val hit = source.thread("adv", 100L) as OrbinResult.Success
            assertEquals("archive.4plebs.org", hit.data.host)
            assertEquals("Daily check", hit.data.thread.subject)
        }

    private suspend fun assertChallengeBacksOff(
        status: Int,
        body: String,
        cfMitigated: String?,
        tooLarge: Boolean = false,
    ) {
        val clock = FakeClock(1_000_000L)
        var calls = 0
        val source =
            FoolFuukaArchiveSource(
                fourplebs(),
                replying {
                    calls += 1
                    ArchiveHttpResult(status, body, cfMitigated = cfMitigated, tooLarge = tooLarge)
                },
                enabled = true,
                now = clock::now,
            )
        val error = source.thread("adv", 1L).errorOrNull()
        val cooled = source.thread("adv", 1L).errorOrNull()
        assertIs<DataError.NotFound>(error)
        assertIs<ArchiveChallenge>(error.cause)
        assertIs<DataError.RateLimited>(cooled)
        assertEquals(1, calls)
        clock.advance(DEFAULT_RETRY_MILLIS)
        source.thread("adv", 1L)
        assertEquals(2, calls)
    }

    private fun source(
        clock: FakeClock,
        header: String?,
        onCall: () -> Unit,
    ) = FoolFuukaArchiveSource(
        fourplebs(),
        replying {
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
        const val HTTP_UNAVAILABLE = 503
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
                        OrbinResult.Failure(DataError.Disabled())
                    },
                )
            assertEquals(listOf("archive.4plebs.org"), registry.all().map { it.host })
            assertTrue(registry.all().all { !it.enabled })
            assertEquals(
                setOf("adv", "f", "hr", "o", "pol", "s4s", "sp", "tg", "trv", "tv", "x"),
                registry.all().single().boards,
            )
            val missed = DeletedThreadArchiveLookup(registry).lookup("adv", 100L).errorOrNull()
            assertIs<DataError.Disabled>(missed)
            assertEquals(0, calls)
        }

    @Test
    fun aStrayCallToTheOffTransportReturnsDisabledAndDoesNotThrow() =
        runTest {
            val result = disabledArchiveTransport().get("https://archive.4plebs.org/")
            val failure = assertIs<OrbinResult.Failure>(result)
            assertIs<DataError.Disabled>(failure.error)
        }

    @Test
    fun cancellationIsRethrownAndNotMappedToDataError() =
        runTest {
            val source =
                FoolFuukaArchiveSource(
                    fourplebs(),
                    ArchiveTransport { throw CancellationException("stop") },
                    enabled = true,
                )
            assertFailsWith<CancellationException> { source.thread("adv", 1L) }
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
