package com.orbin.ios

import com.orbin.presentation.RedesignFlags
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.ui.firstrun.makeFirstRunController
import platform.UIKit.UIViewController

/** False until Phase 4. The native reader stays the first-run path while this is off. */
fun redesignOnboardingEnabled(): Boolean = RedesignFlags.ONBOARDING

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
