package com.orbin.ios

import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.presentation.firstrun.readerNeedsFirstRun
import com.orbin.presentation.flags.ScreenFlags
import com.orbin.ui.onboarding.makeFirstRunController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UIKit.UIViewController

/** False until Phase 4. The native reader stays the first-run path while this is off. */
fun redesignOnboardingEnabled(): Boolean = ScreenFlags.ONBOARDING

/**
 * True when this cold start should open first run: setup is not complete and nothing is followed.
 * Same decision Android makes in MainViewModel before it shows the wizard.
 */
fun iosReaderNeedsFirstRun(onResult: (Boolean) -> Unit) {
    AppGraph.scope.launch {
        val show =
            readerNeedsFirstRun(
                AppGraph.settingsStore,
                AppGraph.providerRegistry,
                AppGraph.boardPreferences,
            )
        withContext(Dispatchers.Main) { onResult(show) }
    }
}

/**
 * Shared first run for a fresh install. [onLeave] returns to the reader, whether or not a board
 * was followed. #999 removed the Compose first run; this is that path, behind the flag.
 */
fun firstRunViewController(onLeave: () -> Unit): UIViewController =
    makeFirstRunController(
        model =
            FirstRunViewModel(
                AppGraph.providerRegistry,
                AppGraph.boardRepository,
                AppGraph.boardPreferences,
                AppGraph.settingsStore,
            ),
        onLeave = onLeave,
    )
