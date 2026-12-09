package com.orbin.core.model

/**
 * Whether [regex] occurs in [input]. The expression is compiled once by the caller.
 *
 * On JVM and Android the input is a deadline-checking character sequence, so a match that runs
 * past its deadline stops instead of freezing the reader. A stack overflow from a repeated
 * alternation is a miss. Kotlin/Native has its own matcher and no such hook, so on iOS a pattern
 * the save-time check rejects is not executed.
 */
internal expect fun containsRegexMatch(
    regex: Regex,
    input: CharSequence,
): Boolean
