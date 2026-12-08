package com.orbin.ui.onboarding

import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.firstrun.FirstRunViewModel
import com.orbin.ui.theme.OrbinTheme
import platform.UIKit.UIViewController

/** The shared first run, hosted by the iOS app when the onboarding flag is on. */
fun makeFirstRunController(
    model: FirstRunViewModel,
    onLeave: () -> Unit,
): UIViewController =
    ComposeUIViewController {
        OrbinTheme {
            FirstRunBound(model = model, onLeave = onLeave)
        }
    }
