package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.SavedStateHandle
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabs
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.presentation.nav.TabScreen
import com.orbin.presentation.nav.screen
import com.orbin.ui.root.OrbinRoot
import com.orbin.ui.theme.OrbinTheme
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** This process's choice. The scene can ask more than once (after first run); it is decided once. */
private var launchChoice: Boolean? = null

/**
 * Whether this launch shows the Compose root, decided once per process. It always does, except in
 * a test build asked for the existing root (see [RootChoice]). [perfBuild] is true when the
 * device-perf clips are bundled, which shipping archives never are. The retired Labs trial's
 * user-defaults keys are removed here.
 */
@OptIn(ExperimentalNativeApi::class)
fun composeRootEnabled(perfBuild: Boolean): Boolean =
    launchChoice ?: run {
        RootChoice.RETIRED_TRIAL_KEYS.forEach(NSUserDefaults.standardUserDefaults::removeObjectForKey)
        composeRootChosen(
            testBuild = Platform.isDebugBinary || perfBuild,
            arguments = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String },
        )
    }.also { launchChoice = it }

/** Implemented in Swift: the existing reader, which every tab whose flag is still off shares. */
interface ExistingTabsHost {
    /** Called once, the first time a tab on its existing screen opens. */
    fun makeController(): UIViewController

    /**
     * Shows [tab] ([RootTab.name]). [loaded] are the existing tabs to keep loaded, and [resets]
     * counts how often [tab] has been reselected: when it grows, the tab goes back to its top.
     */
    fun show(
        tab: String,
        loaded: List<String>,
        resets: Int,
    )
}

/**
 * Every tab of the iOS root reads these, all off. A Phase 2 screen moves its tab onto its real
 * [com.orbin.presentation.flags.ScreenFlags] entry in the PR that draws it here. Until then the
 * existing reader keeps embedding a redesigned screen itself when its flag is on, as it does today.
 */
internal val IOS_ROOT_FLAGS = TabFlags(feed = false, boards = false, library = false, settings = false)

/**
 * The existing reader is a whole native screen: VoiceOver and UI tests must reach its views (off by
 * default for interop), and its touches go straight to UIKit, which scrolls it, without Compose
 * holding them back first.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal val EXISTING_READER_INTEROP =
    UIKitInteropProperties(
        interactionMode = UIKitInteropInteractionMode.NonCooperative,
        isNativeAccessibilityEnabled = true,
    )

/**
 * The iOS root: one Compose controller drawing the `:ui` tab bar over
 * the `:presentation` [RootTabs]. A tab on its existing screen shows through [existing].
 *
 * Only the selected tab loads at launch. Tabs stay loaded once opened, and a memory warning
 * releases the ones not on screen. [onFirstFrame] runs once, when the root has drawn its first
 * frame, for the launch signpost.
 */
class IosRoot(
    private val existing: ExistingTabsHost,
    private val onFirstFrame: () -> Unit,
) {
    private val tabs = RootTabs(SavedStateHandle(), flags = IOS_ROOT_FLAGS)

    private val memoryWarnings =
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationDidReceiveMemoryWarningNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> tabs.onMemoryWarning() }

    fun controller(): UIViewController = ComposeUIViewController { Root() }

    /**
     * A tab the existing reader opens itself, such as Home after a board is picked. Opening the tab
     * already on screen does nothing here: it must not count as the reader reselecting it.
     */
    fun open(tab: String) {
        val target = RootTab.entries.firstOrNull { it.name == tab } ?: return
        if (target != tabs.state.value.selected) tabs.select(target)
    }

    fun dispose() {
        NSNotificationCenter.defaultCenter.removeObserver(memoryWarnings)
    }

    @Composable
    private fun Root() {
        val state by tabs.state.collectAsState()
        LaunchedEffect(Unit) {
            withFrameNanos { }
            onFirstFrame()
        }
        OrbinTheme {
            OrbinRoot(
                state = state,
                onSelect = tabs::select,
                existing = { tab -> Existing(tab, state) },
                redesigned = { tab -> error("$tab has no redesigned screen in the iOS root yet; see IOS_ROOT_FLAGS") },
                flags = IOS_ROOT_FLAGS,
            )
        }
    }

    @Composable
    private fun Existing(
        tab: RootTab,
        state: RootTabsState,
    ) {
        UIKitViewController(
            factory = existing::makeController,
            modifier = Modifier.fillMaxSize(),
            properties = EXISTING_READER_INTEROP,
        )
        val loaded = state.visited.filter { it.screen(IOS_ROOT_FLAGS) == TabScreen.Existing }.map { it.name }
        val resets = state.resetCount(tab)
        LaunchedEffect(tab, loaded, resets) { existing.show(tab.name, loaded, resets) }
    }
}
