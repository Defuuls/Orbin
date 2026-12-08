package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_new_count
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/**
 * Jump pill for Feed ("12 new") and Thread ("1 new"). Violet capsule, white 13/16 weight 700,
 * 12 dp horizontal padding, at least 32 dp tall, inside a 48 dp hit box. Hidden at 0.
 * The count is an LTR isolate. [onClick] is a button whose name comes from strings.
 */
@Composable
fun OrbinNewCountPill(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (count == 0) return
    val scheme = LocalScheme.current
    val description = stringResource(Res.string.ui_new_count, count.toString())
    val label = stringResource(Res.string.ui_new_count, count.toString().isolateLtr())
    Box(
        modifier
            .testTag(NewCountTags.PILL)
            .defaultMinSize(
                minWidth = OrbinMetrics.ICON_BUTTON.dp,
                minHeight = OrbinMetrics.ICON_BUTTON.dp,
            ).semantics { contentDescription = description }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .testTag(NewCountTags.CAPSULE)
                .heightIn(min = OrbinMetrics.CHIP.dp)
                .clip(RoundedCornerShape(OrbinMetrics.PILL.dp))
                .background(scheme.accent.fill)
                .padding(horizontal = OrbinMetrics.INSET.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                modifier = Modifier.testTag(NewCountTags.LABEL),
                style =
                    LocalTextRoles.current.label.copy(
                        color = scheme.accent.onFill,
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Content,
                    ),
                softWrap = false,
                maxLines = 1,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

/**
 * Inline "+N new" for a meta line. color.live (cyan), with the count and its plus sign in an
 * LTR isolate.
 */
@Composable
fun OrbinNewCount(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val label = stringResource(Res.string.ui_new_count, "+$count".isolateLtr())
    BasicText(
        text = label,
        modifier = modifier.testTag(NewCountTags.META),
        style =
            LocalTextRoles.current.meta.copy(
                color = scheme.live,
                textDirection = TextDirection.Content,
            ),
        softWrap = false,
        maxLines = 1,
        overflow = TextOverflow.Visible,
    )
}

object NewCountTags {
    const val PILL = "new-count-pill"
    const val CAPSULE = "new-count-capsule"
    const val LABEL = "new-count-label"
    const val META = "new-count-meta"
}
