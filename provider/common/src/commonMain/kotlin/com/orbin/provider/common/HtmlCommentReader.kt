package com.orbin.provider.common

import com.orbin.core.model.InlineStyle
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostId
import com.orbin.core.model.PostNode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** An opening tag as an engine's [CommentMarkup] sees it. [href] has already passed [HtmlText.safeLinkHref]. */
data class HtmlTag(
    /** Lowercase tag name, e.g. `span`. */
    val name: String,
    /** The `class` attribute, lowercased, or empty. */
    val cssClass: String,
    /** The `href` attribute if it is a safe link, else null. */
    val href: String?,
)

/** What one engine's post markup means. The shared reader does the tokenising, nesting and safety. */
interface CommentMarkup {
    /** Tags that are a line break, e.g. `br`. Other void and self-closing tags produce nothing. */
    val lineBreakTags: Set<String>

    /** Whether a literal newline in the text is a line break (LynxChan) or ordinary whitespace (vichan). */
    val newlinesAreLineBreaks: Boolean

    /** The node for [tag] around [children], or null to keep just the children (an unknown tag). */
    fun node(
        tag: HtmlTag,
        children: ImmutableList<PostNode>,
    ): PostNode?
}

/**
 * Reads engine post HTML into the engine-agnostic [PostComment] tree. Deliberately not a full HTML
 * library: post markup is a small, well-known subset, and a focused reader keeps the hot path cheap
 * and every rule unit-testable.
 *
 * - Entities are decoded with [HtmlText.decodeEntities]; links pass [HtmlText.safeLinkHref].
 * - Unknown tags are transparent: their text is kept. A stray closing tag is ignored and an
 *   unclosed one ends with the comment.
 * - Nesting deeper than [MAX_NESTING_DEPTH] is flattened rather than recursed, so hostile markup
 *   cannot overflow the stack.
 */
object HtmlCommentReader {
    fun read(
        html: String?,
        markup: CommentMarkup,
    ): PostComment {
        if (html.isNullOrEmpty()) return PostComment.Empty
        val tokens = tokenize(html, markup)
        val (nodes, _) = parseNodes(tokens, 0, stopTag = null, depth = 0, markup = markup)
        return PostComment(raw = html, nodes = nodes)
    }

    private sealed interface Token {
        data class Text(
            val value: String,
        ) : Token

        data class Open(
            val tag: HtmlTag,
        ) : Token

        data class Close(
            val name: String,
        ) : Token

        data object LineBreak : Token
    }

    private val VOID_TAGS = setOf("br", "wbr", "hr")

    private fun tokenize(
        html: String,
        markup: CommentMarkup,
    ): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < html.length) {
            val lt = html.indexOf('<', i)
            if (lt < 0) {
                appendText(tokens, html.substring(i), markup)
                break
            }
            if (lt > i) appendText(tokens, html.substring(i, lt), markup)
            val gt = html.indexOf('>', lt)
            if (gt < 0) {
                appendText(tokens, html.substring(lt), markup)
                break
            }
            parseTag(html.substring(lt + 1, gt).trim(), markup)?.let(tokens::add)
            i = gt + 1
        }
        return tokens
    }

    private fun appendText(
        tokens: MutableList<Token>,
        raw: String,
        markup: CommentMarkup,
    ) {
        if (raw.isEmpty()) return
        if (!markup.newlinesAreLineBreaks) {
            tokens.add(Token.Text(HtmlText.decodeEntities(raw)))
            return
        }
        val lines = raw.replace("\r\n", "\n").split('\n')
        lines.forEachIndexed { index, line ->
            if (line.isNotEmpty()) tokens.add(Token.Text(HtmlText.decodeEntities(line)))
            if (index != lines.lastIndex) tokens.add(Token.LineBreak)
        }
    }

    private fun parseTag(
        raw: String,
        markup: CommentMarkup,
    ): Token? {
        val selfClosing = raw.endsWith("/")
        val body = raw.removeSuffix("/").trim()
        if (body.startsWith("/")) return Token.Close(body.removePrefix("/").trim().lowercase())
        val name = body.takeWhile { !it.isWhitespace() }.lowercase()
        return when {
            name in markup.lineBreakTags -> Token.LineBreak
            name in VOID_TAGS || selfClosing -> null
            else ->
                Token.Open(
                    HtmlTag(
                        name = name,
                        cssClass = attribute(body, "class")?.lowercase().orEmpty(),
                        href = HtmlText.safeLinkHref(attribute(body, "href")),
                    ),
                )
        }
    }

    /** The value of [name] in a tag body: quoted with `"` or `'`, or bare up to whitespace. */
    private fun attribute(
        tagBody: String,
        name: String,
    ): String? {
        val key = "$name="
        var searchFrom = 0
        var index = -1
        while (searchFrom < tagBody.length) {
            val found = tagBody.indexOf(key, startIndex = searchFrom, ignoreCase = true)
            if (found < 0) break
            if (found == 0 || tagBody[found - 1].isWhitespace()) {
                index = found
                break
            }
            searchFrom = found + 1
        }
        if (index < 0) return null
        val after = tagBody.substring(index + key.length)
        val quote = after.firstOrNull()
        val rawValue =
            if (quote == '"' || quote == '\'') {
                after.substring(1, after.indexOf(quote, 1).takeIf { it > 0 } ?: after.length)
            } else {
                after.takeWhile { !it.isWhitespace() }
            }
        return HtmlText.decodeEntities(rawValue)
    }

    private fun parseNodes(
        tokens: List<Token>,
        start: Int,
        stopTag: String?,
        depth: Int,
        markup: CommentMarkup,
    ): Pair<ImmutableList<PostNode>, Int> {
        val out = mutableListOf<PostNode>()
        var i = start
        while (i < tokens.size) {
            when (val token = tokens[i]) {
                is Token.Text -> {
                    out.add(PostNode.Text(token.value))
                    i++
                }
                Token.LineBreak -> {
                    out.add(PostNode.LineBreak)
                    i++
                }
                is Token.Close -> {
                    if (token.name == stopTag) return out.toImmutableList() to (i + 1)
                    i++
                }
                is Token.Open -> i = parseOpenTag(tokens, i, token.tag, depth, markup, out)
            }
        }
        return out.toImmutableList() to i
    }

    /**
     * Reads the children of the tag opened at [openIndex], appends the engine's node for it (or just
     * the children, for an unknown tag) and returns the next index. Beyond [MAX_NESTING_DEPTH] the
     * tag is dropped without recursing.
     */
    private fun parseOpenTag(
        tokens: List<Token>,
        openIndex: Int,
        tag: HtmlTag,
        depth: Int,
        markup: CommentMarkup,
        out: MutableList<PostNode>,
    ): Int {
        if (depth >= MAX_NESTING_DEPTH) return openIndex + 1
        val (children, next) = parseNodes(tokens, openIndex + 1, tag.name, depth + 1, markup)
        val node = markup.node(tag, children)
        if (node != null) out.add(node) else out.addAll(children)
        return next
    }

    /** Hard cap on tag nesting; deeper input is flattened, not recursed. */
    const val MAX_NESTING_DEPTH = 32
}

/** Building blocks engines use in [CommentMarkup.node]. */
object CommentNodes {
    /**
     * The inline style most engines share for [tagName], or null. `s` is not included: vichan and
     * 4chan use it for spoilers, LynxChan for strikethrough.
     */
    fun commonStyle(tagName: String): InlineStyle? =
        when (tagName) {
            "strong", "b" -> InlineStyle.BOLD
            "em", "i" -> InlineStyle.ITALIC
            "u" -> InlineStyle.UNDERLINE
            "strike", "del" -> InlineStyle.STRIKETHROUGH
            "pre", "code" -> InlineStyle.CODE
            else -> null
        }

    fun styled(
        style: InlineStyle,
        children: ImmutableList<PostNode>,
    ): PostNode = PostNode.Styled(style, children)

    /** `#123`: the post number in a quote link's anchor. */
    val POST_ANCHOR = Regex("""#(\d+)""")

    /**
     * The post a quote link points at: group 1 of [anchor] in [href], else the first number in the
     * link text, else 0.
     */
    fun quoteTarget(
        href: String?,
        children: List<PostNode>,
        anchor: Regex = POST_ANCHOR,
    ): PostId {
        val fromHref =
            href?.let {
                anchor
                    .find(it)
                    ?.groupValues
                    ?.get(1)
                    ?.toLongOrNull()
            }
        return PostId(fromHref ?: NUMBER.find(plainText(children))?.value?.toLongOrNull() ?: 0L)
    }

    /** The visible text of [nodes], ignoring quote links and line breaks. */
    fun plainText(nodes: List<PostNode>): String =
        buildString {
            nodes.forEach { node ->
                when (node) {
                    is PostNode.Text -> append(node.text)
                    is PostNode.Styled -> append(plainText(node.children))
                    is PostNode.Link -> append(plainText(node.children))
                    else -> Unit
                }
            }
        }

    private val NUMBER = Regex("""\d+""")
}
