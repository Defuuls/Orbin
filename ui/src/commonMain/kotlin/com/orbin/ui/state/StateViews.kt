package com.orbin.ui.state

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
        StateIcon()
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
    }
}

@Composable
fun ErrorState(
    title: String,
    body: String,
    onRetry: () -> Unit,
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
        StateIcon()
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

/** 56 dp state circle. The shared chrome icon replaces this drawing when that screen lands. */
@Composable
fun StateIcon(modifier: Modifier = Modifier) {
    val scheme = LocalScheme.current
    Box(
        modifier
            .size(OrbinMetrics.STATE_ICON.dp)
            .clip(CircleShape)
            .background(scheme.raised),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(OrbinMetrics.ICON_STATE_MIN.dp)) {
            val color = scheme.muted
            val stroke = size.minDimension * ICON_STROKE
            val roof = size.height * ROOF
            drawLine(color, Offset(0f, roof), Offset(size.width / 2f, 0f), strokeWidth = stroke)
            drawLine(color, Offset(size.width / 2f, 0f), Offset(size.width, roof), strokeWidth = stroke)
            drawRect(
                color,
                topLeft = Offset(size.width * WALL, roof),
                size = Size(size.width * WALL_SPAN, size.height - roof),
            )
        }
    }
}

private const val SKELETON_ROWS = 3
private const val ICON_STROKE = 0.08f
private const val ROOF = 0.38f
private const val WALL = 0.18f
private const val WALL_SPAN = 0.64f
