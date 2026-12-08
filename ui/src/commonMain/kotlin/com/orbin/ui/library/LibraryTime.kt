package com.orbin.ui.library

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
private const val SECONDS_PER_DAY = 86_400L
private const val UNIX_TO_CIVIL = 719_468L
private const val ERA_DAYS = 146_097L
private const val YEAR_DAYS = 365
private const val LEAP_CYCLE = 1_460
private const val CENTURY_CYCLE = 36_524
private const val ERA_YEARS = 400
private const val MONTH_COUNT = 12
private const val MARCH = 3
private const val TWO_DIGITS = 10

/** Absolute UTC time, so a row reads the same on every device. Blank when the record has no time. */
internal fun formatLibraryTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val seconds = epochMillis / MILLIS_PER_SECOND
    val days = seconds / SECONDS_PER_DAY
    val clock = seconds % SECONDS_PER_DAY
    val hour = clock / SECONDS_PER_HOUR
    val minute = (clock % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val (year, month, day) = civilFromUnixDays(days)
    return "$year-${two(month)}-${two(day)} ${two(hour.toInt())}:${two(minute.toInt())}"
}

private fun two(value: Int): String = if (value < TWO_DIGITS) "0$value" else value.toString()

/** Howard Hinnant's civil_from_days, shifted so day 0 is 1970-01-01. */
@Suppress("MagicNumber")
private fun civilFromUnixDays(unixDays: Long): Triple<Int, Int, Int> {
    val shifted = unixDays + UNIX_TO_CIVIL
    val era = if (shifted >= 0) shifted / ERA_DAYS else (shifted - (ERA_DAYS - 1)) / ERA_DAYS
    val dayOfEra = (shifted - era * ERA_DAYS).toInt()
    val yearOfEra =
        (dayOfEra - dayOfEra / LEAP_CYCLE + dayOfEra / CENTURY_CYCLE - dayOfEra / (ERA_DAYS.toInt() - 1)) / YEAR_DAYS
    var year = yearOfEra + era.toInt() * ERA_YEARS
    val dayOfYear = dayOfEra - (YEAR_DAYS * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val monthPart = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * monthPart + 2) / 5 + 1
    val month = monthPart + if (monthPart < MONTH_COUNT - 2) MARCH else -9
    if (month <= 2) year += 1
    return Triple(year, month, day)
}
