package com.orbin.core.model

/**
 * Kotlin/Native's matcher cannot be interrupted. Refusing runaway patterns before they run is
 * the only guard on iOS. [clock] is unused here; the JVM deadline uses it.
 */
internal actual fun matchRegex(
    regex: Regex,
    input: CharSequence,
    clock: FilterClock,
): RegexMatchResult {
    if (postFilterPatternIsRunaway(regex.pattern)) return RegexMatchResult.MISS
    return if (regex.containsMatchIn(input)) RegexMatchResult.MATCH else RegexMatchResult.MISS
}
