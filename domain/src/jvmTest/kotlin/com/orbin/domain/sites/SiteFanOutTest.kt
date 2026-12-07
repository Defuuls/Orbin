package com.orbin.domain.sites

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
class SiteFanOutTest {
    @Test
    fun `returns each site's outcome in the order given`() =
        runTest {
            val outcomes =
                SiteFanOut.run(listOf("c", "a", "b")) { site ->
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
                    SiteOutcome.Done("c", "C"),
                    SiteOutcome.Done("a", "A"),
                    SiteOutcome.Done("b", "B"),
                ).inOrder()
        }

    @Test
    fun `contacts at most four sites at a time`() =
        runTest {
            var running = 0
            var peak = 0
            SiteFanOut.run((1..10).toList()) {
                running++
                peak = maxOf(peak, running)
                delay(100)
                running--
            }

            assertThat(peak).isEqualTo(SiteFanOut.MAX_PARALLEL)
            // Ten sites, four at a time, 100 ms each: three rounds.
            assertThat(currentTime).isEqualTo(300)
        }

    @Test
    fun `a failing site is reported and the others still finish`() =
        runTest {
            val outcomes =
                SiteFanOut.run(listOf("ok", "bad", "also-ok")) { site ->
                    if (site == "bad") error("down")
                    site
                }

            assertThat(outcomes[0]).isEqualTo(SiteOutcome.Done("ok", "ok"))
            assertThat(outcomes[2]).isEqualTo(SiteOutcome.Done("also-ok", "also-ok"))
            // Coroutines may hand back a copy of the exception (stack-trace recovery), so compare
            // what it says rather than its identity.
            val failed = outcomes[1] as SiteOutcome.Failed
            assertThat(failed.site).isEqualTo("bad")
            assertThat(failed.error).isInstanceOf(IllegalStateException::class.java)
            assertThat(failed.error).hasMessageThat().isEqualTo("down")
        }

    @Test
    fun `a slow site times out on its own limit without holding up the others`() =
        runTest {
            val outcomes =
                SiteFanOut.run(listOf("slow", "fast"), perSiteTimeout = 5.seconds) { site ->
                    if (site == "slow") awaitCancellation()
                    site
                }

            assertThat(outcomes[1]).isEqualTo(SiteOutcome.Done("fast", "fast"))
            val slow = outcomes[0] as SiteOutcome.Failed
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
                SiteFanOut.run(listOf("a", "b", "c")) { site ->
                    contacted += site
                    if (firstPass && site == "b") error("flaky")
                    site
                }
            firstPass = false
            val retry = first.filterIsInstance<SiteOutcome.Failed<String>>().map { it.site }
            SiteFanOut.run(retry) { site -> contacted += site }

            assertThat(contacted).containsExactly("a", "b", "c", "b").inOrder()
        }

    @Test
    fun `cancelling the caller cancels every site and is not reported as a failure`() =
        runTest {
            val cancelledSites = mutableListOf<String>()
            var outcomes: List<SiteOutcome<String, Unit>>? = null
            val job =
                launch {
                    outcomes =
                        SiteFanOut.run(listOf("a", "b")) { site ->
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
            val heard = mutableListOf<Pair<Int, SiteOutcome<String, String>>>()
            SiteFanOut.run(
                listOf("slow", "fast"),
                onOutcome = { index, outcome -> heard += index to outcome },
            ) { site ->
                delay(if (site == "slow") 50 else 10)
                site
            }

            assertThat(heard)
                .containsExactly(
                    1 to SiteOutcome.Done("fast", "fast"),
                    0 to SiteOutcome.Done("slow", "slow"),
                ).inOrder()
        }

    @Test
    fun `no sites gives no outcomes and a non-positive limit is refused`() =
        runTest {
            assertThat(SiteFanOut.run(emptyList<String>()) { it }).isEmpty()
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { SiteFanOut.run(listOf("a"), maxParallel = 0) { it } }
            }
        }
}
