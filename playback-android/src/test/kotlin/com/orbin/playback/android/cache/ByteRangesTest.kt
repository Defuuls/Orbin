package com.orbin.playback.android.cache

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class ByteRangesTest {
    private fun of(vararg pairs: Pair<Long, Long>) = pairs.fold(ByteRanges.EMPTY) { r, (s, e) -> r.plus(s, e) }

    @Test
    fun emptyHasNothing() {
        val empty = ByteRanges.EMPTY
        assertThat(empty.isEmpty).isTrue()
        assertThat(empty.prefixEnd).isEqualTo(0)
        assertThat(empty.storedBytes).isEqualTo(0)
        assertThat(empty.contiguousFrom(0)).isEqualTo(0)
        assertThat(empty.coversPrefix(0)).isTrue()
        assertThat(empty.coversPrefix(1)).isFalse()
    }

    @Test
    fun overlappingAndAdjacentRangesMerge() {
        assertThat(of(0L to 10L, 10L to 20L).ranges).containsExactly(0L until 20L)
        assertThat(of(0L to 10L, 5L to 15L).ranges).containsExactly(0L until 15L)
        assertThat(of(20L to 30L, 0L to 10L, 9L to 21L).ranges).containsExactly(0L until 30L)
    }

    @Test
    fun separateRangesStaySortedWithGaps() {
        val ranges = of(100L to 200L, 0L to 10L, 50L to 60L)
        assertThat(ranges.ranges).containsExactly(0L until 10L, 50L until 60L, 100L until 200L).inOrder()
        assertThat(ranges.storedBytes).isEqualTo(120)
        assertThat(ranges.prefixEnd).isEqualTo(10)
    }

    @Test
    fun aRangeSpanningSeveralSwallowsThem() {
        assertThat(of(0L to 10L, 20L to 30L, 40L to 50L, 5L to 45L).ranges).containsExactly(0L until 50L)
    }

    @Test
    fun contiguousFromCountsToTheEndOfTheContainingRange() {
        val ranges = of(0L to 10L, 50L to 60L)
        assertThat(ranges.contiguousFrom(0)).isEqualTo(10)
        assertThat(ranges.contiguousFrom(9)).isEqualTo(1)
        assertThat(ranges.contiguousFrom(10)).isEqualTo(0)
        assertThat(ranges.contiguousFrom(55)).isEqualTo(5)
        assertThat(ranges.contiguousFrom(60)).isEqualTo(0)
    }

    @Test
    fun prefixEndNeedsByteZero() {
        assertThat(of(1L to 10L).prefixEnd).isEqualTo(0)
    }

    @Test
    fun nextStartFindsTheFollowingRange() {
        val ranges = of(0L to 10L, 50L to 60L)
        assertThat(ranges.nextStartAtOrAfter(1)).isEqualTo(50)
        assertThat(ranges.nextStartAtOrAfter(50)).isEqualTo(50)
        assertThat(ranges.nextStartAtOrAfter(51)).isNull()
    }

    @Test
    fun emptyOrInvertedRangesChangeNothing() {
        val ranges = of(0L to 10L)
        assertThat(ranges.plus(5, 5)).isEqualTo(ranges)
        assertThat(ranges.plus(8, 3)).isEqualTo(ranges)
    }

    @Test
    fun aNegativeStartIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { ByteRanges.EMPTY.plus(-1, 5) }
    }

    @Test
    fun equalityAndTextFollowTheRanges() {
        assertThat(of(0L to 5L)).isEqualTo(of(0L to 2L, 2L to 5L))
        assertThat(of(0L to 5L).hashCode()).isEqualTo(of(0L to 5L).hashCode())
        assertThat(of(0L to 5L, 7L to 9L).toString()).isEqualTo("ByteRanges(0..<5, 7..<9)")
    }
}
