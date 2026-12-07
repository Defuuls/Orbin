package com.orbin.ios

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ReaderUriHandlerTest {
    private val opened = mutableListOf<String>()

    @Test
    fun safeLinksOpenInTheSystemBrowserTrimmed() {
        ReaderUriHandler(external = { opened += it }).openUri(" https://example.org/a ")

        assertEquals(listOf("https://example.org/a"), opened)
    }

    @Test
    fun unsafeLinksOpenNowhere() {
        val handler = ReaderUriHandler(external = { opened += it })
        listOf("http://example.org", "javascript:alert(1)", "file:///x", "about:blank", "").forEach(handler::openUri)

        assertTrue(opened.isEmpty())
    }

    @Test
    fun strictEncryptedDnsStopsEveryLinkAndIsReadAtTapTime() {
        var allowed = false
        val handler = ReaderUriHandler(external = { opened += it }, allowsSystemNetworkFeatures = { allowed })

        handler.openUri("https://example.org/a")
        assertTrue(opened.isEmpty())

        allowed = true
        handler.openUri("https://example.org/a")
        assertEquals(listOf("https://example.org/a"), opened)
    }

    @Test
    fun retiringRunsOnceAndIsMarkedOnlyAfterItCompletes() =
        runTest {
            var done = false
            var clears = 0
            repeat(3) { retireOnce(isDone = { done }, markDone = { done = true }, clear = { clears++ }) }

            assertEquals(1, clears)
            assertTrue(done)
        }

    @Test
    fun aRetirementThatFailsIsTriedAgainNextTime() =
        runTest {
            var done = false
            var attempts = 0
            assertFailsWith<IllegalStateException> {
                retireOnce(isDone = { done }, markDone = { done = true }, clear = {
                    attempts++
                    error("store unavailable")
                })
            }
            assertEquals(false, done)

            retireOnce(isDone = { done }, markDone = { done = true }, clear = { attempts++ })
            assertEquals(2, attempts)
            assertTrue(done)
        }
}
