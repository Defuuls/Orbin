package com.orbin.domain.sites

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What one site's part of a [SiteFanOut] came to. */
sealed interface SiteOutcome<out S, out R> {
    val site: S

    data class Done<S, R>(
        override val site: S,
        val value: R,
    ) : SiteOutcome<S, R>

    /** The site failed or ran out of time; [error] says which. Only these sites need a retry. */
    data class Failed<S>(
        override val site: S,
        val error: Exception,
    ) : SiteOutcome<S, Nothing>
}

/**
 * Asks several sites the same thing at once. At most [MAX_PARALLEL] sites are contacted at a time, so
 * a reader with many sites doesn't open a burst of connections; each site has its own time limit;
 * and one site failing never stops or fails the others. Outcomes come back in the order of the sites
 * given, so a caller can retry just the [SiteOutcome.Failed] ones.
 *
 * Cancelling the caller cancels every site's request.
 */
object SiteFanOut {
    const val MAX_PARALLEL = 4
    val PER_SITE_TIMEOUT: Duration = 20.seconds

    /**
     * [onOutcome] hears each site as it finishes, with its index in [sites], for a screen that
     * shows sites as they arrive. Calls to it never overlap.
     */
    suspend fun <S, R> run(
        sites: List<S>,
        maxParallel: Int = MAX_PARALLEL,
        perSiteTimeout: Duration = PER_SITE_TIMEOUT,
        onOutcome: suspend (index: Int, outcome: SiteOutcome<S, R>) -> Unit = { _, _ -> },
        block: suspend (S) -> R,
    ): List<SiteOutcome<S, R>> {
        require(maxParallel > 0) { "maxParallel must be positive" }
        val permits = Semaphore(maxParallel)
        val reporting = Mutex()
        return coroutineScope {
            sites
                .mapIndexed { index, site ->
                    async {
                        val outcome = permits.withPermit { attempt(site, perSiteTimeout, block) }
                        reporting.withLock { onOutcome(index, outcome) }
                        outcome
                    }
                }.awaitAll()
        }
    }

    private suspend fun <S, R> attempt(
        site: S,
        timeout: Duration,
        block: suspend (S) -> R,
    ): SiteOutcome<S, R> =
        try {
            val value = if (timeout.isInfinite()) block(site) else withTimeout(timeout) { block(site) }
            SiteOutcome.Done(site, value)
        } catch (timedOut: TimeoutCancellationException) {
            // This site's own limit, not the caller being cancelled: report it like any failure.
            SiteOutcome.Failed(site, timedOut)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            SiteOutcome.Failed(site, error)
        }
}
