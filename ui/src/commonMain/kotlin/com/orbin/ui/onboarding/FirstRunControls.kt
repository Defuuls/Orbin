package com.orbin.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextDirection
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
    const val HOME = "first-run-home"
    const val BOARDS = "first-run-boards"
    const val START = "first-run-start"
    const val CHOOSE = "first-run-choose"
    const val NOT_NOW = "first-run-not-now"
    const val THEME = "first-run-theme"
    const val PRIVACY = "first-run-privacy"
    const val BACK = "first-run-back"

    fun boardText(id: String) = "first-run-board-text-$id"

    fun boardTitle(id: String) = "first-run-board-title-$id"

    const val ADULT = "first-run-adult"
    const val CARD = "first-run-card"

    fun boardMeta(id: String) = "first-run-board-meta-$id"

    const val SAVE_RETRY = "first-run-save-retry"
    const val SAVE_DISMISS = "first-run-save-dismiss"
    const val BOARDS_EMPTY = "first-run-boards-empty"
}

@Composable
internal fun FirstRunTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    BasicText(
        text = text,
        style = roles.header.copy(color = scheme.text),
        modifier = modifier.fillMaxWidth().semantics { heading() },
    )
}

@Composable
internal fun FirstRunBody(text: String) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = roles.body.copy(color = scheme.muted, textDirection = TextDirection.Ltr),
    )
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
internal fun FirstRunButton(
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val background = if (filled) scheme.accent.fill else Color.Transparent
    val foreground = if (filled) scheme.accent.onFill else scheme.text
    val shape = RoundedCornerShape(OrbinMetrics.CONTROL_RADIUS.dp)
    Box(
        modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .alpha(if (enabled) 1f else OrbinMetrics.DISABLED_ROW_ALPHA)
            .clip(shape)
            .background(background)
            .then(
                if (outlined) {
                    Modifier.border(BorderStroke(OrbinMetrics.DIVIDER.dp, scheme.hairline), shape)
                } else {
                    Modifier
                },
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = roles.label.copy(color = foreground))
    }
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
