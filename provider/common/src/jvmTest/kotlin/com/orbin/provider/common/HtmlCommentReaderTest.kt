package com.orbin.provider.common

import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.InlineStyle
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

class HtmlCommentReaderTest {
    /** A minimal engine: `b` is bold, `a` a link, everything else transparent; records the tags it saw. */
    private class TestMarkup(
        override val lineBreakTags: Set<String> = setOf("br"),
        override val newlinesAreLineBreaks: Boolean = false,
    ) : CommentMarkup {
        val seen = mutableListOf<HtmlTag>()

        override fun node(
            tag: HtmlTag,
            children: ImmutableList<PostNode>,
        ): PostNode? {
            seen += tag
            return when (tag.name) {
                "b" -> CommentNodes.styled(InlineStyle.BOLD, children)
                "a" -> tag.href?.let { PostNode.Link(it, children) }
                else -> null
            }
        }
    }

    private fun read(
        html: String?,
        markup: CommentMarkup = TestMarkup(),
    ) = HtmlCommentReader.read(html, markup).nodes

    @Test
    fun `null and empty input are the empty comment`() {
        assertThat(HtmlCommentReader.read(null, TestMarkup())).isEqualTo(PostComment.Empty)
        assertThat(HtmlCommentReader.read("", TestMarkup())).isEqualTo(PostComment.Empty)
    }

    @Test
    fun `the raw html is kept`() {
        assertThat(HtmlCommentReader.read("<b>x</b>", TestMarkup()).raw).isEqualTo("<b>x</b>")
    }

    @Test
    fun `line breaks come from the engine's tags and optionally from newlines`() {
        assertThat(read("a<br>b<br/>c<hr>d<wbr>e"))
            .containsExactly(
                PostNode.Text("a"),
                PostNode.LineBreak,
                PostNode.Text("b"),
                PostNode.LineBreak,
                PostNode.Text("c"),
                PostNode.Text("d"),
                PostNode.Text("e"),
            ).inOrder()
        assertThat(read("a\nb")).containsExactly(PostNode.Text("a\nb"))
        assertThat(read("a\r\nb\n", TestMarkup(lineBreakTags = setOf("br", "hr"), newlinesAreLineBreaks = true)))
            .containsExactly(PostNode.Text("a"), PostNode.LineBreak, PostNode.Text("b"), PostNode.LineBreak)
            .inOrder()
    }

    @Test
    fun `tags reach the engine with a lowercase name and class and only a safe href`() {
        val markup = TestMarkup()
        read(
            """<A CLASS="QuoteLink" HREF="#p1">x</A><a href="javascript:alert(1)">y</a><span class='Spoiler'>z</span>""",
            markup,
        )
        assertThat(markup.seen)
            .containsExactly(
                HtmlTag("a", "quotelink", "#p1"),
                HtmlTag("a", "", null),
                HtmlTag("span", "spoiler", null),
            ).inOrder()
    }

    @Test
    fun `attributes are found only as whole attribute names`() {
        val markup = TestMarkup()
        read("""<span data-class="quote" title="class=x">a</span>""", markup)
        assertThat(markup.seen.single().cssClass).isEmpty()
    }

    @Test
    fun `unknown tags keep their text and an unsafe link becomes text`() {
        assertThat(read("""<font color=red>red</font> <a href="data:x">d</a>"""))
            .containsExactly(PostNode.Text("red"), PostNode.Text(" "), PostNode.Text("d"))
            .inOrder()
    }

    @Test
    fun `stray closing tags are ignored and unclosed tags end with the comment`() {
        assertThat(read("</b>a<b>bold"))
            .containsExactly(
                PostNode.Text("a"),
                PostNode.Styled(InlineStyle.BOLD, persistentListOf(PostNode.Text("bold"))),
            ).inOrder()
        assertThat(read("a < b and <b")).containsExactly(PostNode.Text("a "), PostNode.Text("< b and <b")).inOrder()
    }

    @Test
    fun `nesting beyond the cap is flattened instead of recursed`() {
        val depth = 10_000
        val nodes = read("<b>".repeat(depth) + "deep" + "</b>".repeat(depth))
        assertThat(CommentNodes.plainText(nodes)).isEqualTo("deep")
        var levels = 0
        var current: List<PostNode> = nodes
        while (current.singleOrNull() is PostNode.Styled) {
            levels++
            current = (current.single() as PostNode.Styled).children
        }
        assertThat(levels).isEqualTo(HtmlCommentReader.MAX_NESTING_DEPTH)
    }

    @Test
    fun `common styles leave s to the engine`() {
        assertThat(listOf("b", "strong", "i", "em", "u", "strike", "del", "pre", "code").map(CommentNodes::commonStyle))
            .containsExactly(
                InlineStyle.BOLD,
                InlineStyle.BOLD,
                InlineStyle.ITALIC,
                InlineStyle.ITALIC,
                InlineStyle.UNDERLINE,
                InlineStyle.STRIKETHROUGH,
                InlineStyle.STRIKETHROUGH,
                InlineStyle.CODE,
                InlineStyle.CODE,
            ).inOrder()
        assertThat(CommentNodes.commonStyle("s")).isNull()
        assertThat(CommentNodes.commonStyle("span")).isNull()
    }

    @Test
    fun `quote targets come from the href anchor then the text then zero`() {
        val text = listOf(PostNode.Text(">>456"))
        assertThat(CommentNodes.quoteTarget("/g/res/1.html#123", text)).isEqualTo(PostId(123))
        assertThat(CommentNodes.quoteTarget("#p789", text, Regex("""#[pq]?(\d+)"""))).isEqualTo(PostId(789))
        assertThat(CommentNodes.quoteTarget("#p789", text)).isEqualTo(PostId(456))
        assertThat(CommentNodes.quoteTarget(null, text)).isEqualTo(PostId(456))
        assertThat(CommentNodes.quoteTarget(null, listOf(PostNode.Text(">>x")))).isEqualTo(PostId(0))
    }

    @Test
    fun `plain text ignores quote links and line breaks`() {
        val nodes =
            listOf(
                PostNode.Text("a"),
                PostNode.LineBreak,
                PostNode.Styled(InlineStyle.BOLD, persistentListOf(PostNode.Text("b"))),
                PostNode.QuoteLink(PostId(1), null, isOp = false, isDead = false),
                PostNode.Link("https://x", persistentListOf(PostNode.Text("c"))),
            )
        assertThat(CommentNodes.plainText(nodes)).isEqualTo("abc")
    }
}
