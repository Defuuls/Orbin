package com.orbin.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRunSaveError
import com.orbin.ui.chrome.OrbinIconButton
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_privacy_save_failed
import com.orbin.ui.resources.first_run_theme_save_failed
import com.orbin.ui.resources.ui_close
import com.orbin.ui.resources.ui_try_again
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun saveFailureMessage(error: FirstRunSaveError): String =
    when (error) {
        FirstRunSaveError.Theme -> stringResource(Res.string.first_run_theme_save_failed)
        FirstRunSaveError.Privacy -> stringResource(Res.string.first_run_privacy_save_failed)
    }

/**
 * Inline save failure. The message takes the leftover width beside Try again.
 * [onDismiss] is the Home ✕. The sheet leaves it off.
 */
@Composable
internal fun SaveFailureRow(
    message: String,
    onRetry: () -> Unit,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    inset: Boolean = true,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val retry = stringResource(Res.string.ui_try_again)
    Row(
        modifier.padding(horizontal = if (inset) OrbinMetrics.SCREEN.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        AlertGlyph(Modifier.size(OrbinMetrics.ICON_SMALL.dp))
        BasicText(
            text = message,
            modifier = Modifier.weight(1f),
            style = roles.body.copy(color = scheme.text),
        )
        Box(
            Modifier
                .testTag(FirstRunTags.SAVE_RETRY)
                .sizeIn(
                    minWidth = OrbinMetrics.TOUCH_ANDROID.dp,
                    minHeight = OrbinMetrics.TOUCH_ANDROID.dp,
                )
                .clickable(role = Role.Button, onClick = onRetry),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = retry,
                style = roles.body.copy(color = scheme.text),
            )
        }
        if (onDismiss != null) {
            OrbinIconButton(
                icon = OrbinIcons.Clear,
                label = stringResource(Res.string.ui_close),
                onClick = onDismiss,
                tint = scheme.text,
                modifier = Modifier.testTag(FirstRunTags.SAVE_DISMISS),
            )
        }
    }
}

@Composable
private fun AlertGlyph(modifier: Modifier = Modifier) {
    val color = LocalScheme.current.caution
    Canvas(modifier) {
        val stroke = OrbinMetrics.DIVIDER.dp.toPx() * 1.5f
        val path =
            Path().apply {
                moveTo(size.width / 2f, stroke)
                lineTo(size.width - stroke, size.height - stroke)
                lineTo(stroke, size.height - stroke)
                close()
            }
        drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawLine(
            color = color,
            start = Offset(size.width / 2f, size.height * 0.38f),
            end = Offset(size.width / 2f, size.height * 0.62f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(color, radius = stroke, center = Offset(size.width / 2f, size.height * 0.76f))
    }
}
