package com.orbin.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.OrbinBottomNav
import com.orbin.ui.chrome.OrbinIcons
import com.orbin.ui.chrome.OrbinTopBar
import com.orbin.ui.chrome.backAction
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_boards_title
import com.orbin.ui.resources.first_run_empty_title
import com.orbin.ui.resources.first_run_home_title
import com.orbin.ui.resources.first_run_load_failed
import com.orbin.ui.resources.first_run_no_sites
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.state.StateIcon
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource

/** Stateless first run. [onIntent] is the only way the screen changes anything. */
@Composable
fun FirstRunScreen(
    state: ScreenState<FirstRun>,
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val scheme = LocalScheme.current
    val homeTitle = stringResource(Res.string.first_run_home_title)
    val boardsTitle = stringResource(Res.string.first_run_boards_title)
    val content = state as? ScreenState.Content
    val onHome = content?.data?.step != FirstRunStep.Boards
    val back =
        if (onHome) {
            null
        } else {
            backAction { onIntent(FirstRunIntent.CloseBoards) }.copy(tag = FirstRunTags.BACK)
        }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(scheme.ground)) {
            OrbinTopBar(
                title = if (onHome) homeTitle else boardsTitle,
                back = back,
                insets = insets,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state) {
                    ScreenState.Loading -> SkeletonState()
                    is ScreenState.Empty ->
                        Column(
                            Modifier.fillMaxWidth().testTag(FirstRunTags.NO_SITES),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            StateIcon(
                                OrbinIcons.HomeEmpty,
                                Modifier.padding(
                                    start = OrbinMetrics.SECTION.dp,
                                    top = OrbinMetrics.SECTION.dp,
                                ),
                            )
                            EmptyState(
                                title = stringResource(Res.string.first_run_empty_title),
                                body = stringResource(Res.string.first_run_no_sites),
                            )
                        }
                    is ScreenState.Failed ->
                        ErrorState(
                            title = stringResource(Res.string.first_run_load_failed),
                            body = loadText(state.error),
                            onRetry = { onIntent(FirstRunIntent.RetryBoards) },
                            icon = OrbinIcons.NoConnection,
                        )
                    is ScreenState.Content ->
                        when (state.data.step) {
                            FirstRunStep.Home -> FirstRunHome(state.data, onIntent)
                            FirstRunStep.Boards -> FirstRunBoardPicker(state.data, onIntent)
                        }
                }
            }
            OrbinBottomNav(
                selected = RootTab.Home,
                onSelect = { tab ->
                    when {
                        tab == RootTab.Home && !onHome -> onIntent(FirstRunIntent.CloseBoards)
                        tab != RootTab.Home -> onIntent(FirstRunIntent.Browse)
                    }
                },
                insets = insets,
            )
        }
        if (content != null) FirstRunSheets(content.data, onIntent, insets)
    }
}

/**
 * Owns the [FirstRunViewModel] for a host. [onLeave] runs when the reader browses without a
 * follow, or after Start has persisted one.
 */
@Composable
fun FirstRunBound(
    model: FirstRunViewModel,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsState()
    val data = (state as? ScreenState.Content)?.data
    LaunchedEffect(data?.completed, data?.browsing) {
        if (data?.completed == true || data?.browsing == true) onLeave()
    }
    FirstRunScreen(state, model::onIntent, modifier)
}
