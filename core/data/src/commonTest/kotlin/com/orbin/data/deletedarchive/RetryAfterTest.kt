package com.orbin.data.deletedarchive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RetryAfterTest {
    @Test
    fun secondsHttpDateAndTheDefault() {
        val now = 1_000_000L
        assertEquals(now + 10_000L, retryDeadlineMillis("10", now))
        assertEquals(1_796_774_460_000L, retryDeadlineMillis("Wed, 09 Dec 2026 00:01:00 GMT", DATE_NOW))
        assertEquals(784_111_777_000L, parseHttpDateMillis("Sun, 06 Nov 1994 08:49:37 GMT"))
        assertNull(parseHttpDateMillis("soon"))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis(null, now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("soon", now))
    }

    private companion object {
        const val DATE_NOW = 1_796_774_400_000L
    }
}
