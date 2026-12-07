package com.orbin.ios

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class) // runCurrent.
class LockedExitCleanupTest {
    @Test
    fun leavingWithTheLockOnEmptiesTheWebCache() =
        runTest {
            var emptied = 0
            LockedExitCleanup(this) { emptied++ }.onLeavingApp(lockEnabled = true)
            runCurrent()

            assertEquals(1, emptied)
        }

    @Test
    fun leavingWithTheLockOffKeepsTheCache() =
        runTest {
            var emptied = 0
            LockedExitCleanup(this) { emptied++ }.onLeavingApp(lockEnabled = false)
            runCurrent()

            assertEquals(0, emptied)
        }

    @Test
    fun aFailedCleanupNeitherCrashesNorStopsTheNextExit() =
        runTest {
            var attempts = 0
            val cleanup =
                LockedExitCleanup(this) {
                    attempts++
                    if (attempts == 1) error("disk busy")
                }
            cleanup.onLeavingApp(lockEnabled = true)
            runCurrent()
            cleanup.onLeavingApp(lockEnabled = true)
            runCurrent()

            assertEquals(2, attempts)
        }
}
