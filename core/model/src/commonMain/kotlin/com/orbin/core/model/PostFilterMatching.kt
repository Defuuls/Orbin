package com.orbin.core.model

import kotlin.time.Clock

/** Compiles the reader's rules once per snapshot, separately from permanent content policy. */
class UserContentFilters(
    postRules: List<PostFilterRule> = emptyList(),
    threadPatterns: List<String> = emptyList(),
    nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
) {
    private val posts =
        postRules
            .filter { it.pattern.isNotBlank() && !it.isExpired(nowEpochMillis) }
            .map { it to textMatcher(it.pattern, it.regex) }
    private val threads = threadPatterns.filter(String::isNotBlank).map { textMatcher(it, regex = true) }

    fun reasonFor(post: Post): String? = firstMatch(post, PostFilterAction.HIDE)?.let { "Hidden · ${it.pattern}" }

    fun highlightReasonFor(post: Post): String? =
        firstMatch(post, PostFilterAction.HIGHLIGHT)?.let { "Highlighted · ${it.pattern}" }

    /** Counts how many posts in [posts] each hiding [PostFilterRule] matched. */
    fun hiddenCountsByRule(posts: Iterable<Post>): Map<PostFilterRule, Int> {
        val counts = LinkedHashMap<PostFilterRule, Int>()
        for (post in posts) {
            val matched = firstMatch(post, PostFilterAction.HIDE) ?: continue
            counts[matched] = (counts[matched] ?: 0) + 1
        }
        return counts
    }

    private fun firstMatch(
        post: Post,
        action: PostFilterAction,
    ): PostFilterRule? =
        posts
            .firstOrNull { (rule, matches) ->
                rule.action == action &&
                    when (rule.kind) {
                        PostFilterKind.TEXT ->
                            matches(
                                listOfNotNull(post.subject, post.comment.plainText()).joinToString("\n"),
                            )
                        PostFilterKind.NAME -> identityMatches(post.poster.name, rule, matches)
                        PostFilterKind.TRIPCODE -> identityMatches(post.poster.tripcode, rule, matches)
                        PostFilterKind.COUNTRY ->
                            identityMatches(post.poster.countryName, rule, matches) ||
                                identityMatches(post.poster.countryCode, rule, matches)
                        PostFilterKind.POSTER_ID -> identityMatches(post.poster.posterId, rule, matches)
                        PostFilterKind.FILE_TYPE -> fileTypeMatches(post, rule, matches)
                    }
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
    nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
): Boolean =
    UserContentFilters(listOf(rule), nowEpochMillis = nowEpochMillis)
        .let { it.reasonFor(this) != null || it.highlightReasonFor(this) != null }

fun CatalogThread.matchesUserThreadPatterns(patterns: List<String>): Boolean =
    UserContentFilters(threadPatterns = patterns).hidesThread(this)

private fun identityMatches(
    value: String?,
    rule: PostFilterRule,
    matches: (String) -> Boolean,
): Boolean = if (rule.regex) value?.let(matches) == true else value.equals(rule.pattern.trim(), ignoreCase = true)

private fun fileTypeMatches(
    post: Post,
    rule: PostFilterRule,
    matches: (String) -> Boolean,
): Boolean {
    val tokens = postFileTypeTokens(post)
    return if (rule.regex) {
        tokens.any(matches)
    } else {
        val target = rule.pattern.trim()
        tokens.any { it.equals(target, ignoreCase = true) }
    }
}

private fun postFileTypeTokens(post: Post): List<String> {
    if (post.attachments.isEmpty()) return listOf("text")
    return buildList {
        for (attachment in post.attachments) {
            val ext =
                attachment.extension
                    .trim()
                    .lowercase()
                    .removePrefix(".")
            if (ext.isNotBlank()) add(ext)
            when {
                attachment.type == MediaType.ANIMATED_IMAGE || ext in GIF_TYPE_EXTENSIONS -> add("gif")
                attachment.type == MediaType.VIDEO || ext in VIDEO_TYPE_EXTENSIONS -> add("video")
                attachment.type == MediaType.IMAGE -> add("image")
                attachment.type == MediaType.AUDIO -> add("audio")
                else -> Unit
            }
        }
    }
}

private val GIF_TYPE_EXTENSIONS = setOf("gif", "gifv", "apng")
private val VIDEO_TYPE_EXTENSIONS = setOf("webm", "mp4", "mkv", "mov")

private fun textMatcher(
    pattern: String,
    regex: Boolean,
): (String) -> Boolean {
    val trimmed = pattern.trim()
    val compiled = if (regex) runCatching { Regex(trimmed, RegexOption.IGNORE_CASE) }.getOrNull() else null
    return { text ->
        if (compiled !=
            null
        ) {
            compiled.containsMatchIn(text)
        } else {
            text.contains(trimmed, ignoreCase = true)
        }
    }
}
