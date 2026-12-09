package com.orbin.core.model

/**
 * Kotlin/Native's matcher cannot be interrupted, and a nested quantifier overflows its stack.
 * Refusing those patterns before they run is the only guard on iOS; [validatePostFilterPattern]
 * is what keeps a reader from saving one.
 */
internal actual fun containsRegexMatch(
    pattern: String,
    input: String,
    ignoreCase: Boolean,
): Boolean {
    if (postFilterPatternIsRunaway(pattern)) return false
    val regex =
        runCatching {
            if (ignoreCase) Regex(pattern, RegexOption.IGNORE_CASE) else Regex(pattern)
        }.getOrNull() ?: return false
    return regex.containsMatchIn(input)
}
