package com.orbin.provider.vichan

import com.orbin.provider.testing.CommentCorpus
import com.orbin.provider.testing.GoldenText
import org.junit.Test

/** Pins the parsed tree for every corpus input, so a change to comment parsing shows as a reviewed diff. */
class VichanCommentGoldenTest {
    @Test
    fun `parsed comments match the golden file`() {
        GoldenText.assertMatches(
            "src/jvmTest/resources/golden/comments.txt",
            GoldenText.corpus(CommentCorpus.inputs) { VichanCommentParser.parse(it).nodes.toString() },
        )
    }
}
