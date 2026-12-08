package com.orbin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_choose_boards
import com.orbin.ui.resources.first_run_empty_body
import com.orbin.ui.resources.first_run_empty_title
import com.orbin.ui.resources.first_run_make_yours
import com.orbin.ui.resources.first_run_not_now
import com.orbin.ui.resources.first_run_section_privacy
import com.orbin.ui.resources.first_run_section_theme
import com.orbin.ui.theme.LocalScheme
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
        if (!state.choicesSeen) MakeItYoursCard(onIntent)
        EmptyHome(onIntent)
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
            FirstRunPill(
                label = stringResource(Res.string.first_run_section_theme),
                onClick = { onIntent(FirstRunIntent.OpenTheme) },
                filled = false,
                height = OrbinMetrics.CHIP,
                modifier = Modifier.testTag(FirstRunTags.THEME),
            )
            FirstRunPill(
                label = stringResource(Res.string.first_run_section_privacy),
                onClick = { onIntent(FirstRunIntent.OpenPrivacy) },
                filled = false,
                height = OrbinMetrics.CHIP,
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

@Composable
private fun EmptyHome(onIntent: (FirstRunIntent) -> Unit) {
    val scheme = LocalScheme.current
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        Box(
            Modifier
                .size(OrbinMetrics.STATE_ICON.dp)
                .clip(RoundedCornerShape(OrbinMetrics.THUMB_RADIUS.dp))
                .background(scheme.raised),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(OrbinMetrics.ICON_DEFAULT.dp)
                    .clip(RoundedCornerShape(OrbinMetrics.BADGE_RADIUS.dp))
                    .background(scheme.accent.mark),
            )
        }
        FirstRunTitle(stringResource(Res.string.first_run_empty_title))
        FirstRunBody(stringResource(Res.string.first_run_empty_body))
        FirstRunPill(
            label = stringResource(Res.string.first_run_choose_boards),
            onClick = { onIntent(FirstRunIntent.OpenBoards) },
            filled = true,
            height = OrbinMetrics.BUTTON_OUTLINED,
            modifier = Modifier.testTag(FirstRunTags.CHOOSE),
        )
    }
}
