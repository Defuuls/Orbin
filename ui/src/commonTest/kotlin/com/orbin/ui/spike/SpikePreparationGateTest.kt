package com.orbin.ui.spike

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class) // advanceTimeBy and runCurrent.
class SpikePreparationGateTest {
    private val gate = SpikePreparationGate()

    @Test
    fun theVideoOnScreenNeverWaitsOrTakesTheSlot() =
        runTest {
            val first = gate.awaitTurn { false }
            val onScreen = gate.awaitTurn { true }

            assertTrue(first.holdsSlot)
            assertFalse(onScreen.holdsSlot)
        }

    @Test
    fun aSecondOffScreenVideoWaitsUntilTheFirstReleases() =
        runTest {
            val first = gate.awaitTurn { false }
            val second = async { gate.awaitTurn { false } }
            advanceTimeBy(1_000)
            runCurrent()
            assertFalse(second.isCompleted)

            first.release()
            advanceTimeBy(100)
            runCurrent()

            assertTrue(second.isCompleted)
            assertTrue(second.await().holdsSlot)
        }

    @Test
    fun aWaitingVideoThatComesOnScreenStopsWaitingWithoutTheSlot() =
        runTest {
            gate.awaitTurn { false }
            var onScreen = false
            val waiting = async { gate.awaitTurn { onScreen } }
            advanceTimeBy(200)
            runCurrent()
            assertFalse(waiting.isCompleted)

            onScreen = true
            advanceTimeBy(100)
            runCurrent()

            assertTrue(waiting.isCompleted)
            assertFalse(waiting.await().holdsSlot)
        }

    @Test
    fun releasingTwiceFreesTheSlotOnlyOnce() =
        runTest {
            val first = gate.awaitTurn { false }
            first.release()
            first.release()

            val second = gate.awaitTurn { false }
            val third = async { gate.awaitTurn { false } }
            advanceTimeBy(1_000)
            runCurrent()

            assertTrue(second.holdsSlot)
            assertFalse(third.isCompleted, "a double release must not let two videos prepare at once")
            third.cancel()
        }

    @Test
    fun releasingATurnWithoutTheSlotChangesNothing() =
        runTest {
            gate.awaitTurn { true }.release()
            val held = gate.awaitTurn { false }
            val waiting = async { gate.awaitTurn { false } }
            advanceTimeBy(1_000)
            runCurrent()

            assertTrue(held.holdsSlot)
            assertFalse(waiting.isCompleted)
            waiting.cancel()
        }
}
