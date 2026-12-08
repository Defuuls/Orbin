package com.orbin.ui.post

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_new
import com.orbin.ui.resources.ui_new_reply
import com.orbin.ui.resources.ui_op
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.depthSurface
import org.jetbrains.compose.resources.stringResource

object ReplyTags {
    const val FRESH = "reply-new"
}

/**
 * Flat reply. Depth is a tint from the accent, not a deep indent.
 * A new reply has a thin live-colored edge and a visible NEW label.
 */
@Composable
fun ReplyRow(
    reply: ReplySummary,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val density = OrbinMetrics.compact
    val ground = scheme.surface
    val fresh = stringResource(Res.string.ui_new)
    val newReply = stringResource(Res.string.ui_new_reply)
    val op = stringResource(Res.string.ui_op)
    Column(modifier.fillMaxWidth().background(ground)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(ground)) {
            if (reply.depth > 0) {
                Box(
                    Modifier
                        .width(density.newEdge.dp)
                        .fillMaxHeight()
                        .background(depthSurface(scheme.surface, scheme.accentText, reply.depth)),
                )
            }
            if (reply.fresh) {
                Box(
                    Modifier
                        .width(density.newEdge.dp)
                        .fillMaxHeight()
                        .background(scheme.live),
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(
                        start = (density.paddingX + reply.depth * density.replyIndent).dp,
                        end = density.paddingX.dp,
                        top = density.paddingY.dp,
                        bottom = density.paddingY.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
                    BasicText(text = reply.author, style = roles.label.copy(color = scheme.text))
                    if (reply.originalPoster) {
                        BasicText(text = op, style = roles.caption.copy(color = scheme.live))
                    }
                    if (reply.fresh) {
                        BasicText(
                            text = fresh,
                            modifier =
                                Modifier
                                    .testTag(ReplyTags.FRESH)
                                    .semantics { contentDescription = newReply },
                            style = roles.caption.copy(color = scheme.live),
                        )
                    }
                    BasicText(text = reply.time, style = roles.figures.copy(color = scheme.muted))
                }
                BasicText(text = reply.body, style = roles.body.copy(color = scheme.text))
            }
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}
