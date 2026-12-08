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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_new
import com.orbin.ui.resources.ui_new_reply
import com.orbin.ui.resources.ui_op
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.withIsolatedMachineRuns
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.TypeStep
import org.jetbrains.compose.resources.stringResource

object ReplyTags {
    const val FRESH = "reply-new"
}

/**
 * Flat reply. Depth is a muted rail at every level, not a tint and not a deep indent.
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
                        .width(OrbinMetrics.REPLY_RAIL.dp)
                        .fillMaxHeight()
                        .background(scheme.muted),
                )
            }
            if (reply.fresh) {
                Box(
                    Modifier
                        .width(OrbinMetrics.NEW_REPLY_EDGE.dp)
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
                    OrbinUserText(text = reply.author, style = roles.label, color = scheme.text)
                    if (reply.originalPoster) {
                        BasicText(text = op, style = marker(roles, OrbinMetrics.opLabel, scheme.live))
                    }
                    if (reply.fresh) {
                        BasicText(
                            text = fresh,
                            modifier =
                                Modifier
                                    .testTag(ReplyTags.FRESH)
                                    .semantics { contentDescription = newReply },
                            style = marker(roles, OrbinMetrics.newLabel, scheme.live),
                        )
                    }
                    BasicText(text = reply.time.isolateLtr(), style = roles.figures.copy(color = scheme.muted))
                }
                OrbinUserText(
                    text = reply.body.withIsolatedMachineRuns(),
                    modifier = Modifier.fillMaxWidth(),
                    style = roles.body,
                    color = scheme.text,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(OrbinMetrics.DIVIDER.dp).background(scheme.hairline))
    }
}

private fun marker(
    roles: TextRoles,
    step: TypeStep,
    color: Color,
): TextStyle =
    roles.caption.copy(
        color = color,
        fontSize = step.size.sp,
        lineHeight = step.line.sp,
        fontWeight = FontWeight(step.weight),
        letterSpacing = step.tracking.sp,
    )
