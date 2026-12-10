package com.orbin.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The request helper every host uses: each request runs once, in order, and only while shown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HandleRequestsTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** A screen's request slot: set by the screen, cleared by consume. */
    private var request by mutableStateOf<String?>(null)
    private val handled = mutableListOf<String>()
    private var consumed = 0

    private fun show(visible: () -> Boolean = { true }) {
        composeRule.setContent {
            if (visible()) {
                HandleRequests(request, consume = {
                    consumed++
                    request = null
                }) { handled += it }
            }
        }
    }

    @Test
    fun aRequestIsHandledOnceThenConsumed() {
        show()
        request = "open"
        composeRule.waitForIdle()

        assertEquals(listOf("open"), handled)
        assertEquals(1, consumed)
        assertEquals(null, request)
    }

    @Test
    fun noRequestDoesNothing() {
        show()
        composeRule.waitForIdle()

        assertEquals(emptyList(), handled)
        assertEquals(0, consumed)
    }

    @Test
    fun requestsInARowAreEachHandledInOrder() {
        show()
        request = "first"
        composeRule.waitForIdle()
        request = "second"
        composeRule.waitForIdle()
        request = "first"
        composeRule.waitForIdle()

        assertEquals(listOf("first", "second", "first"), handled)
        assertEquals(3, consumed)
    }

    @Test
    fun recomposingDoesNotRunARequestAgain() {
        var tick by mutableIntStateOf(0)
        val keep = mutableListOf<String>()
        composeRule.setContent {
            // Reading tick recomposes this scope without changing the request.
            tick.let { _ ->
                HandleRequests(request, consume = { consumed++ }) { keep += it }
            }
        }
        request = "open"
        composeRule.waitForIdle()
        repeat(3) {
            tick++
            composeRule.waitForIdle()
        }

        assertEquals(listOf("open"), keep)
        assertEquals(1, consumed)
    }

    @Test
    fun aRequestArrivingAfterTheScreenClosedIsNotRun() {
        var visible by mutableStateOf(true)
        show { visible }
        composeRule.waitForIdle()
        visible = false
        composeRule.waitForIdle()
        request = "late"
        composeRule.waitForIdle()

        assertEquals(emptyList(), handled)
        assertEquals(0, consumed)
        assertEquals("late", request)
    }

    @Test
    fun theLatestHandlerIsUsed() {
        var label by mutableStateOf("old")
        composeRule.setContent {
            val prefix = label
            HandleRequests(request, consume = { request = null }) { handled += "$prefix:$it" }
        }
        label = "new"
        composeRule.waitForIdle()
        request = "open"
        composeRule.waitForIdle()

        assertEquals(listOf("new:open"), handled)
    }
}
