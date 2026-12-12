package com.orbin.playback

/**
 * Reads an HTTP `Retry-After` value, the server's hint for the 429 countdown. One parser for every
 * caller: the Android engine reads it from a failed load, and the loopback server reads it from the
 * origin.
 *
 * Both forms in RFC 9110 section 10.2.3 are accepted: a whole number of seconds (`120`) and an
 * IMF-fixdate (`Fri, 11 Dec 2026 23:00:00 GMT`). The two obsolete date forms are not accepted.
 * Anything that is not one of these is treated as absent, which leaves the spec's 5 s minimum wait
 * in charge ([RateLimitWait]).
 */
object RetryAfter {
    /**
     * The wait in milliseconds, never negative, or null when [value] is absent or unreadable.
     * [nowEpochMs] is the current wall-clock time, used only for the date form; a date in the past
     * is a wait of zero.
     */
    fun parseMs(
        value: String?,
        nowEpochMs: Long,
    ): Long? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text.all { it in '0'..'9' }) return secondsToMs(text)
        val dateMs = parseImfFixdate(text) ?: return null
        return (dateMs - nowEpochMs).coerceAtLeast(0)
    }

    /** Whole seconds, saturating rather than overflowing for absurd values. */
    private fun secondsToMs(digits: String): Long {
        val seconds = digits.trimStart('0').ifEmpty { "0" }
        if (seconds.length > MAX_SECONDS_DIGITS) return Long.MAX_VALUE
        val parsed = seconds.toLong()
        return if (parsed > Long.MAX_VALUE / MS_PER_SECOND) Long.MAX_VALUE else parsed * MS_PER_SECOND
    }

    /** `Sun, 06 Nov 1994 08:49:37 GMT`, exactly, as epoch milliseconds; null when it is anything else. */
    internal fun parseImfFixdate(text: String): Long? {
        val match = IMF_FIXDATE.matchEntire(text) ?: return null
        val fields = match.groupValues
        val month = MONTHS.indexOf(fields[MONTH_GROUP]) + 1
        val year = fields[YEAR_GROUP].toInt()
        val day = fields[DAY_GROUP].toInt()
        val hour = fields[HOUR_GROUP].toInt()
        val minute = fields[MINUTE_GROUP].toInt()
        val second = fields[SECOND_GROUP].toInt()
        val dateValid =
            fields[DAY_NAME_GROUP] in DAY_NAMES && month in 1..MONTHS_PER_YEAR && day in 1..daysInMonth(year, month)
        val timeValid = hour <= MAX_HOUR && minute <= MAX_MINUTE && second <= MAX_SECOND
        if (!dateValid || !timeValid) return null
        val days = daysFromEpoch(year, month, day)
        val seconds = ((days * HOURS_PER_DAY + hour) * MINUTES_PER_HOUR + minute) * SECONDS_PER_MINUTE + second
        return seconds * MS_PER_SECOND
    }

    /** Days from 1970-01-01 to the given civil date in the proleptic Gregorian calendar. */
    internal fun daysFromEpoch(
        year: Int,
        month: Int,
        day: Int,
    ): Long {
        // March-based year, so the leap day falls at the end of the counted year.
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = (if (y >= 0) y else y - (DAYS_PER_ERA_YEARS - 1)) / DAYS_PER_ERA_YEARS
        val yearOfEra = y - era * DAYS_PER_ERA_YEARS
        val shiftedMonth = (month + MONTHS_PER_YEAR - MARCH) % MONTHS_PER_YEAR
        val dayOfYear = (DAYS_IN_FIVE_MONTHS * shiftedMonth + 2) / FIVE_MONTHS + day - 1
        val dayOfEra = yearOfEra * DAYS_PER_YEAR + yearOfEra / LEAP_EVERY - yearOfEra / NO_LEAP_EVERY + dayOfYear
        return era * DAYS_PER_ERA + dayOfEra - DAYS_FROM_YEAR_ZERO_TO_EPOCH
    }

    private fun daysInMonth(
        year: Int,
        month: Int,
    ): Int = if (month == FEBRUARY_MONTH && isLeap(year)) LEAP_FEBRUARY else DAYS_IN_MONTH[month - 1]

    private fun isLeap(year: Int): Boolean =
        (year % LEAP_EVERY == 0L && year % NO_LEAP_EVERY != 0L) || year % DAYS_PER_ERA_YEARS == 0L

    private val IMF_FIXDATE =
        Regex("""([A-Za-z]{3}), (\d{2}) ([A-Za-z]{3}) (\d{4}) (\d{2}):(\d{2}):(\d{2}) GMT""")
    private val DAY_NAMES = setOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private const val MS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val MINUTES_PER_HOUR = 60L
    private const val HOURS_PER_DAY = 24L
    private const val MAX_HOUR = 23
    private const val MAX_MINUTE = 59

    /** 60 allows a leap second, which IMF-fixdate permits. */
    private const val MAX_SECOND = 60

    /** 18 digits always fit in a Long; more saturate. */
    private const val MAX_SECONDS_DIGITS = 18

    private const val MONTHS_PER_YEAR = 12
    private const val MARCH = 3
    private const val DAYS_IN_FIVE_MONTHS = 153
    private const val FIVE_MONTHS = 5
    private const val DAYS_PER_YEAR = 365L
    private const val LEAP_EVERY = 4L
    private const val NO_LEAP_EVERY = 100L
    private const val DAYS_PER_ERA_YEARS = 400L
    private const val DAYS_PER_ERA = 146_097L
    private const val DAYS_FROM_YEAR_ZERO_TO_EPOCH = 719_468L
    private const val FEBRUARY_MONTH = 2
    private const val LEAP_FEBRUARY = 29

    /** Days in each month of a common year. */
    private val DAYS_IN_MONTH = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

    private const val DAY_NAME_GROUP = 1
    private const val DAY_GROUP = 2
    private const val MONTH_GROUP = 3
    private const val YEAR_GROUP = 4
    private const val HOUR_GROUP = 5
    private const val MINUTE_GROUP = 6
    private const val SECOND_GROUP = 7
}
