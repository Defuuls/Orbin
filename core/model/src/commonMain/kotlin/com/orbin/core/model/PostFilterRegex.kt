package com.orbin.core.model

/**
 * Whether [pattern] occurs in [input].
 *
 * On JVM and Android the input is a deadline-checking character sequence, so a match that runs
 * past its deadline stops instead of freezing the reader. Kotlin/Native has its own matcher and
 * no such hook, so on iOS a pattern with nested quantifiers or backreferences is not executed.
 */
internal expect fun containsRegexMatch(
    pattern: String,
    input: String,
    ignoreCase: Boolean,
): Boolean
