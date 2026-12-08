package com.orbin.ui.thread

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_quote
import com.orbin.ui.resources.ui_spoiler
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
    val block: @Composable () -> Unit = {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            lines.forEach { line ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
                    line.forEach { run -> ThreadRunText(post, run, onIntent) }
                }
            }
        }
    }
    if (textSelect) SelectionContainer { block() } else block()
}

@Composable
private fun ThreadRunText(
    post: ThreadPost,
    run: ThreadRun,
    onIntent: (ThreadIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val body = LocalTextRoles.current.body
    when (run) {
        ThreadRun.Break -> Unit
        is ThreadRun.Words -> WordRun(post, run, body, scheme.text, scheme.positive, scheme.muted, onIntent)
        is ThreadRun.Quote -> QuoteRun(post, run, body.copy(color = scheme.accentText), onIntent)
        is ThreadRun.Web ->
            BasicText(
                text = run.label,
                modifier = Modifier.clickable(role = Role.Button) { onIntent(ThreadIntent.OpenLink(run.url)) },
                style = body.copy(color = scheme.accentText),
            )
    }
}

@Composable
private fun WordRun(
    post: ThreadPost,
    run: ThreadRun.Words,
    body: TextStyle,
    text: Color,
    green: Color,
    muted: Color,
    onIntent: (ThreadIntent) -> Unit,
) {
    val covered = run.style == ThreadStyle.Spoiler && run.text.isEmpty()
    val shown = if (covered) stringResource(Res.string.ui_spoiler) else run.text
    val style =
        when (run.style) {
            ThreadStyle.Plain -> body.copy(color = text)
            ThreadStyle.Green -> body.copy(color = green)
            ThreadStyle.Strong -> body.copy(color = text, fontWeight = FontWeight(OrbinMetrics.title.weight))
            ThreadStyle.Spoiler -> spoilerStyle(body, muted)
        }
    val modifier =
        if (covered) {
            Modifier.clickable(role = Role.Button) { onIntent(ThreadIntent.RevealText(post.id)) }
        } else {
            Modifier
        }
    BasicText(text = shown, modifier = modifier, style = style)
}

private fun spoilerStyle(
    body: TextStyle,
    muted: Color,
): TextStyle =
    body.copy(
        color = muted,
        fontSize = OrbinMetrics.caption.size.sp,
        fontWeight = FontWeight(OrbinMetrics.caption.weight),
        letterSpacing = OrbinMetrics.EMPHASIS_TRACKING.sp,
    )

@Composable
private fun QuoteRun(
    post: ThreadPost,
    run: ThreadRun.Quote,
    style: TextStyle,
    onIntent: (ThreadIntent) -> Unit,
) {
    val description = stringResource(Res.string.thread_quote, run.postId)
    val click =
        if (run.reachable) {
            Modifier
                .testTag(ThreadTags.quote(post.id, run.postId))
                .clickable(role = Role.Button) { onIntent(ThreadIntent.JumpTo(run.postId)) }
        } else {
            Modifier
        }
    BasicText(
        text = run.label,
        modifier = click.semantics { contentDescription = description },
        style = if (run.reachable) style else style.copy(color = LocalScheme.current.muted),
    )
}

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
