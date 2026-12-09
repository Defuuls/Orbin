package com.orbin.core.model

import kotlinx.serialization.Serializable

/** New accent identifiers deliberately do not reuse the removed colorTheme setting. */
@Serializable
enum class AccentTheme {
    ORBIN,
    CYAN,
    BLUE,
    INDIGO,
    VIOLET,
    PURPLE,
    FUCHSIA,
    PINK,
    ROSE,
    RED,
    AMBER,
    LIME,
    GREEN,
    EMERALD,
    TEAL,
    ORANGE,
}

@Serializable
enum class ThreadLayout { NESTED, FLAT }

/**
 * Legacy single-field selector.
 *
 * A rule saved before field lists has an empty [PostFilterRule.fields] and keeps matching this one
 * field. Per-thread hides of one poster id stay on [ThreadMemory.hiddenPosterIds]; a rule can also
 * match that same id through [PostFilterField.POSTER_ID].
 */
@Serializable
enum class PostFilterKind { TEXT, NAME, TRIPCODE, COUNTRY }

/** Which part of a post a rule compares to its pattern. A rule may select more than one. */
@Serializable
enum class PostFilterField {
    /** Subject and comment, searched together, which is what [PostFilterKind.TEXT] has always done. */
    TEXT,
    NAME,
    TRIPCODE,
    COUNTRY,

    /** [PosterInfo.posterId]. Thread-scoped hides of an id still live on [ThreadMemory.hiddenPosterIds]. */
    POSTER_ID,

    /** [MediaAttachment.md5], compared exactly. A regular expression is never applied to this field. */
    MD5,
}

@Serializable
enum class PostFilterAction { HIDE, HIGHLIGHT }

/** Whether a rule looks at opening posts, replies, or both. */
@Serializable
enum class PostFilterTarget { THREADS, REPLIES }

/**
 * Lifetime the editor offers when a rule is saved: Never, 1 day, 7 days, or 30 days.
 * The stored value is an absolute [PostFilterRule.expiresAtMillis], or null when it never expires.
 */
@Serializable
enum class PostFilterExpiry {
    NEVER,
    ONE_DAY,
    SEVEN_DAYS,
    THIRTY_DAYS,
    ;

    fun expiresAtMillis(nowMillis: Long): Long? =
        when (this) {
            NEVER -> null
            ONE_DAY -> nowMillis + DAY_MILLIS
            SEVEN_DAYS -> nowMillis + SEVEN_DAYS_MILLIS
            THIRTY_DAYS -> nowMillis + THIRTY_DAYS_MILLIS
        }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1_000L
        const val SEVEN_DAYS_MILLIS = 7L * DAY_MILLIS
        const val THIRTY_DAYS_MILLIS = 30L * DAY_MILLIS
    }
}

/**
 * A reader rule that hides or highlights posts.
 *
 * [fields] chooses the post fields the pattern is compared to. An empty set means "use [kind]",
 * so a rule stored before this shape keeps matching the same single field. An empty [boards] set
 * means every board. [appliesTo] defaults to opening posts and replies. [expiresAtMillis] null
 * means the rule does not expire. [matchCase] false keeps the historic case-insensitive match.
 */
@Serializable
data class PostFilterRule(
    val kind: PostFilterKind,
    val pattern: String,
    val regex: Boolean = false,
    val action: PostFilterAction = PostFilterAction.HIDE,
    val fields: Set<PostFilterField> = emptySet(),
    val boards: Set<String> = emptySet(),
    val appliesTo: Set<PostFilterTarget> = setOf(PostFilterTarget.THREADS, PostFilterTarget.REPLIES),
    val matchCase: Boolean = false,
    val expiresAtMillis: Long? = null,
    val enabled: Boolean = true,
)

/** Fields this rule actually matches. An empty [PostFilterRule.fields] keeps the legacy [PostFilterRule.kind]. */
fun PostFilterRule.effectiveFields(): Set<PostFilterField> = fields.ifEmpty { setOf(kind.asPostFilterField()) }

/** The one field a legacy [PostFilterKind] selects. */
fun PostFilterKind.asPostFilterField(): PostFilterField =
    when (this) {
        PostFilterKind.TEXT -> PostFilterField.TEXT
        PostFilterKind.NAME -> PostFilterField.NAME
        PostFilterKind.TRIPCODE -> PostFilterField.TRIPCODE
        PostFilterKind.COUNTRY -> PostFilterField.COUNTRY
    }

/** Durable reader choices; membership is always qualified by the complete thread address. */
@Serializable
data class ThreadMemory(
    val key: ThreadKey,
    val anchorPostId: Long? = null,
    val rowPath: String? = null,
    val offsetPx: Int = 0,
    val foldedPaths: Set<String> = emptySet(),
    val hiddenPostIds: Set<Long> = emptySet(),
    val hiddenPosterIds: Set<String> = emptySet(),
    val seenPostIds: Set<Long> = emptySet(),
    val knownPostIds: Set<Long> = emptySet(),
    val acknowledgedReplyCount: Int = 0,
    val updatedAtMillis: Long = 0,
)

@Serializable
enum class ThreadAvailability { UNKNOWN, LIVE, ARCHIVED, DELETED }
