@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.archive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.BoardId
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import com.orbin.core.model.PosterInfo
import com.orbin.core.model.ProviderId
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.domain.archive.ArchivedThread
import com.orbin.presentation.runOnMain
import com.orbin.provider.api.ProviderException
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class ArchiveViewModelTest {
    @Test
    fun lookupWaitsUntilTheReaderAsks() =
        runOnMain {
            var calls = 0
            val model =
                model {
                    calls += 1
                    OrbinResult.Success(sample())
                }
            assertIs<ArchiveState.Offer>(model.state.value)
            assertEquals(0, calls)
            model.onIntent(ArchiveIntent.LookUp)
            advanceUntilIdle()
            assertEquals(1, calls)
            val copy = assertIs<ArchiveState.Copy>(model.state.value)
            assertEquals("archive.4plebs.org", copy.host)
            assertEquals("Daily check", copy.title)
            assertEquals(listOf(100L, 101L), copy.posts.map { it.id })
            assertEquals("Hello there", copy.posts.first().body)
            assertFalse(copy.toString().contains(SECRET))
        }

    @Test
    fun aSecondLookUpWhileOneIsRunningDoesNotStartAnother() =
        runOnMain {
            val gate = CompletableDeferred<OrbinResult<ArchivedThread>>()
            var calls = 0
            val model =
                model {
                    calls += 1
                    gate.await()
                }
            model.onIntent(ArchiveIntent.LookUp)
            model.onIntent(ArchiveIntent.LookUp)
            assertEquals(1, calls)
            assertIs<ArchiveState.Loading>(model.state.value)
            gate.complete(OrbinResult.Success(sample()))
            advanceUntilIdle()
            assertIs<ArchiveState.Copy>(model.state.value)
            assertEquals(1, calls)
        }

    @Test
    fun retryAsksAgainAfterAFailure() =
        runOnMain {
            var calls = 0
            val model =
                model {
                    calls += 1
                    if (calls == 1) {
                        OrbinResult.Failure(DataError.Offline(IllegalStateException(SECRET)))
                    } else {
                        OrbinResult.Success(sample())
                    }
                }
            model.onIntent(ArchiveIntent.LookUp)
            advanceUntilIdle()
            assertIs<ArchiveState.Failed>(model.state.value)
            model.onIntent(ArchiveIntent.Retry)
            advanceUntilIdle()
            assertIs<ArchiveState.Copy>(model.state.value)
            assertEquals(2, calls)
        }

    @Test
    fun exceptionTextNeverReachesState() =
        runOnMain {
            everyDataError().forEach { error ->
                val model = model { OrbinResult.Failure(error) }
                model.onIntent(ArchiveIntent.LookUp)
                advanceUntilIdle()
                val failed = assertIs<ArchiveState.Failed>(model.state.value)
                val rendered = failed.toString()
                assertFalse(SECRET in rendered, rendered)
                assertFalse(error.message == SECRET && SECRET in rendered)
                assertEquals(cover(error).kind, failed.failure.kind)
                if (error is DataError.Server) assertEquals(503, failed.failure.statusCode)
                if (error is DataError.RateLimited) assertEquals(12L, failed.failure.retryAfterSeconds)
            }
        }

    @Test
    fun aDeletedThreadOffersAnArchiveAndABlockedThreadDoesNot() =
        runOnMain {
            val access = ArchiveAccess("4plebs", ArchiveLookup { _, _ -> OrbinResult.Failure(DataError.NotFound()) })
            val on =
                kotlinx.coroutines.flow.MutableStateFlow(
                    com.orbin.core.model.AppSettings(
                        threadReading =
                            com.orbin.core.model
                                .ThreadReadingSettings(deletedThreadArchive = true),
                    ),
                )
            val missing =
                threadModel(
                    OrbinResult.Failure(DataError.NotFound()),
                    access,
                    on,
                )
            advanceUntilIdle()
            assertEquals(ArchiveOffer("g", 1L, "4plebs"), missing.archiveOffer.value)
            val blocked =
                threadModel(
                    OrbinResult.Failure(DataError.NotFound(cause = ProviderException.Blocked())),
                    access,
                    on,
                )
            advanceUntilIdle()
            assertNull(blocked.archiveOffer.value)
            val quiet =
                threadModel(
                    OrbinResult.Failure(DataError.NotFound()),
                    access,
                    kotlinx.coroutines.flow.MutableStateFlow(com.orbin.core.model.AppSettings.Default),
                )
            advanceUntilIdle()
            assertNull(quiet.archiveOffer.value)
            val unwired = threadModel(OrbinResult.Failure(DataError.NotFound()), archives = null)
            advanceUntilIdle()
            assertNull(unwired.archiveOffer.value)
            val failed = assertIs<com.orbin.presentation.state.ScreenState.Failed>(unwired.state.value)
            assertEquals(com.orbin.presentation.copy.MessageKey.ERROR_NOT_FOUND_TITLE, failed.error.title)
        }

    @Test
    fun aThrownLookupDoesNotStayOnLoading() =
        runOnMain {
            val model = model { error("lookup failed") }
            model.onIntent(ArchiveIntent.LookUp)
            advanceUntilIdle()
            val failed = assertIs<ArchiveState.Failed>(model.state.value)
            assertEquals(ArchiveErrorKind.Offline, failed.failure.kind)
        }

    @Test
    fun archiveWaitsRoundToMinutesAndHoursAtTheBoundaries() {
        assertEquals(ArchiveWait(1, ArchiveWaitUnit.Minutes), archiveWait(0L))
        assertEquals(ArchiveWait(1, ArchiveWaitUnit.Minutes), archiveWait(89L))
        assertEquals(ArchiveWait(2, ArchiveWaitUnit.Minutes), archiveWait(90L))
        assertEquals(ArchiveWait(5, ArchiveWaitUnit.Minutes), archiveWait(5L * 60L))
        assertEquals(ArchiveWait(59, ArchiveWaitUnit.Minutes), archiveWait(59L * 60L))
        assertEquals(ArchiveWait(1, ArchiveWaitUnit.Hours), archiveWait(60L * 60L))
        assertEquals(ArchiveWait(1, ArchiveWaitUnit.Hours), archiveWait(89L * 60L))
        assertEquals(ArchiveWait(2, ArchiveWaitUnit.Hours), archiveWait(90L * 60L))
        assertEquals(ArchiveWait(24, ArchiveWaitUnit.Hours), archiveWait(24L * 60L * 60L))
    }
}

private fun model(body: suspend () -> OrbinResult<ArchivedThread>) =
    ArchiveViewModel(
        board = "adv",
        number = 100L,
        hostName = "4plebs",
        lookup = ArchiveLookup { _, _ -> body() },
    )

private fun threadModel(
    result: OrbinResult<Thread>,
    archives: ArchiveAccess?,
    settings: kotlinx.coroutines.flow.MutableStateFlow<com.orbin.core.model.AppSettings> =
        kotlinx.coroutines.flow.MutableStateFlow(com.orbin.core.model.AppSettings.Default),
) = com.orbin.presentation.thread.model(
    threads =
        object : com.orbin.domain.repository.ThreadRepository {
            override fun observeThread(
                key: ThreadKey,
                forceRefresh: Boolean,
            ) = kotlinx.coroutines.flow.flowOf(result)

            override suspend fun refreshThread(
                provider: ProviderId,
                board: BoardId,
                thread: ThreadId,
                forceRefresh: Boolean,
            ) = result
        },
    archives = archives,
    settings = settings,
)

private fun everyDataError(): List<DataError> =
    listOf(
        DataError.Offline(IllegalStateException(SECRET)),
        DataError.Timeout(IllegalStateException(SECRET)),
        DataError.NotFound(detail = SECRET, cause = IllegalStateException(SECRET)),
        DataError.RateLimited(retryAfterSeconds = 12),
        DataError.Server(code = 503, cause = IllegalStateException(SECRET)),
        DataError.Parse(IllegalStateException(SECRET)),
        DataError.Unknown(IllegalStateException(SECRET)),
        DataError.Disabled(),
    )

/** Exhaustive on purpose: a new [DataError] subclass fails compilation here and in [toArchiveFailure]. */
private fun cover(error: DataError): ArchiveFailure =
    when (error) {
        is DataError.Offline -> error.toArchiveFailure()
        is DataError.Timeout -> error.toArchiveFailure()
        is DataError.NotFound -> error.toArchiveFailure()
        is DataError.RateLimited -> error.toArchiveFailure()
        is DataError.Server -> error.toArchiveFailure()
        is DataError.Parse -> error.toArchiveFailure()
        is DataError.Unknown -> error.toArchiveFailure()
        is DataError.Disabled -> error.toArchiveFailure()
    }

private fun sample(): ArchivedThread {
    val key = ThreadKey(ProviderId("archive:4plebs"), BoardId("adv"), ThreadId(100))
    val thread =
        Thread(
            key = key,
            originalPost =
                Post(
                    id = PostId(100),
                    board = BoardId("adv"),
                    threadId = ThreadId(100),
                    isOriginalPost = true,
                    subject = "Daily check",
                    comment = PostComment(raw = "Hello there", nodes = persistentListOf(PostNode.Text("Hello there"))),
                    poster = PosterInfo(name = "Anonymous"),
                ),
            replies =
                persistentListOf(
                    Post(
                        id = PostId(101),
                        board = BoardId("adv"),
                        threadId = ThreadId(100),
                        isOriginalPost = false,
                        comment = PostComment(raw = "Reply", nodes = persistentListOf(PostNode.Text("Reply"))),
                    ),
                ),
        )
    return ArchivedThread(host = "archive.4plebs.org", thread = thread)
}

private const val SECRET = "archive-secret-exception-text"
