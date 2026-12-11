package com.orbin.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.compose.ui.window.ComposeUIViewController
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabs
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabScreen
import com.orbin.presentation.nav.savedStateWithRootTab
import com.orbin.presentation.nav.screen
import com.orbin.ui.root.OrbinRoot
import com.orbin.ui.theme.OrbinTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/** This process's choice. The scene can ask more than once (after first run); it is decided once. */
private var launchChoice: Boolean? = null

private fun wallClockMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

private val launchGuard =
    ComposeRootLaunchGuard(UserDefaultsLaunchStore, ::wallClockMillis, currentAppBuild())
private val selectedTab = RootTabPersistence(UserDefaultsSelectedTabStore)

/**
 * Whether this launch shows the Compose root, decided once per process.
 *
 * It does, unless [ComposeRootLaunchGuard] says this launch must open the existing root, or a
 * test build asks for the existing root (see [RootChoice]). [perfBuild] is true when the
 * device-perf clips are bundled, which shipping archives never are. The retired Labs trial's
 * user-defaults keys are removed on the first launch that still finds them.
 */
@OptIn(ExperimentalNativeApi::class)
fun composeRootEnabled(perfBuild: Boolean): Boolean =
    launchChoice ?: run {
        removeRetiredTrialKeysOnce()
        composeRootChosen(
            testBuild = Platform.isDebugBinary || perfBuild,
            arguments = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String },
            launchGuardAllowsCompose = launchGuard.allowsComposeRoot(),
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
 * releases the ones not on screen. The selected tab is read back from [RootTabPersistence], so
 * it survives the process being killed. [onFirstFrame] runs once, when the root has drawn its
 * first frame, for the launch signpost. [onDrawTimedOut] runs when that frame has not arrived
 * within [ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS] and nothing has drawn yet, so the screen
 * the host replaces is blank. A frame that arrives after that swap is ignored.
 *
 * [ComposeRootLaunchGuard.rootWillBuild] runs here, after [composeRootEnabled] has already
 * decided this launch may build the root. Building before that decision would look like a
 * launch that never drew.
 */
class IosRoot(
    private val existing: ExistingTabsHost,
    private val onFirstFrame: () -> Unit,
    private val onDrawTimedOut: () -> Unit,
    private val windowId: String = "",
) {
    private val tabs = RootTabs(savedStateWithRootTab(openingTab()), flags = IOS_ROOT_FLAGS)
    private val frameScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var settled = false
    private var frameWatch: Job? = null

    private val memoryWarnings =
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationDidReceiveMemoryWarningNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> tabs.onMemoryWarning() }

    init {
        launchGuard.rootWillBuild()
        frameWatch =
            frameScope.launch {
                delay(ComposeRootLaunchGuard.DRAW_LIMIT_MILLIS)
                if (settled || !launchGuard.consumeMissedDraw()) return@launch
                settled = true
                onDrawTimedOut()
            }
    }

    fun controller(): UIViewController = ComposeUIViewController { Root() }

    /**
     * A tab the existing reader opens itself, such as Home after a board is picked. Opening the tab
     * already on screen does nothing here: it must not count as the reader reselecting it.
     */
    fun open(tab: String) {
        val target = RootTab.entries.firstOrNull { it.name == tab } ?: return
        if (target != tabs.state.value.selected) selectTab(target)
    }

    fun dispose() {
        settled = true
        frameWatch?.cancel()
        frameScope.cancel()
        NSNotificationCenter.defaultCenter.removeObserver(memoryWarnings)
    }

    /**
     * The primary window restores the saved tab and is the only one that writes it back.
     * A second window starts on Home and keeps later choices in its own record.
     */
    private fun openingTab(): RootTab {
        val persisted = selectedTab.restore(IOS_ROOT_FLAGS)
        if (windowId.isEmpty()) return persisted
        val directory = IosWindows.directory
        val known = directory.session(windowId)
        val primary = known == null || directory.isPrimary(windowId)
        val tab = if (primary) persisted else RootTab.Home
        if (known == null) {
            directory.attach(windowId, 0.dp, 0.dp, tab)
        } else if (primary) {
            directory.selectTab(windowId, tab)
        }
        return tab
    }

    private fun selectTab(tab: RootTab) {
        tabs.select(tab)
        val selected = tabs.state.value.selected
        if (windowId.isNotEmpty()) IosWindows.directory.selectTab(windowId, selected)
        if (windowId.isEmpty() || IosWindows.directory.isPrimary(windowId)) {
            selectedTab.remember(selected)
        }
    }

    private fun onFirstComposeFrame() {
        if (settled) return
        settled = true
        frameWatch?.cancel()
        // A frame has drawn, so this is no longer a blank window. A late frame does not count
        // and does not replace the screen; the miss stays for the next launch.
        launchGuard.rootDrew()
        onFirstFrame()
    }

    @Composable
    private fun Root() {
        val state by tabs.state.collectAsState()
        LaunchedEffect(Unit) {
            withFrameNanos { }
            onFirstComposeFrame()
        }
        OrbinTheme {
            OrbinRoot(
                state = state,
                onSelect = ::selectTab,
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
