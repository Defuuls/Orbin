package com.orbin.presentation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Runs [test] with a test main dispatcher, the clock [runTest] controls. */
@OptIn(ExperimentalCoroutinesApi::class)
fun runOnMain(test: suspend TestScope.() -> Unit) =
    runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            test()
        } finally {
            Dispatchers.resetMain()
        }
    }
