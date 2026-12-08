package com.orbin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_adult
import com.orbin.ui.resources.first_run_back
import com.orbin.ui.resources.first_run_boards_body
import com.orbin.ui.resources.first_run_boards_title
import com.orbin.ui.resources.first_run_empty_boards
import com.orbin.ui.resources.first_run_following
import com.orbin.ui.resources.first_run_saving
import com.orbin.ui.resources.first_run_start
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FirstRunBoardPicker(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalScheme.current
    val canStart = state.totalFollowing > 0 && !state.saving && !state.completed
    Column(
        modifier
            .testTag(FirstRunTags.BOARDS)
            .fillMaxSize()
            .background(scheme.ground),
    ) {
        Column(
            Modifier.padding(OrbinMetrics.SCREEN.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            FirstRunTitle(stringResource(Res.string.first_run_boards_title))
            FirstRunBody(stringResource(Res.string.first_run_boards_body))
            if (state.sites.size > 1) SiteChoices(state, onIntent)
            StatusLine(state)
        }
        Column(Modifier.weight(1f)) {
            when (val boards = state.boards) {
                FirstRunBoards.Loading -> SkeletonState()
                is FirstRunBoards.Failed ->
                    ErrorState(loadText(boards.error), onRetry = { onIntent(FirstRunIntent.RetryBoards) })
                is FirstRunBoards.Ready ->
                    if (boards.boards.isEmpty()) {
                        EmptyState(
                            stringResource(Res.string.first_run_boards_title),
                            stringResource(Res.string.first_run_empty_boards),
                        )
                    } else {
                        BoardList(boards.boards, state.following, onIntent)
                    }
            }
        }
        FirstRunHairline()
        Row(
            Modifier.fillMaxWidth().padding(OrbinMetrics.SCREEN.dp),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
            FirstRunButton(
                label = stringResource(Res.string.first_run_back),
                onClick = { onIntent(FirstRunIntent.CloseBoards) },
                filled = false,
                modifier = Modifier.weight(1f).testTag(FirstRunTags.BACK),
            )
            FirstRunButton(
                label = stringResource(Res.string.first_run_start),
                onClick = { onIntent(FirstRunIntent.Complete) },
                filled = true,
                enabled = canStart,
                modifier = Modifier.weight(1f).testTag(FirstRunTags.START),
            )
        }
    }
}

@Composable
private fun SiteChoices(
    state: FirstRun,
    onIntent: (FirstRunIntent) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
    ) {
        state.sites.forEach { site ->
            val selected = site.id == state.selectedSiteId
            val scheme = LocalScheme.current
            BasicText(
                text = site.name,
                style = LocalTextRoles.current.label.copy(color = if (selected) scheme.accent.onFill else scheme.text),
                modifier =
                    Modifier
                        .touchTarget()
                        .heightIn(min = OrbinMetrics.CHIP.dp)
                        .background(if (selected) scheme.accent.fill else scheme.raised)
                        .selectable(selected = selected, role = Role.RadioButton) {
                            onIntent(FirstRunIntent.SelectSite(site.id))
                        }.padding(horizontal = OrbinMetrics.INSET.dp, vertical = OrbinMetrics.TIGHT.dp),
            )
        }
    }
}

@Composable
private fun StatusLine(state: FirstRun) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    val problem = state.problem
    val text =
        when {
            state.saving -> stringResource(Res.string.first_run_saving)
            problem != null -> problemText(problem)
            else -> pluralStringResource(Res.plurals.first_run_following, state.totalFollowing, state.totalFollowing)
        }
    BasicText(
        text = text,
        style = roles.meta.copy(color = if (problem != null) scheme.danger else scheme.muted),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun BoardList(
    boards: List<FirstRunBoard>,
    following: Set<String>,
    onIntent: (FirstRunIntent) -> Unit,
) {
    LazyColumn {
        items(items = boards, key = { it.id }, contentType = { "board" }) { board ->
            BoardRow(board, followed = board.id in following, onIntent = onIntent)
            FirstRunHairline()
        }
    }
}

@Composable
private fun BoardRow(
    board: FirstRunBoard,
    followed: Boolean,
    onIntent: (FirstRunIntent) -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
            .toggleable(
                value = followed,
                role = Role.Switch,
                onValueChange = { onIntent(FirstRunIntent.SetFollow(board.id, it)) },
            ).padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp)) {
            BasicText(text = board.title, style = roles.title.copy(color = scheme.text))
            if (board.description.isNotEmpty()) {
                BasicText(text = board.description, style = roles.meta.copy(color = scheme.muted))
            }
        }
        if (board.adult) {
            BasicText(
                text = stringResource(Res.string.first_run_adult),
                style = roles.caption.copy(color = scheme.caution),
            )
        }
    }
}
