package com.orbin.core.model

/** The longest pattern a rule may store. Longer text is rejected and does not match. */
const val POST_FILTER_PATTERN_MAX_LENGTH = 256

/** Why a pattern cannot be saved. The editor maps each reason to its own wording. */
enum class PostFilterPatternRejection {
    TOO_LONG,
    RUNAWAY,
    INVALID_REGEX,
}

/** Whether a pattern can be saved. [Rejected.reason] is what the editor explains inline. */
sealed interface PostFilterPatternValidation {
    data object Accepted : PostFilterPatternValidation

    data class Rejected(
        val reason: PostFilterPatternRejection,
    ) : PostFilterPatternValidation
}

/**
 * What the editor flags beside a pattern. Saving does not delete a stored thread pattern that
 * this rejects: the text stays on disk, matching skips it, and filtering PR 2 shows
 * [PostFilterPatternRejection].
 *
 * Every platform refuses nested repeats, a `|` inside a repeated group, and backreferences.
 * A repeat is `*`, `+`, `{n,}`, or `{n,m}` with an upper bound above 1. `?` and `{0,1}` are not
 * repeats, so `(cat|dog)?` is allowed. That syntactic check is the only guard on iOS, whose
 * matcher cannot be interrupted. Length is capped at [POST_FILTER_PATTERN_MAX_LENGTH]. A
 * non-regular-expression pattern is literal text, so only the length cap applies to it.
 */
fun validatePostFilterPattern(
    pattern: String,
    regex: Boolean,
): PostFilterPatternValidation {
    if (pattern.length > POST_FILTER_PATTERN_MAX_LENGTH) {
        return PostFilterPatternValidation.Rejected(PostFilterPatternRejection.TOO_LONG)
    }
    if (!regex || pattern.isBlank()) return PostFilterPatternValidation.Accepted
    val trimmed = pattern.trim()
    if (postFilterPatternIsRunaway(trimmed)) {
        return PostFilterPatternValidation.Rejected(PostFilterPatternRejection.RUNAWAY)
    }
    val compiles = runCatching { Regex(trimmed) }.isSuccess
    return if (compiles) {
        PostFilterPatternValidation.Accepted
    } else {
        PostFilterPatternValidation.Rejected(PostFilterPatternRejection.INVALID_REGEX)
    }
}

/** True when [pattern] has a nested quantifier or a backreference. The pattern is not compiled. */
internal fun postFilterPatternIsRunaway(pattern: String): Boolean = RunawayRegexScanner(pattern).scan()

/**
 * Walks a pattern far enough to see a repeat applied to a group that already contains one,
 * a repeat applied to a group that contains `|`, or a backreference (`\1`, `\k<name>`).
 * Closing a group folds both flags into its parent, so `((a+))+` is the same shape as `(a+)+`.
 * A repeat is `*`, `+`, `{n,}`, or `{n,m}` when the upper bound is above 1. `?` and `{0,1}` are
 * not repeats. Character classes and `\Q...\E` quotes are literals. Possessive `+` and lazy `?`
 * after a quantifier are modifiers, not another repeat.
 */
private class RunawayRegexScanner(
    private val pattern: String,
) {
    private var index = 0
    private val classFrames = ArrayDeque<Boolean>()
    private val inClass: Boolean get() = classFrames.isNotEmpty()
    private var quoted = false
    private val groups = ArrayDeque<GroupFrame>()
    private var atomContainsQuantifier = false
    private var atomContainsAlternation = false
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
            atomContainsAlternation = false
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
            '|' -> {
                readAlternation()
                false
            }
            '[' -> {
                readClassOpen()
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
            noteClassAdvanced()
            return false
        }
        val escaped = pattern[index + 1]
        if (escaped == 'Q') {
            quoted = true
            index += 2
            noteClassAdvanced()
            return false
        }
        if (isBackreference(escaped)) return true
        atomContainsQuantifier = false
        atomContainsAlternation = false
        previousWasQuantifier = false
        noteClassAdvanced()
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
        val justOpened = classFrames.last()
        when {
            char == '[' -> {
                // The outer '[' has a character now, so its following ']' is a closer.
                classFrames[classFrames.lastIndex] = false
                classFrames.addLast(true)
            }
            char == ']' && justOpened -> classFrames[classFrames.lastIndex] = false
            char == ']' -> classFrames.removeLast()
            else -> classFrames[classFrames.lastIndex] = char == '^' && justOpened
        }
        index++
    }

    private fun noteClassAdvanced() {
        if (classFrames.isNotEmpty()) classFrames[classFrames.lastIndex] = false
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
        groups.addLast(GroupFrame())
        atomContainsQuantifier = false
        atomContainsAlternation = false
        previousWasQuantifier = false
    }

    private fun closeGroup() {
        val frame = if (groups.isNotEmpty()) groups.removeLast() else null
        val quantified = frame?.containsQuantifier == true
        val alternation = frame?.containsAlternation == true
        atomContainsQuantifier = quantified
        atomContainsAlternation = alternation
        if (groups.isNotEmpty()) {
            val parent = groups.last()
            parent.containsQuantifier = parent.containsQuantifier || quantified
            parent.containsAlternation = parent.containsAlternation || alternation
        }
        previousWasQuantifier = false
        index++
    }

    private fun readAlternation() {
        if (groups.isNotEmpty()) groups.last().containsAlternation = true
        atomContainsQuantifier = false
        atomContainsAlternation = false
        previousWasQuantifier = false
        index++
    }

    private fun readClassOpen() {
        classFrames.addLast(true)
        atomContainsQuantifier = false
        atomContainsAlternation = false
        previousWasQuantifier = false
        index++
    }

    private fun readQuantifier(char: Char): Boolean =
        when {
            char == '{' -> readBraceQuantifier()
            (char == '?' || char == '+') && previousWasQuantifier -> {
                previousWasQuantifier = false
                index++
                false
            }
            // `?` makes a group optional. It is not a repeat, so `(cat|dog)?` stays allowed.
            char == '?' -> {
                previousWasQuantifier = true
                index++
                false
            }
            else -> finishRepeat()
        }

    private fun finishRepeat(): Boolean {
        val runaway = markQuantified()
        if (!runaway) {
            previousWasQuantifier = true
            index++
        }
        return runaway
    }

    private fun readBraceQuantifier(): Boolean {
        val counted = countedBrace()
        if (counted == null) {
            readPlainAtom()
            return false
        }
        if (counted.repeats && markQuantified()) return true
        index = counted.end + 1
        previousWasQuantifier = true
        return false
    }

    /** A brace quantifier, or null when `{` is a literal. [CountedBrace.repeats] is false for `{n}` and `{n,1}`. */
    private fun countedBrace(): CountedBrace? {
        var cursor = index + 1
        if (cursor >= pattern.length || pattern[cursor] !in '0'..'9') return null
        while (cursor < pattern.length && pattern[cursor] in '0'..'9') cursor++
        return when {
            cursor < pattern.length && pattern[cursor] == '}' -> CountedBrace(cursor, repeats = false)
            cursor < pattern.length && pattern[cursor] == ',' -> braceAfterComma(cursor + 1)
            else -> null
        }
    }

    private fun braceAfterComma(start: Int): CountedBrace? {
        var cursor = start
        var upper = 0
        val openEnded = cursor < pattern.length && pattern[cursor] == '}'
        if (!openEnded) {
            if (cursor >= pattern.length || pattern[cursor] !in '0'..'9') return null
            while (cursor < pattern.length && pattern[cursor] in '0'..'9') {
                upper = upper * DECIMAL_BASE + (pattern[cursor] - '0')
                cursor++
            }
        }
        if (cursor >= pattern.length || pattern[cursor] != '}') return null
        return CountedBrace(cursor, repeats = openEnded || upper > 1)
    }

    private class CountedBrace(
        val end: Int,
        val repeats: Boolean,
    )

    private fun markQuantified(): Boolean {
        if (atomContainsQuantifier || atomContainsAlternation) return true
        if (groups.isNotEmpty()) groups.last().containsQuantifier = true
        atomContainsQuantifier = true
        atomContainsAlternation = false
        return false
    }

    private fun readPlainAtom() {
        atomContainsQuantifier = false
        atomContainsAlternation = false
        previousWasQuantifier = false
        index++
    }

    private class GroupFrame {
        var containsQuantifier: Boolean = false
        var containsAlternation: Boolean = false
    }

    private companion object {
        const val COMMENT_MARK = "(?#"
        const val DECIMAL_BASE = 10
        val BACKREF_MARKERS = setOf('<', '\'')
    }
}
