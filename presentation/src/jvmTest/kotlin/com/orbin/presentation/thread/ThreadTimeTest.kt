package com.orbin.presentation.thread

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import java.util.TimeZone as JavaTimeZone

class ThreadTimeTest {
    @Test
    fun formatLibraryTimePassesTheSystemZoneThrough() {
        val previous = JavaTimeZone.getDefault()
        try {
            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone("Pacific/Chatham"))
            val system = TimeZone.currentSystemDefault()
            val shown = formatLibraryTime(0)
            assertEquals(formatLibraryTime(0, system), shown)
            assertNotEquals(formatLibraryTime(0, TimeZone.UTC), shown)
            assertNotEquals(formatLibraryTime(0, TimeZone.of("UTC+05:00")), shown)
        } finally {
            JavaTimeZone.setDefault(previous)
        }
    }
}
