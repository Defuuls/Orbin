package com.orbin.domain.search

import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import kotlin.time.Duration

/** What searching several boards found: every board's matches in board order, and what failed. */
data class BoardSearchOutcome<R>(
    val results: List<R>,
    val failedBoards: Int,
    /** The first board's error, for the message when nothing could be searched. */
    val firstError: Throwable?,
) {
    /** Every board failed: there is nothing to show but the error. */
    val allFailed: Boolean get() = failedBoards > 0 && results.isEmpty() && firstError != null
}

/**
 * Searches each board with [search], a few at a time (see [FanOut]), the way Android and iOS
 * both search the boards someone follows. A board that fails leaves the others' results; the
 * outcome says how many failed so the screen can decide whether that is an error. Cancellation
 * always propagates. A board search has no time limit of its own: the site's request timeout ends it.
 */
suspend fun <B, R> searchEachBoard(
    boards: List<B>,
    maxConcurrent: Int = MAX_CONCURRENT_BOARD_SEARCHES,
    search: suspend (B) -> List<R>,
): BoardSearchOutcome<R> {
    val perBoard = FanOut.run(boards, maxConcurrent, perSiteTimeout = Duration.INFINITE, block = search)
    val failures = perBoard.filterIsInstance<FanOutOutcome.Failed<B>>().map { it.error }
    return BoardSearchOutcome(
        results = perBoard.flatMap { (it as? FanOutOutcome.Done)?.value.orEmpty() },
        failedBoards = failures.size,
        firstError = failures.firstOrNull(),
    )
}

const val MAX_CONCURRENT_BOARD_SEARCHES = FanOut.MAX_PARALLEL
