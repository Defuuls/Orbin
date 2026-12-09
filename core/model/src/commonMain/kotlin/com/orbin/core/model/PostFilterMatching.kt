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
 * Each regular expression is compiled once for the rule. Every regex match in this snapshot
 * shares [REGEX_PASS_BUDGET], on top of the per-call deadline. One slow rule checked against
 * every post in a long thread would otherwise spend that deadline each time and stall for
 * about half a minute. After the budget is spent, later regex matches are misses.
 *
 * [nowMillis] decides expiry. Pass a fixed clock from tests.
 */
class UserContentFilters(
    postRules: List<PostFilterRule> = emptyList(),
    threadPatterns: List<String> = emptyList(),
    private val nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    private val passBudget: Duration = REGEX_PASS_BUDGET,
) {
    private val passStart = TimeSource.Monotonic.markNow()
    private val posts = postRules.map { it to postRuleMatcher(it, ::regexBudgetSpent) }
    private val threads =
        threadPatterns
            .filter(String::isNotBlank)
            .map { patternMatcher(it, regex = true, ignoreCase = true, ::regexBudgetSpent) }

    private fun regexBudgetSpent(): Boolean = passStart.elapsedNow() >= passBudget

    fun reasonFor(post: Post): String? = firstMatch(post, PostFilterAction.HIDE)?.let { "Hidden · ${it.pattern}" }

    fun highlightReasonFor(post: Post): String? {
        if (firstMatch(post, PostFilterAction.HIDE) != null) return null
        return firstMatch(post, PostFilterAction.HIGHLIGHT)?.let { "Highlighted · ${it.pattern}" }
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

private fun postRuleMatcher(
    rule: PostFilterRule,
    budgetSpent: () -> Boolean,
): (String) -> Boolean {
    if (rule.pattern.isBlank() || rule.pattern.length > POST_FILTER_PATTERN_MAX_LENGTH) return { false }
    return patternMatcher(rule.pattern, rule.regex, ignoreCase = !rule.matchCase, budgetSpent)
}

private fun patternMatcher(
    pattern: String,
    regex: Boolean,
    ignoreCase: Boolean,
    budgetSpent: () -> Boolean,
): (String) -> Boolean {
    val trimmed = pattern.trim()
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

/** Shared by every regex match in one [UserContentFilters]. Five per-call deadlines, not three hundred. */
private val REGEX_PASS_BUDGET = 500.milliseconds
