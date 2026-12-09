package com.orbin.core.model

/**
 * Kotlin/Native's matcher cannot be interrupted, and a nested quantifier or a quantified
 * alternation overflows its stack. Refusing those patterns before they run is the only guard
 * on iOS; [validatePostFilterPattern] is what keeps a reader from saving one. Thread patterns
 * use this same entry, so they get the guard too.
 */
internal actual fun containsRegexMatch(
    regex: Regex,
    input: CharSequence,
): Boolean {
    if (postFilterPatternIsRunaway(regex.pattern)) return false
    return regex.containsMatchIn(input)
}
