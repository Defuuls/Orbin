package com.orbin.core.model

/** The longest pattern a rule may store. Longer text is rejected and does not match. */
const val POST_FILTER_PATTERN_MAX_LENGTH = 256

/** Shown beside the pattern when it could freeze the reader. The editor displays this inline. */
const val POST_FILTER_RUNAWAY_PATTERN_MESSAGE =
    "This pattern could freeze the reader. Remove nested repeats or backreferences."

/** Shown when the pattern is longer than [POST_FILTER_PATTERN_MAX_LENGTH]. */
const val POST_FILTER_PATTERN_TOO_LONG_MESSAGE = "Patterns are limited to 256 characters."

/** Shown when a regular expression does not compile. */
const val POST_FILTER_INVALID_REGEX_MESSAGE = "Enter a valid regular expression."

/** Whether a pattern can be saved. [Rejected.message] is the inline error. */
sealed interface PostFilterPatternValidation {
    data object Accepted : PostFilterPatternValidation

    data class Rejected(
        val message: String,
    ) : PostFilterPatternValidation
}

/**
 * Checks a pattern before it is saved.
 *
 * Every platform refuses nested quantifiers and backreferences. That syntactic check is the only
 * guard on iOS, whose matcher cannot be interrupted. Length is capped at
 * [POST_FILTER_PATTERN_MAX_LENGTH]. A non-regular-expression pattern is literal text, so only the
 * length cap applies to it.
 */
fun validatePostFilterPattern(
    pattern: String,
    regex: Boolean,
): PostFilterPatternValidation {
    if (pattern.length > POST_FILTER_PATTERN_MAX_LENGTH) {
        return PostFilterPatternValidation.Rejected(POST_FILTER_PATTERN_TOO_LONG_MESSAGE)
    }
    if (!regex || pattern.isBlank()) return PostFilterPatternValidation.Accepted
    val trimmed = pattern.trim()
    if (postFilterPatternIsRunaway(trimmed)) {
        return PostFilterPatternValidation.Rejected(POST_FILTER_RUNAWAY_PATTERN_MESSAGE)
    }
    val compiles = runCatching { Regex(trimmed) }.isSuccess
    return if (compiles) {
        PostFilterPatternValidation.Accepted
    } else {
        PostFilterPatternValidation.Rejected(POST_FILTER_INVALID_REGEX_MESSAGE)
    }
}

/** True when [pattern] has a nested quantifier or a backreference. The pattern is not compiled. */
internal fun postFilterPatternIsRunaway(pattern: String): Boolean = RunawayRegexScanner(pattern).scan()

/**
 * Walks a pattern far enough to see a quantifier applied to a group that already contains one,
 * or a backreference (`\1`, `\k<name>`). Character classes and `\Q...\E` quotes are literals.
 * Possessive `+` and lazy `?` after a quantifier are modifiers, not another repeat.
 */
private class RunawayRegexScanner(
    private val pattern: String,
) {
    private var index = 0
    private var inClass = false
    private var classJustOpened = false
    private var quoted = false
    private val groups = ArrayDeque<Boolean>()
    private var atomContainsQuantifier = false
    private var previousWasQuantifier = false

    fun scan(): Boolean {
        while (index < pattern.length) {
            if (consumeQuoted()) continue
            if (readNext()) return true
        }
        return false
    }

    private fun consumeQuoted(): Boolean {
        if (!quoted) return false
        if (pattern[index] == '\\' && pattern.getOrNull(index + 1) == 'E') {
            quoted = false
            index += 2
            atomContainsQuantifier = false
            previousWasQuantifier = false
        } else {
            index++
        }
        return true
    }

    private fun readNext(): Boolean {
        val char = pattern[index]
        if (char == '\\') return readEscape()
        if (inClass) {
            readClassChar()
            return false
        }
        return when (char) {
            '(' -> readGroupOpen()
            ')' -> {
                closeGroup()
                false
            }
            '|', '[' -> {
                readAtomBoundary(char)
                false
            }
            '*', '+', '?', '{' -> readQuantifier(char)
            else -> {
                readPlainAtom()
                false
            }
        }
    }

    private fun readEscape(): Boolean {
        if (index + 1 >= pattern.length) {
            index = pattern.length
            classJustOpened = false
            return false
        }
        val escaped = pattern[index + 1]
        if (escaped == 'Q') {
            quoted = true
            index += 2
            classJustOpened = false
            return false
        }
        if (isBackreference(escaped)) return true
        atomContainsQuantifier = false
        previousWasQuantifier = false
        classJustOpened = false
        index += 2
        return false
    }

    private fun isBackreference(escaped: Char): Boolean {
        if (inClass) return false
        if (escaped in '1'..'9') return true
        return escaped == 'k' && pattern.getOrNull(index + 2) in BACKREF_MARKERS
    }

    private fun readClassChar() {
        val char = pattern[index]
        if (char == ']' && !classJustOpened) inClass = false
        classJustOpened = char == '^' && classJustOpened
        index++
    }

    private fun readGroupOpen(): Boolean {
        if (pattern.startsWith("(?#", index)) {
            index += COMMENT_MARK.length
            while (index < pattern.length && pattern[index] != ')') index++
            if (index < pattern.length) index++
            return false
        }
        if (pattern.startsWith("(?P=", index)) return true
        if (pattern.startsWith("(?", index)) return readExtensionGroup()
        pushGroup()
        index++
        return false
    }

    private fun readExtensionGroup(): Boolean {
        index += 2
        when (pattern.getOrNull(index)) {
            ':', '=', '!', '>' -> {
                index++
                pushGroup()
            }
            '<' -> readNamedOrLookbehind()
            'P' ->
                if (pattern.getOrNull(index + 1) == '<') {
                    index += 2
                    skipUntil('>')
                    pushGroup()
                } else {
                    readFlags()
                }
            else -> readFlags()
        }
        return false
    }

    private fun readNamedOrLookbehind() {
        index++
        val next = pattern.getOrNull(index)
        if (next == '=' || next == '!') {
            index++
        } else {
            val end = if (next == '\'') '\'' else '>'
            skipUntil(end)
        }
        pushGroup()
    }

    private fun readFlags() {
        while (index < pattern.length && pattern[index] != ')' && pattern[index] != ':') index++
        when (pattern.getOrNull(index)) {
            ':' -> {
                index++
                pushGroup()
            }
            ')' -> index++
            else -> pushGroup()
        }
    }

    private fun skipUntil(end: Char) {
        while (index < pattern.length && pattern[index] != end) index++
        if (index < pattern.length) index++
    }

    private fun pushGroup() {
        groups.addLast(false)
        atomContainsQuantifier = false
        previousWasQuantifier = false
    }

    private fun closeGroup() {
        atomContainsQuantifier = if (groups.isNotEmpty()) groups.removeLast() else false
        previousWasQuantifier = false
        index++
    }

    private fun readAtomBoundary(char: Char) {
        if (char == '[') {
            inClass = true
            classJustOpened = true
        }
        atomContainsQuantifier = false
        previousWasQuantifier = false
        index++
    }

    private fun readQuantifier(char: Char): Boolean {
        if (char == '{') return readBraceQuantifier()
        if ((char == '?' || char == '+') && previousWasQuantifier) {
            previousWasQuantifier = false
            index++
            return false
        }
        if (markQuantified()) return true
        previousWasQuantifier = true
        index++
        return false
    }

    private fun readBraceQuantifier(): Boolean {
        val end = quantifierBraceEnd()
        if (end == null) {
            readPlainAtom()
            return false
        }
        if (markQuantified()) return true
        index = end + 1
        previousWasQuantifier = true
        return false
    }

    private fun quantifierBraceEnd(): Int? {
        var cursor = index + 1
        if (cursor >= pattern.length || pattern[cursor] !in '0'..'9') return null
        while (cursor < pattern.length && pattern[cursor] in '0'..'9') cursor++
        if (cursor < pattern.length && pattern[cursor] == ',') {
            cursor++
            while (cursor < pattern.length && pattern[cursor] in '0'..'9') cursor++
        }
        if (cursor >= pattern.length || pattern[cursor] != '}') return null
        return cursor
    }

    private fun markQuantified(): Boolean {
        if (atomContainsQuantifier) return true
        if (groups.isNotEmpty()) groups[groups.lastIndex] = true
        atomContainsQuantifier = true
        return false
    }

    private fun readPlainAtom() {
        atomContainsQuantifier = false
        previousWasQuantifier = false
        index++
    }

    private companion object {
        const val COMMENT_MARK = "(?#"
        val BACKREF_MARKERS = setOf('<', '\'')
    }
}
