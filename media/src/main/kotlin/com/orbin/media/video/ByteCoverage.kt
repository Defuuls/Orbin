package com.orbin.media.video

/** Inclusive downloaded spans, merged when they touch. */
internal class ByteCoverage {
    private val spans = mutableListOf<LongRange>()

    fun add(
        start: Long,
        endInclusive: Long,
    ) {
        if (endInclusive < start) return
        var mergedStart = start
        var mergedEnd = endInclusive
        val remaining = mutableListOf<LongRange>()
        for (span in spans) {
            val touches = span.last + 1 >= mergedStart && span.first <= mergedEnd + 1
            if (!touches) {
                remaining += span
            } else {
                mergedStart = minOf(mergedStart, span.first)
                mergedEnd = maxOf(mergedEnd, span.last)
            }
        }
        remaining += mergedStart..mergedEnd
        spans.clear()
        spans += remaining.sortedBy { it.first }
    }

    fun contains(index: Long): Boolean = spans.any { index in it }

    /** Exclusive end of the contiguous prefix that begins at byte 0. */
    fun prefixEnd(): Long {
        val first = spans.firstOrNull() ?: return 0L
        if (first.first > 0L) return 0L
        return first.last + 1L
    }

    fun clear() {
        spans.clear()
    }

    fun fractions(total: Long): List<Pair<Float, Float>> {
        if (total <= 0L) return emptyList()
        return spans.map { span ->
            (span.first.toFloat() / total.toFloat()) to ((span.last + 1L).toFloat() / total.toFloat())
        }
    }
}
