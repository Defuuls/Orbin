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
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("-5", now))
        assertEquals(now + MAX_RETRY_SECONDS * 1_000L, retryDeadlineMillis("9223372036854775807", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("not a delay", now))
        assertEquals(Long.MAX_VALUE, retryDeadlineMillis("10", Long.MAX_VALUE - 1_000L))
        val day = MAX_RETRY_SECONDS * 1_000L
        assertEquals(DATE_NOW + day, retryDeadlineMillis("Thu, 01 Jan 2099 00:00:00 GMT", DATE_NOW))
        assertEquals(DATE_NOW + day, retryDeadlineMillis("Thu, 10 Dec 2026 00:00:00 GMT", DATE_NOW))
        assertEquals(DATE_NOW + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("Sun, 06 Nov 1994 08:49:37 GMT", DATE_NOW))
        assertEquals(DATE_NOW + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("Wed, 09 Dec 2026 00:00:00 GMT", DATE_NOW))
    }

    @Test
    fun zeroSecondsUsesTheDefault() {
        val now = 1_000_000L
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("0", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("00", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("+0", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis(" 0 ", now))
    }

    @Test
    fun anHttpDateInThePastUsesTheDefault() {
        assertEquals(
            DATE_NOW + DEFAULT_RETRY_MILLIS,
            retryDeadlineMillis("Sun, 06 Nov 1994 08:49:37 GMT", DATE_NOW),
        )
    }

    @Test
    fun aNegativeValueUsesTheDefault() {
        val now = 1_000_000L
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("-1", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("-5", now))
    }

    @Test
    fun aNonNumericValueUsesTheDefault() {
        val now = 1_000_000L
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("soon", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("1.5", now))
    }

    @Test
    fun anEmptyValueUsesTheDefault() {
        val now = 1_000_000L
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("", now))
        assertEquals(now + DEFAULT_RETRY_MILLIS, retryDeadlineMillis("   ", now))
    }

    @Test
    fun aVeryLargeSecondsValueIsCapped() {
        val now = 1_000_000L
        val cap = MAX_RETRY_SECONDS * 1_000L
        assertEquals(now + cap, retryDeadlineMillis("9223372036854775807", now))
        assertEquals(now + cap, retryDeadlineMillis("${MAX_RETRY_SECONDS + 1}", now))
    }

    @Test
    fun aFarFutureHttpDateIsCapped() {
        val cap = MAX_RETRY_SECONDS * 1_000L
        assertEquals(DATE_NOW + cap, retryDeadlineMillis("Thu, 01 Jan 2099 00:00:00 GMT", DATE_NOW))
    }

    private companion object {
        const val DATE_NOW = 1_796_774_400_000L
    }
}
