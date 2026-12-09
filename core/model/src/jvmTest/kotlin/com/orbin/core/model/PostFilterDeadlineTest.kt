package com.orbin.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime

class PostFilterDeadlineTest {
    @Test
    fun thePerCallDeadlineAbortsAMatchThatIsStillReading() {
        val input = SlowText(length = 400, pauseMillis = 5)
        val elapsed = measureTime { assertFalse(containsRegexMatch(Regex("(a+)+$"), input)) }
        assertTrue("deadline returned before it was due, elapsed $elapsed", elapsed >= 80.milliseconds)
        assertTrue("deadline let the match run on, elapsed $elapsed reads ${input.reads}", elapsed < 400.milliseconds)
        assertTrue(input.reads < input.length)
    }

    private class SlowText(
        override val length: Int,
        private val pauseMillis: Long,
    ) : CharSequence {
        var reads: Int = 0

        override fun get(index: Int): Char {
            reads++
            java.lang.Thread.sleep(pauseMillis)
            return 'a'
        }

        override fun subSequence(
            startIndex: Int,
            endIndex: Int,
        ): CharSequence = SlowText(endIndex - startIndex, pauseMillis)
    }
}
