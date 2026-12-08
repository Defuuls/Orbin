package com.orbin.presentation.thread

internal actual fun localOffsetMillis(epochMillis: Long): Int =
    java.util.TimeZone
        .getDefault()
        .getOffset(epochMillis)
