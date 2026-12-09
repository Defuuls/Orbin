package com.orbin.core.model

import kotlin.time.Duration

/** A clock whose [now] only changes when a test sets it. */
class ManualFilterClock(
    var now: Duration = Duration.ZERO,
) : FilterClock {
    override fun mark(): FilterMark {
        val origin = now
        return FilterMark { now - origin }
    }
}
