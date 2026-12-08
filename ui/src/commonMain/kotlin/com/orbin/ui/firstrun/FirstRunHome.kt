package com.orbin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_browse
import com.orbin.ui.resources.first_run_choose_boards
import com.orbin.ui.resources.first_run_home_body
import com.orbin.ui.resources.first_run_home_title
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunHome(
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .testTag(FirstRunTags.HOME)
            .fillMaxSize()
            .background(LocalScheme.current.ground)
            .padding(OrbinMetrics.SCREEN.dp),
        verticalArrangement = Arrangement.spacedBy(OrbinMetrics.SCREEN.dp),
    ) {
        FirstRunTitle(stringResource(Res.string.first_run_home_title))
        FirstRunBody(stringResource(Res.string.first_run_home_body))
        FirstRunButton(
            label = stringResource(Res.string.first_run_choose_boards),
            onClick = { onIntent(FirstRunIntent.OpenBoards) },
            filled = true,
            modifier = Modifier.fillMaxWidth().testTag(FirstRunTags.CHOOSE),
        )
        FirstRunButton(
            label = stringResource(Res.string.first_run_browse),
            onClick = { onIntent(FirstRunIntent.Browse) },
            filled = false,
            modifier = Modifier.fillMaxWidth().testTag(FirstRunTags.BROWSE),
        )
    }
}
