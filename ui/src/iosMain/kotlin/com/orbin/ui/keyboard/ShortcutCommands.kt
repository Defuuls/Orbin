package com.orbin.ui.keyboard

import com.orbin.presentation.nav.ShortcutSlot
import platform.UIKit.UIViewController

/**
 * The iOS app installs this so holding Command lists the shortcuts.
 * Kotlin cannot override `keyCommands` on [UIViewController], so the host is a small Swift
 * controller. When it is absent, the Compose key path still handles the shortcuts.
 */
interface ShortcutCommandHost {
    fun wrap(
        content: UIViewController,
        slot: ShortcutSlot,
    ): UIViewController
}

var shortcutCommandHost: ShortcutCommandHost? = null

fun UIViewController.withShortcutCommands(slot: ShortcutSlot): UIViewController =
    shortcutCommandHost?.wrap(this, slot) ?: this
