package com.orbin.presentation.thread

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A post's clock time, `yyyy-MM-dd HH:mm`.
 * Shown in the device's local zone on purpose. Tests pass a fixed [zone].
 */
internal fun formatLibraryTime(
    epochMillis: Long,
    zone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone)
    return buildString {
        append(local.year.pad(YEAR_WIDTH))
        append('-')
        append((local.month.ordinal + 1).pad(PAIR_WIDTH))
        append('-')
        append(local.day.pad(PAIR_WIDTH))
        append(' ')
        append(local.hour.pad(PAIR_WIDTH))
        append(':')
        append(local.minute.pad(PAIR_WIDTH))
    }
}

private fun Int.pad(width: Int): String = toString().padStart(width, '0')

private const val YEAR_WIDTH = 4
private const val PAIR_WIDTH = 2
