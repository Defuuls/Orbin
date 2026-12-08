package com.orbin.ui.library

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryTimeTest {
    @Test
    fun aMissingTimeIsBlankAndTheNextDayIsCivil() {
        assertEquals("", formatLibraryTime(0))
        assertEquals("", formatLibraryTime(-1))
        assertEquals("1970-01-02 00:00", formatLibraryTime(86_400_000))
    }

    @Test
    fun aKnownInstantFormatsInUtc() {
        assertEquals("2023-11-14 22:13", formatLibraryTime(1_700_000_000_000))
    }
}
