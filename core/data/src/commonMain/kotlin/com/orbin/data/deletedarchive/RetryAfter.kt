package com.orbin.data.deletedarchive

/** How long to wait when an archive sends no usable `Retry-After`. */
internal const val DEFAULT_RETRY_MILLIS: Long = 60_000L

private const val MILLIS_PER_SECOND = 1_000L

private val HTTP_DATE =
    Regex(
        "^(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun), (\\d{2}) " +
            "(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec) " +
            "(\\d{4}) (\\d{2}):(\\d{2}):(\\d{2}) GMT$",
        RegexOption.IGNORE_CASE,
    )

private val MONTHS =
    listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/**
 * Absolute time, in epoch millis, before which this archive must not be contacted again.
 *
 * [header] is the raw `Retry-After` value: a delay in seconds, or an HTTP date. Anything else,
 * including a missing header, waits [DEFAULT_RETRY_MILLIS].
 */
internal fun retryDeadlineMillis(
    header: String?,
    nowMillis: Long,
): Long {
    val raw = header?.trim().orEmpty()
    val seconds = raw.toLongOrNull()
    if (seconds != null) return nowMillis + seconds.coerceAtLeast(0L) * MILLIS_PER_SECOND
    val date = if (raw.isEmpty()) null else parseHttpDateMillis(raw)
    return date ?: (nowMillis + DEFAULT_RETRY_MILLIS)
}

/** IMF-fixdate (`Sun, 06 Nov 1994 08:49:37 GMT`), or null when [value] is not one. */
@Suppress("MagicNumber")
internal fun parseHttpDateMillis(value: String): Long? {
    val match = HTTP_DATE.matchEntire(value.trim()) ?: return null
    val day = match.groupValues[1].toInt()
    val month = MONTHS.indexOf(match.groupValues[2].lowercase()) + 1
    val year = match.groupValues[3].toInt()
    val hour = match.groupValues[4].toInt()
    val minute = match.groupValues[5].toInt()
    val second = match.groupValues[6].toInt()
    val dateOk = month in 1..12 && day in 1..31
    val clockOk = hour in 0..23 && minute in 0..59 && second in 0..60
    if (!dateOk || !clockOk) return null
    return utcEpochMillis(year, month, day, hour, minute, second)
}

/** UTC civil time as epoch millis. Seconds may be 60 for a leap second; it is kept as 60. */
@Suppress("MagicNumber")
internal fun utcEpochMillis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    second: Int,
): Long {
    val yearOfEra = year - if (month <= 2) 1 else 0
    val era = yearOfEra.floorDiv(400)
    val yearInEra = yearOfEra - era * 400
    val shiftedMonth = month + if (month > 2) -3 else 9
    val dayOfYear = (153 * shiftedMonth + 2) / 5 + day - 1
    val dayOfEra = yearInEra * 365 + yearInEra / 4 - yearInEra / 100 + dayOfYear
    val days = era.toLong() * 146097L + dayOfEra.toLong() - 719468L
    val secondsOfDay = hour * 3600L + minute * 60L + second
    return (days * 86400L + secondsOfDay) * MILLIS_PER_SECOND
}
