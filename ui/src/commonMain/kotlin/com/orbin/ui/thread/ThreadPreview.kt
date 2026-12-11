package com.orbin.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.thread.ThreadIntent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.thread_backlink
import com.orbin.ui.resources.thread_preview_close
import com.orbin.ui.resources.thread_preview_open
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** Posts that quote [post]. Empty when nobody does, so a row without them stays as it was. */
@Composable
internal fun BacklinkRow(
    post: ThreadPost,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (post.backlinks.isEmpty()) return
    val scheme = LocalScheme.current
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        post.backlinks.forEach { target ->
            val label = ">>$target"
            val description = stringResource(Res.string.thread_backlink, target)
            BasicText(
                text = label.isolateLtr(),
                modifier =
                    Modifier
                        .testTag(ThreadTags.backlink(post.id, target))
                        .touchTarget()
                        .clickable(role = Role.Button) { onIntent(ThreadIntent.Preview(target)) }
                        .semantics { contentDescription = description },
                style = LocalTextRoles.current.label.copy(color = scheme.accentText),
            )
        }
    }
}

/** The post a quote or backlink opened, over the list. Another quote opens the next one. */
@Composable
internal fun ThreadPreview(
    post: ThreadPost,
    onIntent: (ThreadIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier
            .fillMaxWidth()
            .background(scheme.surface)
            .testTag(ThreadTags.PREVIEW)
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        OrbinUserText(
            text = post.author.isolateEmbeds(),
            style = roles.label,
            color = scheme.text,
        )
        ThreadBodyBlock(post, textSelect = false, onIntent = onIntent)
        BacklinkRow(post, onIntent)
        Row(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp)) {
            PreviewAction(stringResource(Res.string.thread_preview_close), ThreadTags.PREVIEW_CLOSE) {
                onIntent(ThreadIntent.ClosePreview)
            }
            PreviewAction(stringResource(Res.string.thread_preview_open), ThreadTags.PREVIEW_OPEN) {
                onIntent(ThreadIntent.JumpTo(post.id))
            }
        }
    }
}

@Composable
private fun PreviewAction(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    BasicText(
        text = label,
        modifier =
            Modifier
                .testTag(tag)
                .touchTarget()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = OrbinMetrics.TIGHT.dp),
        style = LocalTextRoles.current.label.copy(color = LocalScheme.current.accentText),
    )
}
