package com.orbin.core.model

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Compiles the reader's rules once per snapshot, separately from permanent content policy.
 *
 * A disabled, expired, over-long, or blank rule never matches. A pattern longer than
 * [POST_FILTER_PATTERN_MAX_LENGTH] does not match. When a hide and a highlight both match the
 * same post, the hide wins and no highlight reason is reported.
 *
 * Each regular expression is compiled once for the rule. A pass shares [REGEX_PASS_BUDGET], on
 * top of the per-call deadline. The clock starts at the first regex match of the pass, not when
 * this object is built, and [beginPass] starts it over. Once the budget is spent the pass fails
 * open: only the earlier posts were regex-filtered, and later regex matches are misses.
 *
 * [nowMillis] decides expiry. Pass a fixed clock from tests.
 */
class UserContentFilters internal constructor(
    postRules: List<PostFilterRule>,
    threadPatterns: List<String>,
    private val nowMillis: Long,
    private val passBudget: Duration,
    private val clock: RegexPassClock,
) {
    constructor(
        postRules: List<PostFilterRule> = emptyList(),
        threadPatterns: List<String> = emptyList(),
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
        passBudget: Duration = REGEX_PASS_BUDGET,
    ) : this(postRules, threadPatterns, nowMillis, passBudget, MonotonicRegexPassClock)

    private var passMark: RegexPassMark? = null
    private var evaluated: Post? = null
    private var evaluatedHide: PostFilterRule? = null
    private var evaluatedHighlight: PostFilterRule? = null
    private val posts = postRules.map { it to postRuleMatcher(it, ::regexBudgetSpent) }
    private val threads =
        threadPatterns
            .filter(String::isNotBlank)
            .map { threadPatternMatcher(it, ::regexBudgetSpent) }

    /** The next regex match starts a new budget. A long-lived instance does not carry the old one. */
    fun beginPass() {
        passMark = null
        evaluated = null
    }

    private fun regexBudgetSpent(): Boolean {
        val running = passMark
        if (running == null) {
            passMark = clock.mark()
            return false
        }
        return running.elapsed() >= passBudget
    }

    fun reasonFor(post: Post): String? {
        evaluate(post)
        return evaluatedHide?.let { "Hidden · ${it.pattern}" }
    }

    fun highlightReasonFor(post: Post): String? {
        evaluate(post)
        return evaluatedHighlight?.let { "Highlighted · ${it.pattern}" }
    }

    private fun evaluate(post: Post) {
        if (evaluated === post) return
        val hide = firstMatch(post, PostFilterAction.HIDE)
        evaluated = post
        evaluatedHide = hide
        evaluatedHighlight = if (hide != null) null else firstMatch(post, PostFilterAction.HIGHLIGHT)
    }

    private fun firstMatch(
        post: Post,
        action: PostFilterAction,
    ): PostFilterRule? =
        posts
            .firstOrNull { (rule, matches) ->
                rule.action == action && rule.canApply(post, nowMillis) && rule.matchesFields(post, matches)
            }?.first

    fun hidesThread(thread: CatalogThread): Boolean {
        val text =
            listOfNotNull(
                thread.originalPost.subject,
                thread.originalPost.comment.plainText(),
            ).joinToString("\n")
        return threads.any { it(text) }
    }
}

fun Post.matchesUserPostFilter(
    rule: PostFilterRule,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
): Boolean =
    UserContentFilters(listOf(rule), nowMillis = nowMillis).let {
        it.reasonFor(this) != null || it.highlightReasonFor(this) != null
    }

fun CatalogThread.matchesUserThreadPatterns(patterns: List<String>): Boolean =
    UserContentFilters(threadPatterns = patterns).hidesThread(this)

private fun PostFilterRule.canApply(
    post: Post,
    nowMillis: Long,
): Boolean {
    val expiry = expiresAtMillis
    val live = enabled && (expiry == null || nowMillis < expiry)
    val sized = pattern.isNotBlank() && pattern.length <= POST_FILTER_PATTERN_MAX_LENGTH
    return live && sized && boardsAllow(post) && scopeAllows(post)
}

private fun PostFilterRule.boardsAllow(post: Post): Boolean {
    val selected = boards.map { it.trim() }.filter { it.isNotEmpty() }
    return selected.isEmpty() || post.board.value in selected
}

private fun PostFilterRule.scopeAllows(post: Post): Boolean =
    appliesTo.any { target ->
        when (target) {
            PostFilterTarget.THREADS -> post.isOriginalPost
            PostFilterTarget.REPLIES -> !post.isOriginalPost
        }
    }

private fun PostFilterRule.matchesFields(
    post: Post,
    matches: (String) -> Boolean,
): Boolean = effectiveFields().any { it.matches(post, this, matches) }

private fun PostFilterField.matches(
    post: Post,
    rule: PostFilterRule,
    matches: (String) -> Boolean,
): Boolean =
    when (this) {
        PostFilterField.TEXT -> matches(post.filterText())
        PostFilterField.NAME -> identityMatches(post.poster.name, rule, matches)
        PostFilterField.TRIPCODE -> identityMatches(post.poster.tripcode, rule, matches)
        PostFilterField.COUNTRY ->
            identityMatches(post.poster.countryName, rule, matches) ||
                identityMatches(post.poster.countryCode, rule, matches)
        PostFilterField.POSTER_ID -> identityMatches(post.poster.posterId, rule, matches)
        PostFilterField.MD5 -> md5Matches(post, rule)
    }

private fun identityMatches(
    value: String?,
    rule: PostFilterRule,
    matches: (String) -> Boolean,
): Boolean =
    if (rule.regex) {
        value?.let(matches) == true
    } else {
        value.equals(rule.pattern.trim(), ignoreCase = !rule.matchCase)
    }

private fun md5Matches(
    post: Post,
    rule: PostFilterRule,
): Boolean {
    val needle = rule.pattern.trim()
    if (needle.isEmpty()) return false
    return post.attachments.any { attachment ->
        val digest = attachment.md5
        !digest.isNullOrEmpty() && digest.equals(needle, ignoreCase = !rule.matchCase)
    }
}

private fun Post.filterText(): String = listOfNotNull(subject, comment.plainText()).joinToString("\n")

/**
 * Thread patterns are regular expressions. Ones [validatePostFilterPattern] rejects are dropped,
 * so a runaway or invalid pattern is never stored from this list and never reaches the matcher.
 */
fun acceptedThreadPatterns(patterns: List<String>): List<String> =
    patterns.mapNotNull { pattern ->
        val trimmed = pattern.trim()
        val accepted =
            trimmed.isNotEmpty() &&
                validatePostFilterPattern(trimmed, regex = true) is PostFilterPatternValidation.Accepted
        if (accepted) trimmed else null
    }

private fun postRuleMatcher(
    rule: PostFilterRule,
    budgetSpent: () -> Boolean,
): (String) -> Boolean {
    if (rule.pattern.isBlank() || rule.pattern.length > POST_FILTER_PATTERN_MAX_LENGTH) return { false }
    return patternMatcher(rule.pattern, rule.regex, ignoreCase = !rule.matchCase, budgetSpent)
}

/** A thread pattern that fails validation matches nothing. It is not run and not used as a literal. */
private fun threadPatternMatcher(
    pattern: String,
    budgetSpent: () -> Boolean,
): (String) -> Boolean {
    val trimmed = pattern.trim()
    if (validatePostFilterPattern(trimmed, regex = true) !is PostFilterPatternValidation.Accepted) return { false }
    val compiled = Regex(trimmed, RegexOption.IGNORE_CASE)
    return { text -> if (budgetSpent()) false else containsRegexMatch(compiled, text) }
}

private fun patternMatcher(
    pattern: String,
    regex: Boolean,
    ignoreCase: Boolean,
    budgetSpent: () -> Boolean,
): (String) -> Boolean {
    val trimmed = pattern.trim()
    if (regex && postFilterPatternIsRunaway(trimmed)) return { false }
    val compiled =
        if (regex) {
            runCatching {
                if (ignoreCase) Regex(trimmed, RegexOption.IGNORE_CASE) else Regex(trimmed)
            }.getOrNull()
        } else {
            null
        }
    return { text ->
        when {
            compiled == null -> text.contains(trimmed, ignoreCase)
            budgetSpent() -> false
            else -> containsRegexMatch(compiled, text)
        }
    }
}

/** Monotonic time for one filter pass. Tests substitute a clock they can move. */
internal fun interface RegexPassClock {
    fun mark(): RegexPassMark
}

/** Elapsed time since [RegexPassClock.mark]. */
internal fun interface RegexPassMark {
    fun elapsed(): Duration
}

private val MonotonicRegexPassClock =
    RegexPassClock {
        val mark = TimeSource.Monotonic.markNow()
        RegexPassMark { mark.elapsedNow() }
    }

/** Shared by every regex match in one [UserContentFilters]. Five per-call deadlines, not three hundred. */
private val REGEX_PASS_BUDGET = 500.milliseconds
