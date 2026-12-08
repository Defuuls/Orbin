package com.orbin.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_quote
import com.orbin.ui.resources.thread_quote_dead
import com.orbin.ui.text.appendLtrIsolated
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ThreadBodyBlock(
    post: ThreadPost,
    textSelect: Boolean,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = linesOf(post.body)
    if (lines.isEmpty()) return
    val direction = postParagraphDirection(post)
    val block: @Composable () -> Unit = {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            lines.forEach { line ->
                val quote = line.singleOrNull() as? ThreadRun.Quote
                if (quote != null) {
                    QuoteRun(post, quote, direction, onIntent)
                } else {
                    InlineLine(post, line, direction, onIntent)
                }
            }
        }
    }
    if (textSelect) SelectionContainer { block() } else block()
}

@Composable
private fun InlineLine(
    post: ThreadPost,
    line: List<ThreadRun>,
    direction: TextDirection,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val body = LocalTextRoles.current.body
    val dead =
        line.mapNotNull { run ->
            (run as? ThreadRun.Quote)?.takeIf { !it.reachable }?.let {
                stringResource(
                    Res.string.thread_quote_dead,
                    it.postId,
                )
            }
        }
    val text =
        buildAnnotatedString {
            val ink = LineInk(scheme.text, scheme.positive, scheme.muted, scheme.accentText)
            line.forEach { run -> appendRun(post, run, ink, scheme.live, onIntent) }
        }
    val described =
        if (dead.isEmpty()) {
            Modifier
        } else {
            Modifier.semantics { contentDescription = dead.joinToString(separator = ". ") }
        }
    BasicText(
        text = text,
        modifier = described.fillMaxWidth(),
        style = body.asPostLine(direction, scheme.text),
    )
}

private data class LineInk(
    val text: Color,
    val green: Color,
    val muted: Color,
    val accent: Color,
)

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendRun(
    post: ThreadPost,
    run: ThreadRun,
    ink: LineInk,
    cyan: Color,
    onIntent: (ThreadIntent) -> Unit,
) {
    when (run) {
        ThreadRun.Break -> Unit
        is ThreadRun.Words -> appendWords(post, run, ink, onIntent)
        is ThreadRun.Quote -> appendQuote(run, ink.accent, ink.muted, onIntent)
        is ThreadRun.Web ->
            withLink(
                LinkAnnotation.Clickable("web-${run.url}", TextLinkStyles(SpanStyle(color = cyan))) {
                    onIntent(ThreadIntent.OpenLink(run.url))
                },
            ) { appendLtrIsolated(run.label) }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendWords(
    post: ThreadPost,
    run: ThreadRun.Words,
    ink: LineInk,
    onIntent: (ThreadIntent) -> Unit,
) {
    val covered = run.style == ThreadStyle.Spoiler && run.text.isEmpty()
    val shown = if (covered) "" else run.text
    val color =
        when (run.style) {
            ThreadStyle.Plain -> ink.text
            ThreadStyle.Green -> ink.green
            ThreadStyle.Strong -> ink.text
            ThreadStyle.Spoiler -> ink.muted
        }
    val weight = if (run.style == ThreadStyle.Strong) FontWeight(OrbinMetrics.title.weight) else null
    if (covered) {
        withLink(
            LinkAnnotation.Clickable("spoiler-${post.id}", TextLinkStyles(SpanStyle(color = ink.muted))) {
                onIntent(ThreadIntent.RevealText(post.id))
            },
        ) { append("\u25CF\u25CF\u25CF") }
    } else {
        withStyle(SpanStyle(color = color, fontWeight = weight)) { append(shown.isolateEmbeds()) }
    }
}

private fun androidx.compose.ui.text.AnnotatedString.Builder.appendQuote(
    run: ThreadRun.Quote,
    accent: Color,
    muted: Color,
    onIntent: (ThreadIntent) -> Unit,
) {
    if (!run.reachable) {
        withStyle(SpanStyle(color = muted)) { appendLtrIsolated(run.label) }
        return
    }
    withLink(
        LinkAnnotation.Clickable("quote-${run.postId}", TextLinkStyles(SpanStyle(color = accent))) {
            onIntent(ThreadIntent.JumpTo(run.postId))
        },
    ) { appendLtrIsolated(run.label) }
}

@Composable
private fun QuoteRun(
    post: ThreadPost,
    run: ThreadRun.Quote,
    direction: TextDirection,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val body = LocalTextRoles.current.body
    if (!run.reachable) {
        val description = stringResource(Res.string.thread_quote_dead, run.postId)
        BasicText(
            text = run.label.isolateLtr(),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            style = body.asPostLine(direction, scheme.muted),
        )
        return
    }
    val description = stringResource(Res.string.thread_quote, run.postId)
    BasicText(
        text = run.label.isolateLtr(),
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(ThreadTags.quote(post.id, run.postId))
                .clickable(role = Role.Button) { onIntent(ThreadIntent.JumpTo(run.postId)) }
                .semantics { contentDescription = description },
        style = body.asPostLine(direction, scheme.accentText),
    )
}

/** One direction for every line, from the first strong letter in the post. Quote marks are not strong. */
internal fun postParagraphDirection(post: ThreadPost): TextDirection {
    for (run in post.body) {
        val text =
            when (run) {
                ThreadRun.Break -> continue
                is ThreadRun.Words -> run.text
                is ThreadRun.Quote -> run.label
                is ThreadRun.Web -> run.label
            }
        for (ch in text) {
            ch.strongDirection()?.let { return it }
        }
    }
    return TextDirection.Ltr
}

private fun Char.strongDirection(): TextDirection? {
    val code = code
    if (isLatin(code)) return TextDirection.Ltr
    if (RTL_RANGES.any { code in it }) return TextDirection.Rtl
    return null
}

private fun isLatin(code: Int): Boolean =
    code in 'A'.code..'Z'.code || code in 'a'.code..'z'.code || code in LATIN_EXTENDED

private fun TextStyle.asPostLine(
    direction: TextDirection,
    color: Color,
): TextStyle = copy(color = color, textDirection = direction, textAlign = TextAlign.Start)

private val LATIN_EXTENDED = 0x00C0..0x024F
private val RTL_RANGES =
    listOf(
        0x0590..0x05FF,
        0xFB1D..0xFB4F,
        0x0600..0x06FF,
        0x0750..0x077F,
        0x08A0..0x08FF,
        0xFB50..0xFDFF,
        0xFE70..0xFEFF,
    )

internal fun linesOf(runs: List<ThreadRun>): List<List<ThreadRun>> {
    if (runs.isEmpty()) return emptyList()
    val lines = mutableListOf<MutableList<ThreadRun>>()
    var current = mutableListOf<ThreadRun>()
    runs.forEach { run ->
        if (run is ThreadRun.Break) {
            lines.add(current)
            current = mutableListOf()
        } else {
            current.add(run)
        }
    }
    lines.add(current)
    return lines
}
