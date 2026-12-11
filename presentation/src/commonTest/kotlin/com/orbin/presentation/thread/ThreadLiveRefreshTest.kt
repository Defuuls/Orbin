@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.orbin.presentation.thread

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.LiveRefreshInterval
import com.orbin.core.model.ProviderId
import com.orbin.core.model.SavedThreadSummary
import com.orbin.core.model.Thread
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadReadingSettings
import com.orbin.core.model.ThreadStats
import com.orbin.domain.repository.SavedThreadRepository
import com.orbin.domain.repository.ThreadRepository
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.runOnMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThreadLiveRefreshTest {
    @Test
    fun automaticRefreshBacksOffWhileNothingNewArrivesAndStopsWhenTheScreenLeaves() =
        runOnMain {
            val threads = CountingThreads(listOf(OrbinResult.Success(sample())))
            val model = model(threads = threads)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Shown)
            try {
                runCurrent()
                advanceTimeBy(7_999)
                runCurrent()
                assertEquals(1, threads.calls)
                advanceTimeBy(1)
                runCurrent()
                assertEquals(listOf(false, true), threads.forces)
                advanceTimeBy(15_999)
                runCurrent()
                assertEquals(2, threads.calls)
                advanceTimeBy(1)
                runCurrent()
                assertEquals(3, threads.calls)
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
            advanceTimeBy(120_000)
            runCurrent()
            assertEquals(3, threads.calls)
        }

    @Test
    fun newPostsBringTheAutomaticIntervalBackToTheShortDelay() =
        runOnMain {
            val threads =
                CountingThreads(
                    listOf(
                        OrbinResult.Success(sample()),
                        OrbinResult.Success(sample(extra = true)),
                        OrbinResult.Success(sample(extra = true)),
                    ),
                )
            val model = model(threads = threads)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Shown)
            try {
                advanceTimeBy(8_000)
                runCurrent()
                assertEquals(4, model.ready().posts.size)
                advanceTimeBy(8_000)
                runCurrent()
                assertEquals(3, threads.calls)
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
        }

    @Test
    fun offClosedArchivedAndSavedCopiesDoNotPoll() =
        runOnMain {
            assertEquals(1, quietRefreshes(sample(), LiveRefreshInterval.OFF))
            assertEquals(1, quietRefreshes(sample().copy(stats = ThreadStats(isClosed = true))))
            assertEquals(1, quietRefreshes(sample().copy(stats = ThreadStats(isArchived = true))))
            val saved = CountingThreads(listOf(OrbinResult.Failure(DataError.Offline())))
            val model = model(threads = saved, saved = HoldingSaved(sample()))
            advanceUntilIdle()
            assertTrue(model.ready().fromSavedCopy)
            model.onIntent(ThreadIntent.Shown)
            try {
                advanceTimeBy(60_000)
                runCurrent()
                assertEquals(1, saved.calls)
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
        }

    @Test
    fun aMissingThreadStopsTheLoop() =
        runOnMain {
            val threads =
                CountingThreads(
                    listOf(OrbinResult.Success(sample()), OrbinResult.Failure(DataError.NotFound())),
                )
            val model = model(threads = threads)
            advanceUntilIdle()
            model.onIntent(ThreadIntent.Shown)
            try {
                advanceTimeBy(8_000)
                runCurrent()
                assertEquals(MessageKey.ERROR_NOT_FOUND_TITLE, model.ready().refreshError?.title)
                advanceTimeBy(60_000)
                runCurrent()
                assertEquals(2, threads.calls)
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
        }

    @Test
    fun aSecondShownDoesNotStartASecondLoopAndALoadInFlightIsWaitedFor() =
        runOnMain {
            val threads = GatedThreads()
            val model = model(threads = threads)
            model.onIntent(ThreadIntent.Shown)
            model.onIntent(ThreadIntent.Shown)
            runCurrent()
            assertEquals(1, threads.calls)
            threads.gate.complete(OrbinResult.Success(sample()))
            runCurrent()
            try {
                advanceTimeBy(8_000)
                runCurrent()
                assertEquals(2, threads.calls)
            } finally {
                model.onIntent(ThreadIntent.Hidden)
            }
        }
}

private suspend fun TestScope.quietRefreshes(
    thread: Thread,
    live: LiveRefreshInterval = LiveRefreshInterval.AUTO,
): Int {
    val threads = CountingThreads(listOf(OrbinResult.Success(thread)))
    val settings =
        MutableStateFlow(
            AppSettings.Default.copy(threadReading = ThreadReadingSettings(liveRefresh = live)),
        )
    val model = model(threads = threads, settings = settings)
    advanceUntilIdle()
    model.onIntent(ThreadIntent.Shown)
    return try {
        advanceTimeBy(60_000)
        runCurrent()
        threads.calls
    } finally {
        model.onIntent(ThreadIntent.Hidden)
    }
}

private class CountingThreads(
    private val pages: List<OrbinResult<Thread>>,
) : ThreadRepository {
    var calls = 0
    val forces = mutableListOf<Boolean>()

    override fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean,
    ): Flow<OrbinResult<Thread>> =
        flow {
            forces += forceRefresh
            val page = pages[calls.coerceAtMost(pages.lastIndex)]
            calls += 1
            emit(page)
        }

    override suspend fun refreshThread(
        provider: ProviderId,
        board: BoardId,
        thread: ThreadId,
        forceRefresh: Boolean,
    ): OrbinResult<Thread> = pages.last()

    override fun threadWebUrl(key: ThreadKey): String? = "https://example.test/g/1"
}

private class GatedThreads : ThreadRepository {
    val gate = CompletableDeferred<OrbinResult<Thread>>()
    var calls = 0

    override fun observeThread(
        key: ThreadKey,
        forceRefresh: Boolean,
    ): Flow<OrbinResult<Thread>> =
        flow {
            calls += 1
            emit(gate.await())
        }

    override suspend fun refreshThread(
        provider: ProviderId,
        board: BoardId,
        thread: ThreadId,
        forceRefresh: Boolean,
    ): OrbinResult<Thread> = gate.await()

    override fun threadWebUrl(key: ThreadKey): String? = "https://example.test/g/1"
}

private class HoldingSaved(
    private val thread: Thread,
) : SavedThreadRepository {
    override fun observeSaved() = MutableStateFlow(emptyList<SavedThreadSummary>())

    override fun isSaved(key: ThreadKey) = MutableStateFlow(true)

    override suspend fun save(thread: Thread) = Unit

    override suspend fun load(key: ThreadKey): Thread? = thread

    override suspend fun forget(key: ThreadKey) = Unit
}
