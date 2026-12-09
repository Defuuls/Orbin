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
 * this object is built, and [beginPass] starts it over. The budget covers that one pass and is
 * not thread-safe. Once it is spent the pass fails open: only the earlier posts were
 * regex-filtered, and later regex matches are misses.
 *
 * [nowMillis] decides expiry. Pass a fixed clock from tests.
 */
class UserContentFilters(
    postRules: List<PostFilterRule> = emptyList(),
    threadPatterns: List<String> = emptyList(),
    private val nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    private val passBudget: Duration = REGEX_PASS_BUDGET,
    private val clock: FilterClock = MonotonicFilterClock,
    compile: (String, Set<RegexOption>) -> Regex? = ::defaultCompile,
) {
    private var passMark: FilterMark? = null
    private var evaluated: Post? = null
    private var evaluatedHide: PostFilterRule? = null
    private var evaluatedHighlight: PostFilterRule? = null
    private val posts = postRules.map { it to postRuleMatcher(it, ::regexBudgetSpent, clock, compile) }
    private val threads =
        acceptedThreadPatterns(threadPatterns).map {
            threadPatternMatcher(it, ::regexBudgetSpent, clock, compile)
        }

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
    compile: (String, Set<RegexOption>) -> Regex? = ::defaultCompile,
): Boolean =
    UserContentFilters(listOf(rule), nowMillis = nowMillis, compile = compile).let {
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
 * Patterns safe to compile. Saving keeps every stored thread pattern, including ones this drops.
 * Every [UserContentFilters] built from thread patterns compiles only this list, so a rejected
 * pattern is ignored instead of thrown. The editor flags each dropped pattern with
 * [PostFilterPatternRejection] from [validatePostFilterPattern].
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
    clock: FilterClock,
    compile: (String, Set<RegexOption>) -> Regex?,
): (String) -> Boolean {
    if (rule.pattern.isBlank() || rule.pattern.length > POST_FILTER_PATTERN_MAX_LENGTH) return { false }
    return patternMatcher(rule.pattern, rule.regex, !rule.matchCase, budgetSpent, clock, compile)
}

/** A thread pattern that fails validation matches nothing. It is not run and not used as a literal. */
private fun threadPatternMatcher(
    pattern: String,
    budgetSpent: () -> Boolean,
    clock: FilterClock,
    compile: (String, Set<RegexOption>) -> Regex? = ::defaultCompile,
): (String) -> Boolean {
    val trimmed = pattern.trim()
    if (validatePostFilterPattern(trimmed, regex = true) !is PostFilterPatternValidation.Accepted) return { false }
    val compiled = compile(trimmed, setOf(RegexOption.IGNORE_CASE)) ?: return { false }
    return { text -> if (budgetSpent()) false else containsRegexMatch(compiled, text, clock) }
}

/** The real compiler. Matchers use it unless a caller passes another function. */
private fun defaultCompile(
    pattern: String,
    options: Set<RegexOption>,
): Regex? = runCatching { if (options.isEmpty()) Regex(pattern) else Regex(pattern, options) }.getOrNull()

/**
 * A literal rule uses [String.contains]. A regular expression that is rejected, or that does not
 * compile, matches nothing: it is not compiled when rejected, and a failed compile is not treated
 * as literal text. That applies to every field that asks this matcher, including name, tripcode,
 * and country. [compile] defaults to [defaultCompile].
 */
private fun patternMatcher(
    pattern: String,
    regex: Boolean,
    ignoreCase: Boolean,
    budgetSpent: () -> Boolean,
    clock: FilterClock,
    compile: (String, Set<RegexOption>) -> Regex? = ::defaultCompile,
): (String) -> Boolean {
    val trimmed = pattern.trim()
    if (!regex) return { text -> text.contains(trimmed, ignoreCase) }
    if (validatePostFilterPattern(trimmed, regex = true) !is PostFilterPatternValidation.Accepted) {
        return { false }
    }
    val options = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
    val compiled = compile(trimmed, options) ?: return { false }
    return { text -> if (budgetSpent()) false else containsRegexMatch(compiled, text, clock) }
}

/**
 * Time for one filter pass and for the JVM match deadline. A test supplies its own clock and
 * moves that clock instead of waiting. Not safe to share across threads.
 */
fun interface FilterClock {
    fun mark(): FilterMark
}

/** Elapsed time since [FilterClock.mark]. */
fun interface FilterMark {
    fun elapsed(): Duration
}

val MonotonicFilterClock: FilterClock =
    FilterClock {
        val mark = TimeSource.Monotonic.markNow()
        FilterMark { mark.elapsedNow() }
    }

/** Shared by every regex match in one [UserContentFilters]. Five per-call deadlines, not three hundred. */
private val REGEX_PASS_BUDGET = 500.milliseconds
