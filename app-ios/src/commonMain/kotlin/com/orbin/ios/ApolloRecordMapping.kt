package com.orbin.ios

import com.orbin.core.model.InlineStyle
import com.orbin.core.model.Post
import com.orbin.core.model.PostComment
import com.orbin.core.model.PostNode
import com.orbin.core.model.ThreadKey
import com.orbin.core.model.ThreadMemory
import com.orbin.domain.thread.projectReplyRows
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderMetadata

/** One styled run in an [ApolloRichText] body; offsets are UTF-16, as NSString counts them. */
data class ApolloTextSpan(
    val start: Int,
    val length: Int,
    /** One of greentext, quote, spoiler, bold, italic, code or link. */
    val kind: String,
    /** The quoted post number for a quote, the address for a link. */
    val target: String?,
)

data class ApolloRichText(
    val text: String,
    val spans: List<ApolloTextSpan>,
)

/** A post in the order the reader shows it, with how far it is nested under the posts it answers. */
data class ApolloThreadRow(
    val post: Post,
    val depth: Int,
)

/**
 * Reply order for the native reader: each answer directly under the post it quotes, nested by
 * depth, so the indent bars and branch collapse have a real tree. A post quoted from several
 * places keeps only its main place; the reader has no preview rows.
 */
fun apolloThreadRows(
    posts: List<Post>,
    source: String,
): List<ApolloThreadRow> {
    val byId = posts.associateBy { it.id }
    return projectReplyRows(posts, source)
        .filterNot { it.preview }
        .mapNotNull { row -> byId[row.postId]?.let { ApolloThreadRow(it, row.depth) } }
}

/** New since the last visit; nothing is new on a first visit, when no post has been recorded yet. */
fun apolloPostIsUnread(
    postId: Long,
    memory: ThreadMemory,
): Boolean = memory.knownPostIds.isNotEmpty() && postId !in memory.knownPostIds

/** A short age such as `now`, `5m`, `3h`, `2d`, `4w` or `1y`; blank when the time is unknown. */
fun apolloRelativeTime(
    millis: Long,
    nowMillis: Long,
): String {
    if (millis <= 0L) return ""
    val minutes = ((nowMillis - millis).coerceAtLeast(0L)) / MINUTE_MILLIS
    return when {
        minutes < 1 -> "now"
        minutes < MINUTES_PER_HOUR -> "${minutes}m"
        minutes < MINUTES_PER_DAY -> "${minutes / MINUTES_PER_HOUR}h"
        minutes < MINUTES_PER_WEEK -> "${minutes / MINUTES_PER_DAY}d"
        minutes < MINUTES_PER_YEAR -> "${minutes / MINUTES_PER_WEEK}w"
        else -> "${minutes / MINUTES_PER_YEAR}y"
    }
}

/** The thread's page on its site, for sharing. */
fun apolloThreadWebUrl(
    meta: ProviderMetadata,
    key: ThreadKey,
): String {
    val base = meta.baseUrl.trimEnd('/')
    return if (meta.engine == EngineKind.FOURCHAN || key.provider.value == "fourchan") {
        "$base/${key.board.value}/thread/${key.thread.value}"
    } else {
        "$base/${key.board.value}/res/${key.thread.value}.html"
    }
}

/** The comment as text plus styled runs for quotes, greentext, spoilers and links. */
fun apolloRichText(comment: PostComment): ApolloRichText {
    if (comment.nodes.isEmpty()) return ApolloRichText(comment.raw.trim(), emptyList())
    val builder = RichTextBuilder()
    builder.walk(comment.nodes)
    return builder.finish()
}

private class RichTextBuilder {
    private val out = StringBuilder()
    private val spans = mutableListOf<ApolloTextSpan>()

    fun walk(nodes: List<PostNode>) {
        nodes.forEach { node ->
            val start = out.length
            when (node) {
                is PostNode.Text -> text(node.text)
                PostNode.LineBreak -> out.append('\n')
                is PostNode.Styled -> {
                    walk(node.children)
                    styleKind(node.style)?.let { mark(start, it) }
                }
                is PostNode.Link -> {
                    if (node.children.isEmpty()) out.append(node.url) else walk(node.children)
                    spans.removeAll { it.kind == "link" && it.start >= start }
                    mark(start, "link", node.url)
                }
                is PostNode.QuoteLink -> {
                    out.append(">>")
                    node.board?.let { out.append(">/").append(it.value).append('/') }
                    out.append(node.target.value)
                    val quoted = if (node.board == null) "${node.target.value}" else null
                    mark(start, "quote", quoted)
                }
            }
        }
    }

    fun finish(): ApolloRichText {
        val lead = out.length - out.trimStart().length
        val text = out.trim().toString()
        val shifted =
            spans.mapNotNull { span ->
                val begin = (span.start - lead).coerceAtLeast(0)
                val end = (span.start + span.length - lead).coerceAtMost(text.length)
                if (end > begin) span.copy(start = begin, length = end - begin) else null
            }
        return ApolloRichText(text, shifted)
    }

    private fun text(value: String) {
        val start = out.length
        out.append(value)
        bareUrl.findAll(value).forEach { match ->
            val url = match.value.trimEnd(*trailingPunctuation)
            val target = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
            spans += ApolloTextSpan(start + match.range.first, url.length, "link", target)
        }
    }

    private fun mark(
        start: Int,
        kind: String,
        target: String? = null,
    ) {
        if (out.length > start) spans += ApolloTextSpan(start, out.length - start, kind, target)
    }
}

private fun styleKind(style: InlineStyle): String? =
    when (style) {
        InlineStyle.GREENTEXT -> "greentext"
        InlineStyle.QUOTE_TEXT -> "greentext"
        InlineStyle.SPOILER -> "spoiler"
        InlineStyle.BOLD, InlineStyle.HEADING -> "bold"
        InlineStyle.ITALIC -> "italic"
        InlineStyle.CODE -> "code"
        else -> null
    }

private val bareUrl = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"']+""")
private val trailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']')

private const val MINUTE_MILLIS = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 1_440L
private const val MINUTES_PER_WEEK = 10_080L
private const val MINUTES_PER_YEAR = 525_600L
