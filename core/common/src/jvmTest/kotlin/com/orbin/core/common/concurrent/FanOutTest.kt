package com.orbin.core.common.concurrent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class FanOutTest {
    @Test
    fun `returns each site's outcome in the order given`() =
        runTest {
            val outcomes =
                FanOut.run(listOf("c", "a", "b")) { site ->
                    delay(
                        if (site ==
                            "c"
                        ) {
                            30
                        } else {
                            10
                        },
                    )
                    ; site.uppercase()
                }

            assertThat(outcomes)
                .containsExactly(
                    FanOutOutcome.Done("c", "C"),
                    FanOutOutcome.Done("a", "A"),
                    FanOutOutcome.Done("b", "B"),
                ).inOrder()
        }

    @Test
    fun `contacts at most four sites at a time`() =
        runTest {
            var running = 0
            var peak = 0
            FanOut.run((1..10).toList()) {
                running++
                peak = maxOf(peak, running)
                delay(100)
                running--
            }

            assertThat(peak).isEqualTo(FanOut.MAX_PARALLEL)
            // Ten sites, four at a time, 100 ms each: three rounds.
            assertThat(currentTime).isEqualTo(300)
        }

    @Test
    fun `a failing site is reported and the others still finish`() =
        runTest {
            val outcomes =
                FanOut.run(listOf("ok", "bad", "also-ok")) { site ->
                    if (site == "bad") error("down")
                    site
                }

            assertThat(outcomes[0]).isEqualTo(FanOutOutcome.Done("ok", "ok"))
            assertThat(outcomes[2]).isEqualTo(FanOutOutcome.Done("also-ok", "also-ok"))
            // Coroutines may hand back a copy of the exception (stack-trace recovery), so compare
            // what it says rather than its identity.
            val failed = outcomes[1] as FanOutOutcome.Failed
            assertThat(failed.site).isEqualTo("bad")
            assertThat(failed.error).isInstanceOf(IllegalStateException::class.java)
            assertThat(failed.error).hasMessageThat().isEqualTo("down")
        }

    @Test
    fun `a slow site times out on its own limit without holding up the others`() =
        runTest {
            val outcomes =
                FanOut.run(listOf("slow", "fast"), perSiteTimeout = 5.seconds) { site ->
                    if (site == "slow") awaitCancellation()
                    site
                }

            assertThat(outcomes[1]).isEqualTo(FanOutOutcome.Done("fast", "fast"))
            val slow = outcomes[0] as FanOutOutcome.Failed
            assertThat(slow.site).isEqualTo("slow")
            assertThat(slow.error).isInstanceOf(TimeoutCancellationException::class.java)
            assertThat(currentTime).isEqualTo(5_000)
        }

    @Test
    fun `retrying the failed sites contacts only those`() =
        runTest {
            val contacted = mutableListOf<String>()
            var firstPass = true
            val first =
                FanOut.run(listOf("a", "b", "c")) { site ->
                    contacted += site
                    if (firstPass && site == "b") error("flaky")
                    site
                }
            firstPass = false
            val retry = first.filterIsInstance<FanOutOutcome.Failed<String>>().map { it.site }
            FanOut.run(retry) { site -> contacted += site }

            assertThat(contacted).containsExactly("a", "b", "c", "b").inOrder()
        }

    @Test
    fun `cancelling the caller cancels every site and is not reported as a failure`() =
        runTest {
            val cancelledSites = mutableListOf<String>()
            var outcomes: List<FanOutOutcome<String, Unit>>? = null
            val job =
                launch {
                    outcomes =
                        FanOut.run(listOf("a", "b")) { site ->
                            try {
                                awaitCancellation()
                            } catch (cancelled: CancellationException) {
                                cancelledSites += site
                                throw cancelled
                            }
                        }
                }
            // Run what is ready without advancing the clock to the sites' own time limit.
            runCurrent()
            job.cancel()
            runCurrent()

            assertThat(cancelledSites).containsExactly("a", "b")
            assertThat(outcomes).isNull()
        }

    @Test
    fun `reports each site as it finishes, with its index`() =
        runTest {
            val heard = mutableListOf<Pair<Int, FanOutOutcome<String, String>>>()
            FanOut.run(
                listOf("slow", "fast"),
                onOutcome = { index, outcome -> heard += index to outcome },
            ) { site ->
                delay(if (site == "slow") 50 else 10)
                site
            }

            assertThat(heard)
                .containsExactly(
                    1 to FanOutOutcome.Done("fast", "fast"),
                    0 to FanOutOutcome.Done("slow", "slow"),
                ).inOrder()
        }

    @Test
    fun `no sites gives no outcomes and a non-positive limit is refused`() =
        runTest {
            assertThat(FanOut.run(emptyList<String>()) { it }).isEmpty()
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { FanOut.run(listOf("a"), maxParallel = 0) { it } }
            }
        }
}
