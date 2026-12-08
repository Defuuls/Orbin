package com.orbin.presentation.thread

import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone

internal actual fun localOffsetMillis(epochMillis: Long): Int {
    val seconds = epochMillis.toDouble() / MILLIS_PER_SECOND
    val date = NSDate.dateWithTimeIntervalSince1970(seconds)
    return NSTimeZone.localTimeZone.secondsFromGMTForDate(date).toInt() * MILLIS_PER_SECOND
}

private const val MILLIS_PER_SECOND = 1000
