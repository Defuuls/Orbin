package com.orbin.ui.firstrun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.firstrun.FirstRunProblem
import com.orbin.presentation.state.UiError
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_finish_failed
import com.orbin.ui.resources.first_run_load_failed
import com.orbin.ui.resources.first_run_need_follow
import com.orbin.ui.resources.first_run_offline
import com.orbin.ui.resources.first_run_save_failed
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

internal object FirstRunTags {
    const val CHOICES = "first-run-choices"
    const val HOME = "first-run-home"
    const val BOARDS = "first-run-boards"
    const val START = "first-run-start"
    const val CHOOSE = "first-run-choose"
    const val NOT_NOW = "first-run-not-now"
    const val THEME = "first-run-theme"
    const val PRIVACY = "first-run-privacy"
    const val THEME_CHECK = "first-run-theme-check"
    const val BACK = "first-run-back"
    const val CARD = "first-run-card"
}

@Composable
internal fun FirstRunTitle(text: String) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    BasicText(
        text = text,
        style = roles.header.copy(color = scheme.text),
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
internal fun FirstRunBody(text: String) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    BasicText(text = text, style = roles.body.copy(color = scheme.muted))
}

@Composable
internal fun FirstRunRingedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(
        modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_OUTLINED.dp)
            .alpha(if (enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
            .border(
                BorderStroke(OrbinMetrics.FOCUS_RING.dp, scheme.accent.mark),
                RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp),
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = roles.label.copy(color = scheme.text))
    }
}

@Composable
internal fun FirstRunPill(
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
    height: Int = OrbinMetrics.BUTTON_OUTLINED,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    Box(
        modifier.touchTarget().clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(height.dp)
                .clip(shape)
                .then(
                    if (filled) {
                        Modifier.background(scheme.accent.fill)
                    } else {
                        Modifier
                            .border(BorderStroke(OrbinMetrics.FOCUS_RING.dp, scheme.hairline), shape)
                            .background(Color.Transparent)
                    },
                ).padding(horizontal = OrbinMetrics.INSET.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style = roles.label.copy(color = if (filled) scheme.accent.onFill else scheme.text),
            )
        }
    }
}

@Composable
internal fun FirstRunButton(
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val background = if (filled) scheme.accent.fill else scheme.raised
    val foreground = if (filled) scheme.accent.onFill else scheme.text
    Box(
        modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .alpha(if (enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .clip(RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp))
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = roles.label.copy(color = foreground))
    }
}

@Composable
internal fun FirstRunHairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(OrbinMetrics.DIVIDER.dp)
            .background(LocalScheme.current.hairline),
    )
}

@Composable
internal fun problemText(problem: FirstRunProblem): String =
    when (problem) {
        FirstRunProblem.NeedFollow -> stringResource(Res.string.first_run_need_follow)
        FirstRunProblem.SaveFollow -> stringResource(Res.string.first_run_save_failed)
        FirstRunProblem.Finish -> stringResource(Res.string.first_run_finish_failed)
    }

@Composable
internal fun loadText(error: UiError): String =
    when (error.detail) {
        MessageKey.ERROR_OFFLINE_DETAIL -> stringResource(Res.string.first_run_offline)
        else -> stringResource(Res.string.first_run_load_failed)
    }
