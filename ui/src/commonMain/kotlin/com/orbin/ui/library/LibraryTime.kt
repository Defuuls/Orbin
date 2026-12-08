package com.orbin.ui.library

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Library times in [zone]. [clock] is the app clock, so tests and screenshots pin both the clock
 * and the zone instead of reading the device.
 */
class LibraryTime(
    val clock: Clock,
    val zone: TimeZone,
) {
    fun format(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone)
        return "${four(local.year)}-${two(local.month.ordinal + 1)}-${two(local.day)} " +
            "${two(local.hour)}:${two(local.minute)}"
    }

    /** The current local time, from [clock] in [zone]. */
    fun formatNow(): String = format(clock.now().toEpochMilliseconds())
}

/** Device zone. Call this when a screen is shown, not at process start. */
fun systemLibraryTime(): LibraryTime = LibraryTime(Clock.System, TimeZone.currentSystemDefault())

val LocalLibraryTime = staticCompositionLocalOf { systemLibraryTime() }

private const val YEAR_WIDTH = 4
private const val FIELD_WIDTH = 2

private fun four(value: Int): String = value.toString().padStart(YEAR_WIDTH, '0')

private fun two(value: Int): String = value.toString().padStart(FIELD_WIDTH, '0')
