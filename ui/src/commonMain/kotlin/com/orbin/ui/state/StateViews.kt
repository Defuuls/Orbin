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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                    .background(scheme.raised),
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
    val retry = stringResource(Res.string.ui_try_again)
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        BasicText(text = message, style = roles.body.copy(color = scheme.text))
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
    val retry = stringResource(Res.string.ui_try_again)
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        StateIcon(icon)
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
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
