package com.orbin.data.deletedarchive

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
 * FoolFuuka's processed comment HTML, read by the shared [HtmlCommentReader].
 *
 * The markup is the archive's own `comment_processed`, not the live board's HTML: greentext is
 * `span.greentext`, and a quote is an `a.backlink` (often also `op`) rather than `a.quotelink`.
 */
internal object FoolFuukaComment : CommentMarkup {
    fun parse(html: String?): PostComment = HtmlCommentReader.read(html, this)

    override val lineBreakTags: Set<String> = setOf("br")

    override val newlinesAreLineBreaks: Boolean = false

    override fun node(
        tag: HtmlTag,
        children: ImmutableList<PostNode>,
    ): PostNode? {
        val classes =
            tag.cssClass
                .split(' ')
                .filter { it.isNotEmpty() }
                .toSet()
        val quote = "backlink" in classes || "quotelink" in classes || "deadlink" in classes
        val dead = "deadlink" in classes
        val op = "op" in classes
        return when {
            tag.name == "a" && quote -> quoteLink(tag.href, children, dead = dead, op = op)
            dead -> quoteLink(tag.href, children, dead = true, op = op)
            "greentext" in classes || "quote" in classes || tag.name == "blockquote" ->
                CommentNodes.styled(InlineStyle.GREENTEXT, children)
            "spoiler" in classes || tag.name == "s" -> CommentNodes.styled(InlineStyle.SPOILER, children)
            tag.name == "a" -> tag.href?.let { PostNode.Link(it, children) }
            else -> CommentNodes.commonStyle(tag.name)?.let { CommentNodes.styled(it, children) }
        }
    }

    private fun quoteLink(
        href: String?,
        children: List<PostNode>,
        dead: Boolean,
        op: Boolean,
    ): PostNode =
        PostNode.QuoteLink(
            target = CommentNodes.quoteTarget(href, children),
            board = href?.let { BOARD_IN_URL.find(it)?.groupValues?.get(1) }?.let(::BoardId),
            isDead = dead,
            isOp = op,
        )

    private val BOARD_IN_URL = Regex("""https?://[^/]+/([a-z0-9]+)(?:/|$)""")
}
