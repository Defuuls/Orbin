package com.orbin.core.model

import kotlin.time.Duration.Companion.milliseconds

private val REGEX_MATCH_DEADLINE = 100.milliseconds

/**
 * Java's matcher reads the input through [CharSequence.get]. Checking [clock] there aborts a
 * runaway expression once [REGEX_MATCH_DEADLINE] has passed; the match is treated as a miss.
 */
internal actual fun matchRegex(
    regex: Regex,
    input: CharSequence,
    clock: FilterClock,
): RegexMatchResult {
    val started = clock.mark()
    return try {
        if (regex.containsMatchIn(DeadlineCharSequence(input, started))) {
            RegexMatchResult.MATCH
        } else {
            RegexMatchResult.MISS
        }
    } catch (_: RegexDeadlineExceeded) {
        RegexMatchResult.DEADLINE
    } catch (_: StackOverflowError) {
        RegexMatchResult.MISS
    }
}

private class RegexDeadlineExceeded : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private class DeadlineCharSequence(
    private val source: CharSequence,
    private val started: FilterMark,
) : CharSequence {
    override val length: Int
        get() = source.length

    override fun get(index: Int): Char {
        if (started.elapsed() > REGEX_MATCH_DEADLINE) throw RegexDeadlineExceeded()
        return source[index]
    }

    override fun subSequence(
        startIndex: Int,
        endIndex: Int,
    ): CharSequence = DeadlineCharSequence(source.subSequence(startIndex, endIndex), started)
}
