package com.orbin.presentation.thread

private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 86_400_000L
private const val MINUTES_PER_HOUR = 60
private const val CIVIL_OFFSET = 719_468L
private const val ERA_DAYS = 146_097L
private const val YEAR_DAYS = 365
private const val CYCLE_4 = 1_460
private const val CYCLE_100 = 36_524
private const val DAYS_IN_CYCLE = 146_096
private const val MARCH_INDEX = 10
private const val MONTH_SHIFT = 3
private const val MONTH_BACK = 9
private const val FEBRUARY = 2

/**
 * Local clock time for a post, `yyyy-MM-dd HH:mm`.
 * [zoneOffsetMillis] is the device offset at [epochMillis]. Tests pass a fixed offset.
 */
internal fun formatLibraryTime(
    epochMillis: Long,
    zoneOffsetMillis: Int = localOffsetMillis(epochMillis),
): String = formatThreadTime(epochMillis + zoneOffsetMillis)

internal expect fun localOffsetMillis(epochMillis: Long): Int

/** Civil clock time for an instant already shifted into a zone, `yyyy-MM-dd HH:mm`. */
internal fun formatThreadTime(epochMillis: Long): String {
    val day = floorDiv(epochMillis, MILLIS_PER_DAY)
    val minuteOfDay = (floorMod(epochMillis, MILLIS_PER_DAY) / MILLIS_PER_MINUTE).toInt()
    val date = civil(day)
    val hour = minuteOfDay / MINUTES_PER_HOUR
    val minute = minuteOfDay % MINUTES_PER_HOUR
    return buildString {
        append(date.year.pad(YEAR_WIDTH))
        append('-')
        append(date.month.pad(PAIR_WIDTH))
        append('-')
        append(date.day.pad(PAIR_WIDTH))
        append(' ')
        append(hour.pad(PAIR_WIDTH))
        append(':')
        append(minute.pad(PAIR_WIDTH))
    }
}

private data class Civil(
    val year: Int,
    val month: Int,
    val day: Int,
)

/** Howard Hinnant's civil_from_days. [days] counts from 1970-01-01. */
private fun civil(days: Long): Civil {
    val z = days + CIVIL_OFFSET
    val era = z / ERA_DAYS
    val doe = (z - era * ERA_DAYS).toInt()
    val yoe = (doe - doe / CYCLE_4 + doe / CYCLE_100 - doe / DAYS_IN_CYCLE) / YEAR_DAYS
    var year = yoe + era.toInt() * ERA_YEARS
    val doy = doe - (YEAR_DAYS * yoe + yoe / LEAP_DIVISOR - yoe / CENTURY)
    val mp = (MONTH_NUMERATOR * doy + MONTH_BIAS) / MONTH_DENOMINATOR
    val day = doy - (MONTH_LENGTH * mp + MONTH_BIAS) / MONTH_PART + 1
    val month = mp + if (mp < MARCH_INDEX) MONTH_SHIFT else -MONTH_BACK
    if (month <= FEBRUARY) year += 1
    return Civil(year, month, day)
}

private fun floorDiv(
    value: Long,
    divisor: Long,
): Long {
    val quotient = value / divisor
    val remainder = value % divisor
    return if (remainder != 0L && value xor divisor < 0L) quotient - 1 else quotient
}

private fun floorMod(
    value: Long,
    divisor: Long,
): Long = value - floorDiv(value, divisor) * divisor

private fun Int.pad(width: Int): String = toString().padStart(width, '0')

private const val YEAR_WIDTH = 4
private const val PAIR_WIDTH = 2
private const val ERA_YEARS = 400
private const val LEAP_DIVISOR = 4
private const val CENTURY = 100
private const val MONTH_NUMERATOR = 5
private const val MONTH_BIAS = 2
private const val MONTH_DENOMINATOR = 153
private const val MONTH_LENGTH = 153
private const val MONTH_PART = 5
