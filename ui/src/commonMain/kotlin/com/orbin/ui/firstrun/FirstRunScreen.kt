package com.orbin.ui.firstrun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewModelScope
import com.orbin.domain.repository.BoardPreferencesRepository
import com.orbin.domain.repository.BoardRepository
import com.orbin.domain.repository.SettingsRepository
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunIntent
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.presentation.state.ScreenState
import com.orbin.provider.api.ProviderRegistry
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.first_run_boards_title
import com.orbin.ui.resources.first_run_empty_title
import com.orbin.ui.resources.first_run_home_title
import com.orbin.ui.resources.first_run_load_failed
import com.orbin.ui.resources.first_run_no_sites
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import kotlinx.coroutines.cancel
import org.jetbrains.compose.resources.stringResource

/** Stateless first run. [onIntent] is the only way the screen changes anything. */
@Composable
fun FirstRunScreen(
    state: ScreenState<FirstRun>,
    onIntent: (FirstRunIntent) -> Unit,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val homeTitle = stringResource(Res.string.first_run_home_title)
    val boardsTitle = stringResource(Res.string.first_run_boards_title)
    val content = state as? ScreenState.Content
    val onHome = content?.data?.step != FirstRunStep.Boards
    Box(modifier.fillMaxSize()) {
        FirstRunFrame(
            title = if (onHome) homeTitle else boardsTitle,
            insets = insets,
            showNav = onHome,
        ) {
            when (state) {
                ScreenState.Loading -> SkeletonState()
                is ScreenState.Empty ->
                    EmptyState(
                        title = stringResource(Res.string.first_run_empty_title),
                        body = stringResource(Res.string.first_run_no_sites),
                    )
                is ScreenState.Failed ->
                    ErrorState(
                        message = stringResource(Res.string.first_run_load_failed),
                        onRetry = { onIntent(FirstRunIntent.RetryBoards) },
                    )
                is ScreenState.Content ->
                    when (state.data.step) {
                        FirstRunStep.Home -> FirstRunHome(state.data, onIntent)
                        FirstRunStep.Boards -> FirstRunBoardPicker(state.data, onIntent)
                    }
            }
        }
        if (content != null) {
            FirstRunSheets(content.data, onIntent)
        }
    }
}

/**
 * Owns the [FirstRunViewModel] for a host. [onLeave] runs when the reader browses without a
 * follow, or after Start has persisted one.
 */
@Composable
fun FirstRunBound(
    registry: ProviderRegistry,
    boards: BoardRepository,
    preferences: BoardPreferencesRepository,
    settings: SettingsRepository,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model =
        remember(registry, boards, preferences, settings) {
            FirstRunViewModel(registry, boards, preferences, settings)
        }
    DisposableEffect(model) { onDispose { model.viewModelScope.cancel() } }
    val state by model.state.collectAsState()
    val data = (state as? ScreenState.Content)?.data
    LaunchedEffect(data?.completed, data?.browsing) {
        if (data?.completed == true || data?.browsing == true) onLeave()
    }
    FirstRunScreen(state, model::onIntent, modifier)
}
