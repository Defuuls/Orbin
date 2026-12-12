package com.orbin.playback.android.cache

/**
 * Which bytes of one object are stored: sorted, non-overlapping, non-adjacent half-open ranges
 * `[start, end)`. Immutable; [plus] returns the merged result.
 */
class ByteRanges private constructor(
    /** Alternating starts and ends: `[s0, e0, s1, e1, …]`, sorted, with gaps between ranges. */
    private val bounds: LongArray,
) {
    val isEmpty: Boolean get() = bounds.isEmpty()

    /** Every stored range as `start until end`. */
    val ranges: List<LongRange> get() = (bounds.indices step 2).map { bounds[it] until bounds[it + 1] }

    /** Total bytes stored. */
    val storedBytes: Long get() = (bounds.indices step 2).sumOf { bounds[it + 1] - bounds[it] }

    /** The end of the range that starts at byte 0, or 0 when byte 0 is not stored. */
    val prefixEnd: Long get() = if (bounds.isNotEmpty() && bounds[0] == 0L) bounds[1] else 0L

    /**
     * How many bytes are stored contiguously from [position], or 0 when [position] itself is not
     * stored.
     */
    fun contiguousFrom(position: Long): Long {
        for (i in bounds.indices step 2) {
            if (position < bounds[i]) return 0
            if (position < bounds[i + 1]) return bounds[i + 1] - position
        }
        return 0
    }

    /** The start of the first stored range at or after [position], or null when there is none. */
    fun nextStartAtOrAfter(position: Long): Long? =
        (bounds.indices step 2).map { bounds[it] }.firstOrNull {
            it >=
                position
        }

    /** These ranges with `[start, end)` added. An empty or inverted range changes nothing. */
    fun plus(
        start: Long,
        end: Long,
    ): ByteRanges {
        require(start >= 0) { "start must not be negative, was $start" }
        if (end <= start) return this
        val merged = ArrayList<Long>(bounds.size + 2)
        var newStart = start
        var newEnd = end
        var placed = false
        for (i in bounds.indices step 2) {
            val s = bounds[i]
            val e = bounds[i + 1]
            when {
                e < newStart -> merged += listOf(s, e)
                s > newEnd -> {
                    if (!placed) {
                        merged += listOf(newStart, newEnd)
                        placed = true
                    }
                    merged += listOf(s, e)
                }
                else -> {
                    newStart = minOf(newStart, s)
                    newEnd = maxOf(newEnd, e)
                }
            }
        }
        if (!placed) merged += listOf(newStart, newEnd)
        return ByteRanges(merged.toLongArray())
    }

    /** True when every byte of `[0, length)` is stored. */
    fun coversPrefix(length: Long): Boolean = length == 0L || prefixEnd >= length

    override fun equals(other: Any?): Boolean = other is ByteRanges && bounds.contentEquals(other.bounds)

    override fun hashCode(): Int = bounds.contentHashCode()

    override fun toString(): String =
        ranges.joinToString(prefix = "ByteRanges(", postfix = ")") {
            "${it.first}..<${it.last + 1}"
        }

    companion object {
        val EMPTY = ByteRanges(LongArray(0))
    }
}
