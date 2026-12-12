package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RetryAfterTest {
    // Fri, 11 Dec 2026 23:00:00 GMT.
    private val now = 1_797_030_000_000L

    @Test
    fun secondsAreReadAsMilliseconds() {
        assertEquals(120_000, RetryAfter.parseMs("120", now))
        assertEquals(0, RetryAfter.parseMs("0", now))
        assertEquals(7_000, RetryAfter.parseMs("007", now))
    }

    @Test
    fun surroundingWhitespaceIsIgnored() {
        assertEquals(5_000, RetryAfter.parseMs("  5 \t", now))
    }

    @Test
    fun absentOrBlankIsNull() {
        assertNull(RetryAfter.parseMs(null, now))
        assertNull(RetryAfter.parseMs("", now))
        assertNull(RetryAfter.parseMs("   ", now))
    }

    @Test
    fun junkIsNull() {
        for (junk in listOf("soon", "-5", "1.5", "5s", "+5", "0x10", "12 34", "∞")) {
            assertNull(RetryAfter.parseMs(junk, now), junk)
        }
    }

    @Test
    fun hugeSecondsSaturateInsteadOfOverflowing() {
        assertEquals(Long.MAX_VALUE, RetryAfter.parseMs("9".repeat(40), now))
        assertEquals(Long.MAX_VALUE, RetryAfter.parseMs("9223372036854775807", now))
        assertEquals(9_223_372_036_854_775_000, RetryAfter.parseMs("9223372036854775", now))
    }

    @Test
    fun anImfFixdateIsTheWaitUntilThatTime() {
        assertEquals(90_000, RetryAfter.parseMs("Fri, 11 Dec 2026 23:01:30 GMT", now))
    }

    @Test
    fun aDateInThePastIsAWaitOfZero() {
        assertEquals(0, RetryAfter.parseMs("Fri, 11 Dec 2026 22:59:59 GMT", now))
        assertEquals(0, RetryAfter.parseMs("Sun, 06 Nov 1994 08:49:37 GMT", now))
    }

    @Test
    fun theRfcExampleDateIsTheKnownInstant() {
        assertEquals(784_111_777_000, RetryAfter.parseImfFixdate("Sun, 06 Nov 1994 08:49:37 GMT"))
    }

    @Test
    fun theEpochAndLeapDaysLandOnTheRightDay() {
        assertEquals(0, RetryAfter.daysFromEpoch(1970, 1, 1))
        assertEquals(-1, RetryAfter.daysFromEpoch(1969, 12, 31))
        assertEquals(11_016, RetryAfter.daysFromEpoch(2000, 2, 29))
        assertEquals(11_017, RetryAfter.daysFromEpoch(2000, 3, 1))
        assertEquals(20_798, RetryAfter.daysFromEpoch(2026, 12, 11))
    }

    @Test
    fun impossibleDatesAreNull() {
        for (bad in listOf(
            "Sat, 29 Feb 2025 00:00:00 GMT",
            "Thu, 31 Apr 2026 00:00:00 GMT",
            "Fri, 00 Dec 2026 00:00:00 GMT",
            "Fri, 11 Dec 2026 24:00:00 GMT",
            "Fri, 11 Dec 2026 23:60:00 GMT",
            "Fri, 11 Dec 2026 23:00:61 GMT",
            "Fri, 11 Foo 2026 23:00:00 GMT",
            "Xyz, 11 Dec 2026 23:00:00 GMT",
        )) {
            assertNull(RetryAfter.parseImfFixdate(bad), bad)
        }
    }

    @Test
    fun aLeapDayInALeapYearIsValid() {
        assertEquals(
            RetryAfter.daysFromEpoch(2028, 2, 29) * 86_400_000,
            RetryAfter.parseImfFixdate("Tue, 29 Feb 2028 00:00:00 GMT"),
        )
    }

    @Test
    fun obsoleteDateFormsAndOtherZonesAreNull() {
        for (obsolete in listOf(
            "Sunday, 06-Nov-94 08:49:37 GMT",
            "Sun Nov  6 08:49:37 1994",
            "Fri, 11 Dec 2026 23:00:00 UTC",
            "Fri, 11 Dec 2026 23:00:00 +0000",
            "Fri,11 Dec 2026 23:00:00 GMT",
        )) {
            assertNull(RetryAfter.parseMs(obsolete, now), obsolete)
        }
    }
}
