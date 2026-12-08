package com.orbin.provider.lynxchan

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
 * LynxChan's rendered `markdown` field (despite the name, HTML - see
 * [com.orbin.provider.lynxchan.api.LynxChanCatalogThread]), read by the shared [HtmlCommentReader].
 * LynxChan emits literal newlines rather than `<br>`, and its quote-link hrefs always name the
 * board, even for same-board quotes, so same- vs cross-board is decided against [currentBoard].
 *
 * - literal `\n`, `<br>`, `<hr>`          -> line break
 * - `<span class="greenText">`            -> greentext
 * - `<span class="redText">`              -> heading (`==text==`)
 * - `<span class="spoiler">`              -> spoiler
 * - `<s>`                                 -> strikethrough (`~~text~~`)
 * - `<a class="quoteLink" href>`          -> post quote (`>>N` / `>>>/board/N`)
 * - `<a href="/board/">` (no quoteLink)   -> board link, made absolute on [siteUrl]
 * - `<a href>`                            -> link
 * - the common inline styles (see [CommentNodes.commonStyle])
 */
internal class LynxChanCommentParser private constructor(
    private val currentBoard: String,
    private val siteUrl: String,
) : CommentMarkup {
    override val lineBreakTags: Set<String> = LINE_BREAK_TAGS

    override val newlinesAreLineBreaks: Boolean = true

    override fun node(
        tag: HtmlTag,
        children: ImmutableList<PostNode>,
    ): PostNode? {
        val cls = tag.cssClass
        return when {
            tag.name == "a" && cls.contains("quotelink") -> quoteLink(tag.href, children)
            tag.name == "a" -> tag.href?.let { PostNode.Link(absoluteBoardLink(it), children) }
            cls.contains("greentext") -> CommentNodes.styled(InlineStyle.GREENTEXT, children)
            cls.contains("redtext") -> CommentNodes.styled(InlineStyle.HEADING, children)
            cls.contains("spoiler") -> CommentNodes.styled(InlineStyle.SPOILER, children)
            tag.name == "s" -> CommentNodes.styled(InlineStyle.STRIKETHROUGH, children)
            else -> CommentNodes.commonStyle(tag.name)?.let { CommentNodes.styled(it, children) }
        }
    }

    private fun quoteLink(
        href: String?,
        children: List<PostNode>,
    ): PostNode {
        val hrefBoard = href?.let { BOARD_IN_PATH.find(it)?.groupValues?.get(1) }
        return PostNode.QuoteLink(
            target = CommentNodes.quoteTarget(href, children),
            board = hrefBoard?.takeIf { it != currentBoard }?.let(::BoardId),
            isDead = false,
            isOp = false,
        )
    }

    /** LynxChan renders `>>>/board/` as a site-relative path with no post; it opens on the site. */
    private fun absoluteBoardLink(href: String): String = if (BOARD_LINK.matches(href)) "$siteUrl$href" else href

    companion object {
        fun parse(
            html: String?,
            currentBoard: String,
            siteUrl: String,
        ): PostComment = HtmlCommentReader.read(html, LynxChanCommentParser(currentBoard, siteUrl))

        private val LINE_BREAK_TAGS = setOf("br", "hr")
        private val BOARD_IN_PATH = Regex("""^/([a-z0-9]+)/""")
        private val BOARD_LINK = Regex("""^/([a-z0-9]+)/$""")
    }
}
