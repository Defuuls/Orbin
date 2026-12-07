package com.orbin.provider.vichan

import com.orbin.core.model.BoardId
import com.orbin.core.model.InlineStyle
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostNode
import com.orbin.provider.common.CommentMarkup
import com.orbin.provider.common.CommentNodes
import com.orbin.provider.common.HtmlCommentReader
import com.orbin.provider.common.HtmlTag
import kotlinx.collections.immutable.ImmutableList

/**
 * vichan/4chan post markup, read by the shared [HtmlCommentReader].
 *
 * - `<br>`                         → line break (newlines in the text are not)
 * - `<span class="quote">`, `<blockquote>` → greentext
 * - `<span class="heading">`       → heading
 * - `<span class="spoiler">`, `<s>`→ spoiler
 * - `<span class="deadlink">`      → dead quote link (`>>123` to a missing post)
 * - `<a class="quotelink" href>`   → quote link; the board is set when the href names one
 * - `<a href>`                     → link
 * - the common inline styles (see [CommentNodes.commonStyle])
 */
object VichanCommentParser : CommentMarkup {
    fun parse(html: String?): PostComment = HtmlCommentReader.read(html, this)

    override val lineBreakTags: Set<String> = setOf("br")

    override val newlinesAreLineBreaks: Boolean = false

    override fun node(
        tag: HtmlTag,
        children: ImmutableList<PostNode>,
    ): PostNode? {
        val cls = tag.cssClass
        return when {
            tag.name == "a" && cls.contains("quotelink") -> quoteLink(tag.href, children, dead = false)
            cls.contains("deadlink") -> quoteLink(tag.href, children, dead = true)
            cls.contains("quote") || tag.name == "blockquote" -> CommentNodes.styled(InlineStyle.GREENTEXT, children)
            cls.contains("heading") -> CommentNodes.styled(InlineStyle.HEADING, children)
            cls.contains("spoiler") || tag.name == "s" -> CommentNodes.styled(InlineStyle.SPOILER, children)
            tag.name == "a" -> tag.href?.let { PostNode.Link(it, children) }
            else -> CommentNodes.commonStyle(tag.name)?.let { CommentNodes.styled(it, children) }
        }
    }

    private fun quoteLink(
        href: String?,
        children: List<PostNode>,
        dead: Boolean,
    ): PostNode =
        PostNode.QuoteLink(
            target = CommentNodes.quoteTarget(href, children, POST_ANCHOR),
            board = href?.let { BOARD_IN_PATH.find(it)?.groupValues?.get(1) }?.let(::BoardId),
            isDead = dead,
            isOp = false,
        )

    // 4chan anchors are `#p123` (post) or `#q123` (quote); vichan's are bare `#123`.
    private val POST_ANCHOR = Regex("""#[pq]?(\d+)""")
    private val BOARD_IN_PATH = Regex("""/([a-z0-9]+)/(?:res|thread)/""")
}
