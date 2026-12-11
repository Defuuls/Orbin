package com.orbin.ui.state

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_loading
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.accentFocus
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
fun SkeletonState(
    modifier: Modifier = Modifier,
    rows: Int = SKELETON_ROWS,
) {
    val scheme = LocalScheme.current
    val loading = stringResource(Res.string.ui_loading)
    Column(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = loading }
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        repeat(rows) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.compact.thumbnail.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp))
                    .background(scheme.placeholder),
            )
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
    }
}

@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        BasicText(text = message.keepTrailingPeriod(), style = roles.body.copy(color = scheme.text))
        TryAgainButton(onRetry = onRetry, focused = focused)
    }
}

/**
 * Title, body, and Try again. [icon] sits in the 56 dp state circle.
 */
@Composable
fun ErrorState(
    title: String,
    body: String,
    onRetry: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        StateIcon(icon)
        BasicText(text = title.keepTrailingPeriod(), style = roles.header.copy(color = scheme.text))
        BasicText(text = body.keepTrailingPeriod(), style = roles.body.copy(color = scheme.muted))
        TryAgainButton(onRetry = onRetry, focused = focused)
    }
}

@Composable
private fun TryAgainButton(
    onRetry: () -> Unit,
    focused: Boolean,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val retry = stringResource(Res.string.ui_try_again)
    Box(
        Modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
            .background(scheme.accent.fill)
            .accentFocus(focused)
            .clickable(role = Role.Button, onClick = onRetry)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = retry, style = roles.label.copy(color = scheme.accent.onFill))
    }
}

/** 56 dp circle. The glyph is [OrbinMetrics.ICON_STATE_MIN] (28 dp) in textMuted. */
@Composable
fun StateIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .testTag(StateTags.ICON)
            .size(OrbinMetrics.STATE_ICON.dp)
            .clip(CircleShape)
            .background(scheme.raised),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.testTag(StateTags.GLYPH).size(OrbinMetrics.ICON_STATE_MIN.dp),
            colorFilter = ColorFilter.tint(scheme.muted),
        )
    }
}

object StateTags {
    const val ICON = "orbin-state-icon"
    const val GLYPH = "orbin-state-glyph"
}

private const val SKELETON_ROWS = 3

/** Left-to-right mark. It holds a trailing period on an English sentence inside an RTL paragraph. */
private const val LTR_MARK = "\u200E"

/**
 * In a right-to-left layout, a trailing period on an English sentence jumps to the start.
 * A left-to-right mark immediately before that period keeps it after the sentence.
 * A sentence whose first letter is itself right-to-left is left unchanged.
 */
@Composable
private fun String.keepTrailingPeriod(): String {
    if (LocalLayoutDirection.current != LayoutDirection.Rtl) return this
    return lineSequence().joinToString("\n") { line ->
        if (line.endsWith('.') && line.firstLetterIsLtr()) {
            line.dropLast(1) + LTR_MARK + "."
        } else {
            line
        }
    }
}

private fun String.firstLetterIsLtr(): Boolean {
    for (ch in this) {
        if (!ch.isLetter()) continue
        return !ch.isRtlLetter()
    }
    return true
}

private fun Char.isRtlLetter(): Boolean = RTL_LETTERS.any { code in it }

private val RTL_LETTERS =
    listOf(
        0x0590..0x05FF,
        0x0700..0x07FF,
        0xFB1D..0xFB4F,
        0x0600..0x06FF,
        0x0750..0x077F,
        0x08A0..0x08FF,
        0xFB50..0xFDFF,
        0xFE70..0xFEFF,
    )
