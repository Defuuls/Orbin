package com.orbin.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_choose_boards
import com.orbin.ui.resources.first_run_empty_body
import com.orbin.ui.resources.first_run_empty_title
import com.orbin.ui.resources.first_run_make_yours
import com.orbin.ui.resources.first_run_not_now
import com.orbin.ui.resources.first_run_section_privacy
import com.orbin.ui.resources.first_run_section_theme
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunHome(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .testTag(FirstRunTags.HOME)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        val error = state.saveError
        if (error != null && state.sheet == FirstRunSheet.None && !state.saveNoticeDismissed) {
            SaveFailureRow(
                message = saveFailureMessage(error),
                onRetry = { onIntent(FirstRunIntent.RetrySave) },
                onDismiss = { onIntent(FirstRunIntent.DismissSaveNotice) },
                inset = false,
            )
        }
        val notice = state.problem
        if (notice != null) {
            BasicText(
                text = problemText(notice),
                modifier = Modifier.fillMaxWidth(),
                style = LocalTextRoles.current.body.copy(color = LocalScheme.current.danger),
            )
        }
        if (!state.choicesSeen) MakeItYoursCard(onIntent)
        StateIcon(OrbinIcons.HomeEmpty)
        FirstRunTitle(stringResource(Res.string.first_run_empty_title))
        FirstRunBody(stringResource(Res.string.first_run_empty_body))
        FirstRunButton(
            label = stringResource(Res.string.first_run_choose_boards),
            onClick = { onIntent(FirstRunIntent.OpenBoards) },
            filled = true,
            modifier = Modifier.testTag(FirstRunTags.CHOOSE),
        )
    }
}

@Composable
private fun MakeItYoursCard(onIntent: (FirstRunIntent) -> Unit) {
    val scheme = LocalScheme.current
    Column(
        Modifier
            .testTag(FirstRunTags.CARD)
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrbinMetrics.CARD_RADIUS.dp))
            .background(scheme.raised)
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        FirstRunTitle(stringResource(Res.string.first_run_make_yours))
        Row(horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp)) {
            FirstRunRingedButton(
                label = stringResource(Res.string.first_run_section_theme),
                onClick = { onIntent(FirstRunIntent.OpenTheme) },
                modifier = Modifier.testTag(FirstRunTags.THEME),
            )
            FirstRunRingedButton(
                label = stringResource(Res.string.first_run_section_privacy),
                onClick = { onIntent(FirstRunIntent.OpenPrivacy) },
                modifier = Modifier.testTag(FirstRunTags.PRIVACY),
            )
        }
        FirstRunRingedButton(
            label = stringResource(Res.string.first_run_not_now),
            onClick = { onIntent(FirstRunIntent.DismissChoices) },
            modifier = Modifier.testTag(FirstRunTags.NOT_NOW),
        )
    }
}
