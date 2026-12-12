package com.orbin.playback.android

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerBufferingTest {
    /** Literal values, so an accidental change to a constant fails here. */
    @Test
    fun theLimitsAreTheApprovedOnes() {
        assertThat(PlayerBuffering.START_MS).isEqualTo(500)
        assertThat(PlayerBuffering.RESUME_AFTER_REBUFFER_MS).isEqualTo(1_000)
        assertThat(PlayerBuffering.MIN_AHEAD_MS).isEqualTo(5_000)
        assertThat(PlayerBuffering.MAX_AHEAD_MS).isEqualTo(15_000)
        assertThat(PlayerBuffering.MAX_BYTES).isEqualTo(8 * 1024 * 1024)
    }

    @Test
    fun theLimitsAreConsistent() {
        assertThat(PlayerBuffering.START_MS).isAtMost(PlayerBuffering.RESUME_AFTER_REBUFFER_MS)
        assertThat(PlayerBuffering.RESUME_AFTER_REBUFFER_MS).isAtMost(PlayerBuffering.MIN_AHEAD_MS)
        assertThat(PlayerBuffering.MIN_AHEAD_MS).isAtMost(PlayerBuffering.MAX_AHEAD_MS)
    }

    @Test
    fun eachCallMakesAFreshLoadControl() {
        assertThat(PlayerBuffering.loadControl()).isNotSameInstanceAs(PlayerBuffering.loadControl())
    }
}
