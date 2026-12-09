package com.orbin.ui.library

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Clock
import kotlin.time.Instant

class LibraryTimeTest {
    @Test
    fun aMissingTimeIsBlank() {
        val time = libraryTime(TimeZone.UTC)
        assertEquals("", time.format(0))
        assertEquals("", time.format(-1))
    }

    @Test
    fun aKnownInstantFormatsInTheGivenZone() {
        val utc = libraryTime(TimeZone.UTC)
        assertEquals("1970-01-02 00:00", utc.format(86_400_000))
        assertEquals("2023-11-14 22:13", utc.format(INSTANT))
    }

    @Test
    fun theSameInstantRendersDifferentlyInTwoZones() {
        val newYork = libraryTime(TimeZone.of("America/New_York")).format(INSTANT)
        val tokyo = libraryTime(TimeZone.of("Asia/Tokyo")).format(INSTANT)
        assertEquals("2023-11-14 17:13", newYork)
        assertEquals("2023-11-15 07:13", tokyo)
        assertNotEquals(newYork, tokyo)
    }
}

private const val INSTANT = 1_700_000_000_000L

private fun libraryTime(zone: TimeZone): LibraryTime =
    LibraryTime(
        clock =
            object : Clock {
                override fun now(): Instant = Instant.fromEpochMilliseconds(INSTANT)
            },
        zone = zone,
    )
