package com.orbin.core.model

/**
 * The filter the reader cannot turn off: child sexual abuse material.
 *
 * Orbin shows everything else an imageboard serves, uncensored. This one category is blocked on
 * every surface that shows post text, board metadata or a filename, with no setting, toggle or
 * override, so it survives a settings reset, a restored backup and a fresh install. Hidden tags
 * stay a separate preference: an empty setting hides nothing.
 *
 * ## Why word boundaries, not substrings
 *
 * Nobody can delete these terms, so a false positive is permanent, and short terms are exactly
 * where substring matching goes wrong. Terms match whole words only. `_` and punctuation count as
 * boundaries, so `[cp]` and `cp.webm` are caught. Digits deliberately do **not** count as
 * boundaries, so the two-letter `cp` cannot fire inside the alphanumeric hashes and ids that fill
 * imageboard filenames and tripcodes (`…a1cp2b…`).
 *
 * ## What it reads
 *
 * Post subject and comment text, the poster's name, and every attachment's original filename. For
 * boards, the id, title and description, so a board dedicated to this material never appears.
 *
 * This is a keyword filter over the text an engine gives us. It cannot inspect pixels; it is a
 * floor, not a guarantee.
 */
object PermanentContentFilter {
    /**
     * Terms that are always filtered, lowercase and matched as whole words. A space in a term means
     * "separator or nothing", so `child porn` also matches `child-porn` and `childporn`.
     */
    val terms: Set<String> =
        setOf(
            "cp",
            "child porn",
            "child pornography",
            "cheese pizza",
            "pedo",
            "pedophile",
            "jailbait",
            "lolicon",
            "shotacon",
        )

    /**
     * One pattern for the whole list. Building it once matters: this runs per post, per reply and
     * per catalog cell on every settings change and every page load.
     *
     * Each term is escaped in case one ever contains regex punctuation, and the space in a
     * multi-word term becomes "any run of separators, or none". The alternation is wrapped in
     * lookarounds rather than `\\b` because `\\b` would treat `_` as a word character.
     */
    private val pattern: Regex = wholeWordPattern(terms)

    fun matches(text: String?): Boolean = !text.isNullOrBlank() && pattern.containsMatchIn(text)

    fun matchesAny(texts: Iterable<String?>): Boolean = texts.any(::matches)
}

/**
 * One case-insensitive pattern matching any of [terms] as whole words: letters and digits on either
 * side mean "inside a word". A space in a term means "separators or nothing". Longer terms come
 * first so an alternation never stops at a shorter prefix.
 */
internal fun wholeWordPattern(terms: Set<String>): Regex =
    Regex(
        terms
            .sortedByDescending { it.length }
            .joinToString(
                separator = "|",
                prefix = "(?<!$WORD_CHAR)(?:",
                postfix = ")(?!$WORD_CHAR)",
            ) { term -> term.split(' ').joinToString("$SEPARATOR*") { word -> Regex.escape(word) } },
        RegexOption.IGNORE_CASE,
    )

/** A single letter or digit — what counts as being "inside a word". */
private const val WORD_CHAR = "[\\p{L}\\p{N}]"

/** A single character that is neither a letter nor a digit, i.e. a word boundary. */
private const val SEPARATOR = "[^\\p{L}\\p{N}]"

/**
 * Whether this post is caught by the permanent filter — its text, its poster name, or the name of
 * any file attached to it.
 */
fun Post.isPermanentlyFiltered(): Boolean =
    PermanentContentFilter.matchesAny(
        listOf(subject, comment.plainText(), poster.name) +
            attachments.map { it.originalFileName },
    )

/** Whether this attachment's filename is caught by the permanent filter. */
fun MediaAttachment.isPermanentlyFiltered(): Boolean = PermanentContentFilter.matches(originalFileName)

/**
 * Whether this thread is caught by the permanent filter through its opening post. Replies are
 * filtered individually rather than condemning the whole thread, the same way hidden tags work.
 */
fun CatalogThread.isPermanentlyFiltered(): Boolean = originalPost.isPermanentlyFiltered()

/** Whether this thread's opening post is caught by the permanent filter. */
fun Thread.isPermanentlyFiltered(): Boolean = originalPost.isPermanentlyFiltered()

/**
 * Whether this search hit is caught by the permanent filter. A hit carries only the text it was
 * reduced to, so this checks the title and snippet; callers that still hold the underlying
 * [CatalogThread] should filter that instead, since it also carries filenames.
 */
fun SearchResult.isPermanentlyFiltered(): Boolean = PermanentContentFilter.matchesAny(listOf(title, snippet))

/** Whether this history entry is caught by the permanent filter through the title it recorded. */
fun HistoryEntry.isPermanentlyFiltered(): Boolean = PermanentContentFilter.matches(title)

/** Whether this bookmark is caught by the permanent filter through the title it recorded. */
fun Bookmark.isPermanentlyFiltered(): Boolean = PermanentContentFilter.matches(title)

/** Whether this board is caught by the permanent filter through its id, title or description. */
fun Board.isPermanentlyFiltered(): Boolean = PermanentContentFilter.matchesAny(listOf(id.value, title, description))
