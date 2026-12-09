package com.orbin.core.model

import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class PostFilterRuleTest {
    @Test
    fun eachFieldMatchesOnlyThatPartOfThePost() {
        val post = samplePost()
        assertTrue(post.matchesUserPostFilter(rule("literal", PostFilterField.TEXT)))
        assertTrue(post.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT)))
        assertFalse(post.matchesUserPostFilter(rule("Alice", PostFilterField.TEXT)))
        assertTrue(post.matchesUserPostFilter(rule("Alice", PostFilterField.NAME)))
        assertFalse(post.matchesUserPostFilter(rule("Ali", PostFilterField.NAME)))
        assertTrue(post.matchesUserPostFilter(rule("!trip", PostFilterField.TRIPCODE)))
        assertFalse(post.matchesUserPostFilter(rule("!tr", PostFilterField.TRIPCODE)))
        assertTrue(post.matchesUserPostFilter(rule("gb", PostFilterField.COUNTRY)))
        assertTrue(post.matchesUserPostFilter(rule("United Kingdom", PostFilterField.COUNTRY)))
        assertFalse(post.matchesUserPostFilter(rule("King", PostFilterField.COUNTRY)))
        assertTrue(post.matchesUserPostFilter(rule("local-id", PostFilterField.POSTER_ID)))
        assertFalse(post.matchesUserPostFilter(rule("local", PostFilterField.POSTER_ID)))
        assertFalse(post.matchesUserPostFilter(rule("Alice", PostFilterField.POSTER_ID)))
    }

    @Test
    fun explicitFieldsReplaceTheLegacyKind() {
        val post = samplePost()
        val nameOnly = PostFilterRule(PostFilterKind.TEXT, "Hello", fields = setOf(PostFilterField.NAME))
        val textFromNameKind = PostFilterRule(PostFilterKind.NAME, "Hello", fields = setOf(PostFilterField.TEXT))
        val nameOrText =
            PostFilterRule(
                PostFilterKind.TEXT,
                "Alice",
                fields = setOf(PostFilterField.TEXT, PostFilterField.NAME),
            )
        assertFalse(post.matchesUserPostFilter(nameOnly))
        assertTrue(post.matchesUserPostFilter(textFromNameKind))
        assertTrue(post.matchesUserPostFilter(nameOrText))
    }

    @Test
    fun boardsLimitWhereARuleApplies() {
        val onG = samplePost(board = "g")
        val onA = samplePost(board = "a")
        assertTrue(onG.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, boards = setOf("g"))))
        assertTrue(onA.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT)))
        assertFalse(onA.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, boards = setOf("g"))))
        assertTrue(onG.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, boards = setOf(" g "))))
        assertTrue(onG.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, boards = setOf(" ", ""))))
    }

    @Test
    fun appliesToSelectsOpeningPostsRepliesOrNeither() {
        val reply = samplePost(opening = false)
        val opening = samplePost(opening = true)
        val threads = setOf(PostFilterTarget.THREADS)
        val replies = setOf(PostFilterTarget.REPLIES)
        assertTrue(opening.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, appliesTo = threads)))
        assertFalse(reply.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, appliesTo = threads)))
        assertTrue(reply.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, appliesTo = replies)))
        assertFalse(opening.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, appliesTo = replies)))
        assertFalse(reply.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, appliesTo = emptySet())))
        assertTrue(opening.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT)))
        assertTrue(reply.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT)))
    }

    @Test
    fun matchCaseAppliesToLiteralsAndRegularExpressions() {
        val post = samplePost()
        assertTrue(post.matchesUserPostFilter(rule("hello", PostFilterField.TEXT)))
        assertFalse(post.matchesUserPostFilter(rule("hello", PostFilterField.TEXT, matchCase = true)))
        assertTrue(post.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, matchCase = true)))
        assertTrue(post.matchesUserPostFilter(rule("HELLO", PostFilterField.TEXT, regex = true)))
        assertFalse(post.matchesUserPostFilter(rule("HELLO", PostFilterField.TEXT, regex = true, matchCase = true)))
        assertFalse(post.matchesUserPostFilter(rule("alice", PostFilterField.NAME, matchCase = true)))
        assertTrue(post.matchesUserPostFilter(rule("Alice", PostFilterField.NAME, matchCase = true)))
    }

    @Test
    fun expiryTurnsARuleOffAtItsInstantAndNeverDoesNot() {
        val now = 1_700_000_000_000L
        val post = samplePost()
        val day = 24L * 60L * 60L * 1_000L
        val expiring = rule("Hello", PostFilterField.TEXT, expiresAtMillis = now + 5)
        assertTrue(post.matchesUserPostFilter(expiring, nowMillis = now))
        assertFalse(post.matchesUserPostFilter(expiring, nowMillis = now + 5))
        assertTrue(post.matchesUserPostFilter(expiring.copy(expiresAtMillis = null), nowMillis = now + 5))
        assertNull(PostFilterExpiry.NEVER.expiresAtMillis(now))
        assertEquals(now + day, PostFilterExpiry.ONE_DAY.expiresAtMillis(now))
        assertEquals(now + day * 7, PostFilterExpiry.SEVEN_DAYS.expiresAtMillis(now))
        assertEquals(now + day * 30, PostFilterExpiry.THIRTY_DAYS.expiresAtMillis(now))
    }

    @Test
    fun disabledRulesDoNotMatchAndDoNotBlockAHighlight() {
        val post = samplePost()
        assertFalse(post.matchesUserPostFilter(rule("Hello", PostFilterField.TEXT, enabled = false)))
        val filters =
            UserContentFilters(
                postRules =
                    listOf(
                        rule("Hello", PostFilterField.TEXT, action = PostFilterAction.HIDE, enabled = false),
                        rule("garden", PostFilterField.TEXT, action = PostFilterAction.HIGHLIGHT),
                    ),
            )
        assertNull(filters.reasonFor(post))
        assertEquals("Highlighted · garden", filters.highlightReasonFor(post))
    }

    @Test
    fun legacyJsonKeepsTheOldSingleFieldBehavior() {
        val json = Json { ignoreUnknownKeys = true }
        val encoded = """{"kind":"TEXT","pattern":"hello","regex":false,"action":"HIDE"}"""
        val rule = json.decodeFromString<PostFilterRule>(encoded)
        assertEquals(PostFilterKind.TEXT, rule.kind)
        assertEquals(emptySet(), rule.fields)
        assertEquals(setOf(PostFilterTarget.THREADS, PostFilterTarget.REPLIES), rule.appliesTo)
        assertEquals(emptySet(), rule.boards)
        assertFalse(rule.matchCase)
        assertNull(rule.expiresAtMillis)
        assertTrue(rule.enabled)
        assertEquals(setOf(PostFilterField.TEXT), rule.effectiveFields())
        assertTrue(samplePost().matchesUserPostFilter(rule))
        assertTrue(samplePost(opening = true, board = "a").matchesUserPostFilter(rule))
        assertFalse(samplePost(text = "nope", subject = "nope").matchesUserPostFilter(rule))
        assertEquals(rule, json.decodeFromString(json.encodeToString(rule)))
    }

    @Test
    fun newRuleShapeRoundTrips() {
        val rule =
            PostFilterRule(
                kind = PostFilterKind.TEXT,
                pattern = "abc",
                regex = true,
                action = PostFilterAction.HIGHLIGHT,
                fields = setOf(PostFilterField.MD5, PostFilterField.POSTER_ID),
                boards = setOf("g"),
                appliesTo = setOf(PostFilterTarget.REPLIES),
                matchCase = true,
                expiresAtMillis = 50L,
                enabled = false,
            )
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(rule, json.decodeFromString(json.encodeToString(rule)))
    }

    @Test
    fun md5IsAnExactComparisonEvenWhenTheRuleIsARegularExpression() {
        val post = samplePost(md5 = "AbCdef")
        assertTrue(post.matchesUserPostFilter(rule("abcdef", PostFilterField.MD5)))
        assertTrue(post.matchesUserPostFilter(rule("AbCdef", PostFilterField.MD5, regex = true)))
        assertFalse(post.matchesUserPostFilter(rule("AbC", PostFilterField.MD5)))
        assertFalse(post.matchesUserPostFilter(rule("AbC.*", PostFilterField.MD5, regex = true)))
        assertFalse(post.matchesUserPostFilter(rule("abcdef", PostFilterField.MD5, matchCase = true)))
        assertFalse(samplePost(md5 = null).matchesUserPostFilter(rule("abcdef", PostFilterField.MD5)))
        val second =
            samplePost(md5 = "other").copy(
                attachments =
                    persistentListOf(
                        attachment("111"),
                        attachment("abcdef"),
                    ),
            )
        assertTrue(second.matchesUserPostFilter(rule("abcdef", PostFilterField.MD5, matchCase = true)))
    }

    @Test
    fun patternsLongerThan256CharactersAreRejectedAndDoNotMatch() {
        val body = "x".repeat(POST_FILTER_PATTERN_MAX_LENGTH)
        val post = samplePost(text = body + "y", subject = null)
        assertTrue(post.matchesUserPostFilter(rule(body, PostFilterField.TEXT)))
        val tooLong = body + "y"
        assertFalse(post.matchesUserPostFilter(rule(tooLong, PostFilterField.TEXT)))
        assertEquals(
            PostFilterPatternRejection.TOO_LONG,
            rejected(validatePostFilterPattern(tooLong, regex = false)),
        )
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern(body, regex = false))
    }

    @Test
    fun hideBeatsHighlightWhenBothMatch() {
        val post = samplePost()
        val filters =
            UserContentFilters(
                postRules =
                    listOf(
                        rule("Hello", PostFilterField.TEXT, action = PostFilterAction.HIGHLIGHT),
                        rule("garden", PostFilterField.TEXT, action = PostFilterAction.HIDE),
                    ),
            )
        assertEquals("Hidden · garden", filters.reasonFor(post))
        assertNull(filters.highlightReasonFor(post))
        val highlightOnly =
            UserContentFilters(
                listOf(rule("Hello", PostFilterField.TEXT, action = PostFilterAction.HIGHLIGHT)),
            )
        assertNull(highlightOnly.reasonFor(post))
        assertEquals("Highlighted · Hello", highlightOnly.highlightReasonFor(post))
    }

    @Test
    fun nestedQuantifiersAndBackreferencesAreRejectedAtSaveTime() {
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a+)+$", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a*)*", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("((ab)+)+", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(?:a+)+", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a)\\1", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("\\k<id>", regex = true)))
        assertEquals(
            PostFilterPatternRejection.RUNAWAY,
            rejected(validatePostFilterPattern("(?P=name)", regex = true)),
        )
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(a+)+$", regex = false))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("hello.*garden", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("a+?", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("[a+]+", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(a|b+)", regex = true))
        assertFalse(postFilterPatternIsRunaway("\\Q(a+)+\\E"))
        assertFalse(postFilterPatternIsRunaway("(?#(a+)+)a+"))
        assertFalse(postFilterPatternIsRunaway("(a+)"))
        assertTrue(postFilterPatternIsRunaway("(a|b+)+"))
        val invalid = validatePostFilterPattern("[", regex = true)
        assertEquals(PostFilterPatternRejection.INVALID_REGEX, rejected(invalid))
    }

    @Test
    fun quantifiedAlternationIsRejectedAndPlainAlternationIsNot() {
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a|aa)+", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(?:a|a)*", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a|a?)+", regex = true)))
        assertEquals(
            PostFilterPatternRejection.RUNAWAY,
            rejected(validatePostFilterPattern("(cat|dog)+", regex = true)),
        )
        assertEquals(
            PostFilterPatternRejection.RUNAWAY,
            rejected(validatePostFilterPattern("(cat|dog)*", regex = true)),
        )
        assertEquals(
            PostFilterPatternRejection.RUNAWAY,
            rejected(validatePostFilterPattern("(cat|dog){2,5}", regex = true)),
        )
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(cat|dog)", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(cat|dog)?", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(cat|dog){0,1}", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("^(foo|bar)$", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("[a|b]+", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("\\|", regex = true))
        assertEquals(
            PostFilterPatternRejection.RUNAWAY,
            rejected(validatePostFilterPattern("([a[b]c)]+)+", regex = true)),
        )
        listOf(
            "([[a]]+)+",
            "([[a][b]]+)+",
            "(([[a]])+)+",
            "([[a]]|b)+",
            "([[a]]+)*",
            "([[a]]a+)+",
            "(?:[[a]]+)+",
            "([^[a]]+)+",
            "([[^a]]+)+",
        ).forEach { pattern ->
            assertEquals(
                PostFilterPatternRejection.RUNAWAY,
                rejected(validatePostFilterPattern(pattern, regex = true)),
                pattern,
            )
        }
        listOf("[[a]]+", "[a&&[b]]+", "[a[b]c]+", "[^]]", "[]a]", "\\[a\\]", "[a\\]]+", "[\\[]+").forEach { pattern ->
            assertIs<PostFilterPatternValidation.Accepted>(
                validatePostFilterPattern(pattern, regex = true),
                pattern,
            )
        }
    }

    @Test
    fun nestedGroupsDoNotHideARunawayShape() {
        listOf("((a+))+", "((a|aa))+", "(?:(?:a|aa))+", "((?:a+))+", "(?:(a+))*b", "(([ab]+))+").forEach { pattern ->
            assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern(pattern, regex = true)))
        }
    }

    @Test
    fun invalidAndRunawayThreadPatternsAreRejectedAndNeverMatch() {
        assertEquals(PostFilterPatternRejection.INVALID_REGEX, rejected(validatePostFilterPattern("[", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a+)+", regex = true)))
        assertEquals(listOf("hello", "garden"), acceptedThreadPatterns(listOf(" hello ", "[", "(a+)+", "garden", " ")))
        val thread =
            CatalogThread(
                ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(1)),
                samplePost(),
                ThreadStats(),
            )
        assertFalse(thread.matchesUserThreadPatterns(listOf("[")))
        assertFalse(thread.matchesUserThreadPatterns(listOf("(a+)+$")))
        assertTrue(thread.matchesUserThreadPatterns(listOf("hello.*garden")))
    }

    @Test
    fun aPassBudgetFailsOpenMidPassAndANewPassStartsAgain() {
        val clock = ManualFilterClock()
        val first = samplePost()
        val second = first.copy(id = PostId(9))
        val filters =
            UserContentFilters(
                listOf(
                    rule("nomatch", PostFilterField.TEXT, regex = true),
                    rule("Hello", PostFilterField.TEXT, regex = true, action = PostFilterAction.HIGHLIGHT),
                ),
                emptyList(),
                Clock.System.now().toEpochMilliseconds(),
                100.milliseconds,
                clock,
            )
        clock.now = 10.minutes
        assertNull(filters.reasonFor(first))
        assertEquals("Highlighted · Hello", filters.highlightReasonFor(first))
        clock.now += 100.milliseconds
        assertEquals("Highlighted · Hello", filters.highlightReasonFor(first))
        assertNull(filters.reasonFor(second))
        assertNull(filters.highlightReasonFor(second))
        filters.beginPass()
        assertEquals("Highlighted · Hello", filters.highlightReasonFor(second))
    }

    @Test
    fun simpleRepeatsAreAcceptedAndNestedOrAlternatingRepeatsAreRunaway() {
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("(ab)+", regex = true))
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern("a+b+", regex = true))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a+)+", regex = true)))
        assertEquals(PostFilterPatternRejection.RUNAWAY, rejected(validatePostFilterPattern("(a|aa)*", regex = true)))
        val accepted = "a".repeat(POST_FILTER_PATTERN_MAX_LENGTH)
        assertIs<PostFilterPatternValidation.Accepted>(validatePostFilterPattern(accepted, regex = true))
        assertEquals(
            PostFilterPatternRejection.TOO_LONG,
            rejected(validatePostFilterPattern(accepted + "a", regex = true)),
        )
    }

    @Test
    fun aRejectedPostRuleMatchesNothingAndIsNeverCompiled() {
        val seen = mutableListOf<String>()
        val compile: (String, Set<RegexOption>) -> Regex? = { pattern, options ->
            seen += pattern
            runCatching { if (options.isEmpty()) Regex(pattern) else Regex(pattern, options) }.getOrNull()
        }
        val post =
            samplePost(text = "see (this) aaa", subject = null, name = "a(b").copy(
                poster =
                    PosterInfo(
                        name = "a(b",
                        tripcode = "!(trip",
                        countryCode = "(",
                        countryName = "U(K",
                    ),
            )
        val invalid = "("
        assertFalse(post.matchesUserPostFilter(rule(invalid, PostFilterField.TEXT, regex = true), compile = compile))
        assertFalse(post.matchesUserPostFilter(rule(invalid, PostFilterField.NAME, regex = true), compile = compile))
        assertFalse(
            post.matchesUserPostFilter(rule(invalid, PostFilterField.TRIPCODE, regex = true), compile = compile),
        )
        assertFalse(
            post.matchesUserPostFilter(rule(invalid, PostFilterField.COUNTRY, regex = true), compile = compile),
        )
        assertFalse(post.matchesUserPostFilter(rule("(a+)+", PostFilterField.TEXT, regex = true), compile = compile))
        assertFalse(post.matchesUserPostFilter(rule("(a|aa)*", PostFilterField.TEXT, regex = true), compile = compile))
        val tooLong = "a".repeat(POST_FILTER_PATTERN_MAX_LENGTH + 1)
        assertFalse(post.matchesUserPostFilter(rule(tooLong, PostFilterField.TEXT, regex = true), compile = compile))
        assertFalse(post.matchesUserPostFilter(rule(tooLong, PostFilterField.NAME, regex = false), compile = compile))
        assertTrue(seen.isEmpty(), seen.joinToString())
        assertTrue(post.matchesUserPostFilter(rule("see", PostFilterField.TEXT, regex = true), compile = compile))
        assertTrue(post.matchesUserPostFilter(rule("see", PostFilterField.TEXT, regex = false), compile = compile))
        assertTrue(post.matchesUserPostFilter(rule("a(b", PostFilterField.NAME, regex = false), compile = compile))
        assertEquals(listOf("see"), seen)
    }

    @Test
    fun repeatedAlternationDoesNotCrashTheMatcher() {
        val post = samplePost(text = "a".repeat(64) + "b", subject = null)
        assertFalse(post.matchesUserPostFilter(rule("(a|aa)+$", PostFilterField.TEXT, regex = true)))
    }

    @Test
    fun nestedQuantifierOnALongNearMissDoesNotRunAway() {
        val input = "a".repeat(256) + "b"
        val post = samplePost(text = input, subject = null)
        val clock = ManualFilterClock()
        val runaway =
            UserContentFilters(
                listOf(rule("(a+)+$", PostFilterField.TEXT, regex = true)),
                clock = clock,
            )
        assertNull(runaway.reasonFor(post))
        assertEquals(0.milliseconds, clock.now)
        val matching =
            UserContentFilters(
                listOf(rule("a+b", PostFilterField.TEXT, regex = true)),
                clock = clock,
            )
        assertEquals("Hidden · a+b", matching.reasonFor(post))
    }

    private fun rejected(validation: PostFilterPatternValidation): PostFilterPatternRejection =
        (validation as PostFilterPatternValidation.Rejected).reason
}

private fun rule(
    pattern: String,
    field: PostFilterField,
    regex: Boolean = false,
    action: PostFilterAction = PostFilterAction.HIDE,
    boards: Set<String> = emptySet(),
    appliesTo: Set<PostFilterTarget> = setOf(PostFilterTarget.THREADS, PostFilterTarget.REPLIES),
    matchCase: Boolean = false,
    expiresAtMillis: Long? = null,
    enabled: Boolean = true,
): PostFilterRule =
    PostFilterRule(
        kind = PostFilterKind.TEXT,
        pattern = pattern,
        regex = regex,
        action = action,
        fields = setOf(field),
        boards = boards,
        appliesTo = appliesTo,
        matchCase = matchCase,
        expiresAtMillis = expiresAtMillis,
        enabled = enabled,
    )

private fun samplePost(
    text: String = "Hello from the garden",
    subject: String? = "A [literal] title",
    opening: Boolean = false,
    board: String = "g",
    name: String? = "Alice",
    md5: String? = "0123456789abcdef0123456789abcdef",
): Post =
    Post(
        id = PostId(2),
        board = BoardId(board),
        threadId = ThreadId(1),
        isOriginalPost = opening,
        subject = subject,
        comment = PostComment("", persistentListOf(PostNode.Text(text))),
        poster =
            PosterInfo(
                name = name,
                tripcode = "!trip",
                posterId = "local-id",
                countryCode = "GB",
                countryName = "United Kingdom",
            ),
        attachments = if (md5 == null) persistentListOf() else persistentListOf(attachment(md5)),
    )

private fun attachment(md5: String): MediaAttachment =
    MediaAttachment(
        id = "file-$md5",
        originalFileName = "file.jpg",
        extension = "jpg",
        type = MediaType.IMAGE,
        sourceUrl = "https://example.test/$md5.jpg",
        thumbnailUrl = "https://example.test/$md5-thumb.jpg",
        md5 = md5,
    )
