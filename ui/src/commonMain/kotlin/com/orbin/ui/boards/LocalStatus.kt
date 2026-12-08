package com.orbin.ui.boards

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

internal enum class LocalMark { Boards, Offline }

/**
 * Title, muted body, and a 56 dp circle until the shared state icon from chrome is on main.
 * The glyph is 24 dp in muted. It is a placeholder for OrbinIcons.
 */
@Composable
internal fun MarkedStatus(
    title: String,
    body: String,
    mark: LocalMark,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Column(
        modifier.fillMaxWidth().padding(OrbinMetrics.SECTION.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        MarkedIcon(mark, scheme.muted)
        BasicText(text = title, style = roles.header.copy(color = scheme.text))
        BasicText(text = body, style = roles.body.copy(color = scheme.muted))
        if (onRetry != null) {
            val retry = stringResource(Res.string.ui_try_again)
            Box(
                Modifier
                    .touchTarget()
                    .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
                    .background(scheme.accent.fill)
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(horizontal = OrbinMetrics.SCREEN.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(text = retry, style = roles.label.copy(color = scheme.accent.onFill))
            }
        }
    }
}

@Composable
private fun MarkedIcon(
    mark: LocalMark,
    color: Color,
) {
    val scheme = LocalScheme.current
    Box(
        Modifier
            .size(OrbinMetrics.STATE_ICON.dp)
            .clip(CircleShape)
            .background(scheme.raised),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(OrbinMetrics.ICON_DEFAULT.dp)) {
            when (mark) {
                LocalMark.Boards -> boards(color)
                LocalMark.Offline -> offline(color)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.boards(color: Color) {
    val radius = CornerRadius(size.minDimension * CORNER)
    drawRoundRect(
        color,
        topLeft = Offset(size.width * INSET, size.height * BOARD_TOP),
        size = Size(size.width * BOARD_WIDTH, size.height * BOARD_HEIGHT),
        cornerRadius = radius,
    )
    drawRoundRect(
        color,
        topLeft = Offset(size.width * INSET, size.height * BOARD_SECOND),
        size = Size(size.width * BOARD_WIDTH, size.height * BOARD_HEIGHT),
        cornerRadius = radius,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.offline(color: Color) {
    drawCircle(
        color,
        radius = size.minDimension * CLOUD_LEFT,
        center =
            Offset(
                size.width * CLOUD_LEFT_X,
                size.height * CLOUD_Y,
            ),
    )
    drawCircle(
        color,
        radius = size.minDimension * CLOUD_RIGHT,
        center =
            Offset(
                size.width * CLOUD_RIGHT_X,
                size.height * CLOUD_TOP,
            ),
    )
    drawRoundRect(
        color,
        topLeft = Offset(size.width * CLOUD_BASE_X, size.height * CLOUD_Y),
        size = Size(size.width * CLOUD_BASE_W, size.height * CLOUD_BASE_H),
        cornerRadius = CornerRadius(size.minDimension * CORNER),
    )
    drawLine(
        color = color,
        start = Offset(size.width * SLASH_START, size.height * SLASH_START),
        end = Offset(size.width * SLASH_END, size.height * SLASH_END),
        strokeWidth = size.minDimension * SLASH_STROKE,
    )
}

private const val CORNER = 0.08f
private const val INSET = 0.16f
private const val BOARD_TOP = 0.18f
private const val BOARD_SECOND = 0.54f
private const val BOARD_WIDTH = 0.68f
private const val BOARD_HEIGHT = 0.26f
private const val CLOUD_LEFT = 0.18f
private const val CLOUD_RIGHT = 0.24f
private const val CLOUD_LEFT_X = 0.38f
private const val CLOUD_RIGHT_X = 0.58f
private const val CLOUD_Y = 0.5f
private const val CLOUD_TOP = 0.4f
private const val CLOUD_BASE_X = 0.18f
private const val CLOUD_BASE_W = 0.64f
private const val CLOUD_BASE_H = 0.26f
private const val SLASH_START = 0.22f
private const val SLASH_END = 0.8f
private const val SLASH_STROKE = 0.1f
