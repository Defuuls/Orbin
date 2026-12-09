package com.orbin.core.model

/** How a compiled pattern compared against [input]. [DEADLINE] is a miss that stopped early. */
internal enum class RegexMatchResult {
    MATCH,
    MISS,
    DEADLINE,
}

/**
 * Compares [regex] with [input] on [clock]. The expression is compiled once by the caller.
 *
 * On JVM and Android the input is read through a deadline-checking character sequence, so a match
 * that passes its deadline returns [RegexMatchResult.DEADLINE] instead of freezing the reader. A
 * stack overflow from a repeated alternation is a miss. Kotlin/Native has its own matcher and no
 * such hook, so on iOS a pattern the save-time check rejects is not executed.
 */
internal expect fun matchRegex(
    regex: Regex,
    input: CharSequence,
    clock: FilterClock,
): RegexMatchResult

internal fun containsRegexMatch(
    regex: Regex,
    input: CharSequence,
    clock: FilterClock,
): Boolean = matchRegex(regex, input, clock) == RegexMatchResult.MATCH
