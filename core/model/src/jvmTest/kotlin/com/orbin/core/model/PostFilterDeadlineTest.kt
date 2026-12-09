package com.orbin.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

class PostFilterDeadlineTest {
    @Test
    fun thePerCallDeadlineAbortsWhenTheInjectedClockPassesIt() {
        val clock = ManualFilterClock()
        val input =
            object : CharSequence {
                override val length: Int = 8

                override fun get(index: Int): Char {
                    clock.now += 60.milliseconds
                    return 'a'
                }

                override fun subSequence(
                    startIndex: Int,
                    endIndex: Int,
                ): CharSequence = this
            }
        assertEquals(
            RegexMatchResult.DEADLINE,
            matchRegex(Regex("(a+)+$"), input, clock),
        )
    }
}
