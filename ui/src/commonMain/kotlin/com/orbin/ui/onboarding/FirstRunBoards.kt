package com.orbin.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTabSpec
import com.orbin.ui.chrome.OrbinTabs
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_adult
import com.orbin.ui.resources.first_run_follow
import com.orbin.ui.resources.first_run_following
import com.orbin.ui.resources.first_run_following_action
import com.orbin.ui.resources.first_run_load_failed
import com.orbin.ui.resources.first_run_no_boards_body
import com.orbin.ui.resources.first_run_no_boards_title
import com.orbin.ui.resources.first_run_saving
import com.orbin.ui.resources.first_run_start
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.text.OrbinUserText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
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
            Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
        ) {
            if (state.sites.size > 1) {
                OrbinTabs(
                    tabs = state.sites.map { OrbinTabSpec(it.id, it.name) },
                    selectedId = state.selectedSiteId,
                    onSelect = { onIntent(FirstRunIntent.SelectSite(it)) },
                )
            }
            StatusLine(state)
        }
        Column(Modifier.weight(1f)) {
            when (val boards = state.boards) {
                FirstRunBoards.Loading -> SkeletonState()
                is FirstRunBoards.Failed ->
                    ErrorState(
                        title = stringResource(Res.string.first_run_load_failed),
                        body = loadText(boards.error),
                        onRetry = { onIntent(FirstRunIntent.RetryBoards) },
                        icon = OrbinIcons.NoConnection,
                    )
                is FirstRunBoards.Ready ->
                    if (boards.boards.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().testTag(FirstRunTags.BOARDS_EMPTY),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            StateIcon(
                                OrbinIcons.Boards,
                                Modifier.padding(
                                    start = OrbinMetrics.SECTION.dp,
                                    top = OrbinMetrics.SECTION.dp,
                                ),
                            )
                            EmptyState(
                                title = stringResource(Res.string.first_run_no_boards_title),
                                body = stringResource(Res.string.first_run_no_boards_body),
                            )
                        }
                    } else {
                        BoardList(boards.boards, state.following, onIntent)
                    }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(OrbinMetrics.SCREEN.dp),
            horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
        ) {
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
    val color = if (problem != null) scheme.danger else scheme.muted
    BasicText(
        text = text,
        style = roles.meta.copy(color = color),
        modifier =
            Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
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
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(OrbinMetrics.DIVIDER.dp)
                    .background(LocalScheme.current.hairline),
            )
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
            .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.TIGHT.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp),
    ) {
        Column(
            Modifier
                .testTag(FirstRunTags.boardText(board.id))
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
        ) {
            OrbinUserText(
                text = board.title,
                modifier = Modifier.fillMaxWidth().testTag(FirstRunTags.boardTitle(board.id)),
                style = roles.title,
                color = scheme.text,
            )
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.TIGHT.dp),
                verticalArrangement = Arrangement.spacedBy(OrbinMetrics.EDGE.dp),
            ) {
                if (board.description.isNotEmpty()) {
                    OrbinUserText(
                        text = isolateEmbeddedLtr(board.description),
                        modifier = Modifier.weight(1f).testTag(FirstRunTags.boardMeta(board.id)),
                        style = roles.meta,
                        color = scheme.muted,
                    )
                }
                if (board.adult) {
                    BasicText(
                        text = stringResource(Res.string.first_run_adult),
                        modifier = Modifier.testTag(FirstRunTags.ADULT),
                        style = roles.caption.copy(color = scheme.caution),
                    )
                }
            }
        }
        FirstRunButton(
            label =
                stringResource(
                    if (followed) Res.string.first_run_following_action else Res.string.first_run_follow,
                ),
            onClick = { onIntent(FirstRunIntent.SetFollow(board.id, !followed)) },
            filled = followed,
            outlined = !followed,
        )
    }
}
