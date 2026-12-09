package com.orbin.core.model

private const val REGEX_MATCH_DEADLINE_NANOS = 100L * 1_000_000L

/**
 * Java's matcher reads the input through [CharSequence.get]. Checking the clock there aborts a
 * runaway expression once [REGEX_MATCH_DEADLINE_NANOS] has passed; the match is treated as a miss.
 */
internal actual fun containsRegexMatch(
    regex: Regex,
    input: CharSequence,
): Boolean {
    val deadlineNanos = System.nanoTime() + REGEX_MATCH_DEADLINE_NANOS
    return try {
        regex.containsMatchIn(DeadlineCharSequence(input, deadlineNanos))
    } catch (_: RegexDeadlineExceeded) {
        false
    } catch (_: StackOverflowError) {
        false
    }
}

private class RegexDeadlineExceeded : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private class DeadlineCharSequence(
    private val source: CharSequence,
    private val deadlineNanos: Long,
) : CharSequence {
    override val length: Int
        get() = source.length

    override fun get(index: Int): Char {
        if (System.nanoTime() > deadlineNanos) throw RegexDeadlineExceeded()
        return source[index]
    }

    override fun subSequence(
        startIndex: Int,
        endIndex: Int,
    ): CharSequence = DeadlineCharSequence(source.subSequence(startIndex, endIndex), deadlineNanos)
}
