package com.orbin.core.model

import com.google.common.truth.Truth.assertThat
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * The permanent filter's contract, in three parts: it must catch child sexual abuse material
 * wherever its terms hide (comment, subject, poster name, filename); it must not catch ordinary
 * words that merely contain one of its terms, because a reader cannot delete a term that misfires;
 * and it must not touch anything else, because Orbin shows every other kind of content uncensored.
 */
class PermanentContentFilterTest {
    private fun post(
        subject: String? = null,
        comment: String = "",
        poster: PosterInfo = PosterInfo(),
        fileNames: List<String> = emptyList(),
    ) = Post(
        id = PostId(1),
        board = BoardId("g"),
        threadId = ThreadId(1),
        isOriginalPost = true,
        subject = subject,
        comment = PostComment(raw = comment, nodes = persistentListOf()),
        poster = poster,
        attachments =
            fileNames
                .map { name ->
                    MediaAttachment(
                        id = name,
                        originalFileName = name,
                        extension = name.substringAfterLast('.', ""),
                        type = MediaType.IMAGE,
                        sourceUrl = "https://example.invalid/$name",
                        thumbnailUrl = "https://example.invalid/thumb/$name",
                    )
                }.toImmutableList(),
    )

    @Test
    fun `catches a filtered term in the comment`() {
        assertThat(PermanentContentFilter.matches("selling jailbait pics")).isTrue()
    }

    @Test
    fun `is case insensitive`() {
        assertThat(PermanentContentFilter.matches("LOLICON dump")).isTrue()
    }

    @Test
    fun `treats punctuation and underscores as word boundaries`() {
        assertThat(PermanentContentFilter.matches("cp.webm")).isTrue()
        assertThat(PermanentContentFilter.matches("[cp]")).isTrue()
        assertThat(PermanentContentFilter.matches("cp_link")).isTrue()
    }

    /**
     * Digits are not boundaries, which is what stops the two-letter `cp` from firing inside the
     * alphanumeric hashes and ids that fill imageboard filenames.
     */
    @Test
    fun `does not treat digits as word boundaries`() {
        assertThat(PermanentContentFilter.matches("cp2")).isFalse()
        assertThat(PermanentContentFilter.matches("f8a1cp2b9.jpg")).isFalse()
    }

    /**
     * The reason this filter matches whole words rather than substrings. Every one of these is an
     * ordinary word that contains a filtered term.
     */
    @Test
    fun `does not catch ordinary words that contain a filtered term`() {
        listOf(
            "my cpu is overheating",
            "a torpedo hit",
            "check the pedometer",
            "encyclopedia entry",
            "speedometer broke",
            "pedophilia research funding",
        ).forEach { text ->
            assertThat(PermanentContentFilter.matches(text)).isFalse()
        }
    }

    @Test
    fun `matches a multi-word term however it is spaced`() {
        listOf("child porn", "child-porn", "childporn", "child_porn", "cheese  pizza").forEach { text ->
            assertThat(PermanentContentFilter.matches(text)).isTrue()
        }
    }

    /** Orbin is uncensored apart from this one category; the old shock and violence lists are gone. */
    @Test
    fun `leaves every other kind of content alone`() {
        listOf(
            "gore thread",
            "rekt compilation",
            "guro",
            "beheading video",
            "self harm",
            "death metal",
            "nsfw porn dump",
            "suicide",
            "rent is too high",
        ).forEach { text ->
            assertThat(PermanentContentFilter.matches(text)).isFalse()
        }
    }

    @Test
    fun `ignores blank and missing text`() {
        assertThat(PermanentContentFilter.matches(null)).isFalse()
        assertThat(PermanentContentFilter.matches("")).isFalse()
        assertThat(PermanentContentFilter.matches("   ")).isFalse()
    }

    @Test
    fun `catches a post by its subject`() {
        assertThat(post(subject = "cp thread").isPermanentlyFiltered()).isTrue()
    }

    @Test
    fun `catches a post by its poster name`() {
        assertThat(post(poster = PosterInfo(name = "pedobear")).isPermanentlyFiltered()).isFalse()
        assertThat(post(poster = PosterInfo(name = "pedo bear")).isPermanentlyFiltered()).isTrue()
    }

    @Test
    fun `catches a post whose comment is clean but whose filename is not`() {
        val hidden = post(comment = "look at this", fileNames = listOf("jailbait-set.jpg"))
        assertThat(hidden.isPermanentlyFiltered()).isTrue()
    }

    @Test
    fun `leaves an ordinary post alone`() {
        val ordinary =
            post(
                subject = "Gore thread",
                comment = "current torrent prices",
                fileNames = listOf("cat.jpg", "rekt.webm"),
            )
        assertThat(ordinary.isPermanentlyFiltered()).isFalse()
    }

    @Test
    fun `catches a board by id, title or description`() {
        assertThat(board(id = "cp").isPermanentlyFiltered()).isTrue()
        assertThat(board(title = "Lolicon").isPermanentlyFiltered()).isTrue()
        assertThat(board(description = "jailbait only").isPermanentlyFiltered()).isTrue()
        assertThat(board(id = "gore", title = "Gore").isPermanentlyFiltered()).isFalse()
    }

    @Test
    fun `applies through matchesFilterTokens even with no reader tokens`() {
        assertThat(post(comment = "cp").matchesFilterTokens(emptySet())).isTrue()
        assertThat(board(id = "cp").matchesFilterTokens(emptySet())).isTrue()
        assertThat(post(comment = "gore").matchesFilterTokens(emptySet())).isFalse()
    }

    private fun board(
        id: String = "b",
        title: String = "Random",
        description: String = "",
    ) = Board(id = BoardId(id), title = title, description = description)
}
