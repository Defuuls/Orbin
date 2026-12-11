package com.orbin.ios

import com.orbin.presentation.nav.Shortcut
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.ui.keyboard.ShortcutCommandHost
import com.orbin.ui.keyboard.shortcutCommandHost
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIViewController

/**
 * Swift-facing shortcut kinds. The shared [Shortcut] enum stays inside this module.
 */
enum class IosShortcut {
    Next,
    Previous,
    Refresh,
    Search,
    Escape,
    Up,
    Down,
}

/** Titles the Command overlay shows. Filled from the screen's string resources. */
data class IosShortcutTitles(
    val next: String,
    val previous: String,
    val refresh: String,
    val search: String,
    val back: String,
    val up: String,
    val down: String,
)

/**
 * The commands one screen can run. Swift checks [accepts] before [perform].
 * The presentation slot stays private to this class.
 */
class IosShortcutCommands(
    private val slot: ShortcutSlot,
) {
    fun titles(): IosShortcutTitles? {
        val titles = slot.titles ?: return null
        return IosShortcutTitles(
            next = titles.next,
            previous = titles.previous,
            refresh = titles.refresh,
            search = titles.search,
            back = titles.back,
            up = titles.up,
            down = titles.down,
        )
    }

    fun accepts(kind: IosShortcut): Boolean = slot.accepts(kind.toShortcut())

    /** UIKit key-down. The matching Compose key-up is the same press. */
    fun perform(kind: IosShortcut) {
        val now = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
        slot.dispatch(kind.toShortcut(), now, release = false)
    }
}

/** Swift implements this. It is the only host type the Xcode build needs. */
interface IosShortcutCommandHost {
    fun wrap(
        content: UIViewController,
        commands: IosShortcutCommands,
    ): UIViewController
}

/** Installed once, before any shared screen is created. */
fun installIosShortcutCommandHost(host: IosShortcutCommandHost) {
    shortcutCommandHost =
        object : ShortcutCommandHost {
            override fun wrap(
                content: UIViewController,
                slot: ShortcutSlot,
            ): UIViewController = host.wrap(content, IosShortcutCommands(slot))
        }
}

private fun IosShortcut.toShortcut(): Shortcut =
    when (this) {
        IosShortcut.Next -> Shortcut.Next
        IosShortcut.Previous -> Shortcut.Previous
        IosShortcut.Refresh -> Shortcut.Refresh
        IosShortcut.Search -> Shortcut.FocusSearch
        IosShortcut.Escape -> Shortcut.Escape
        IosShortcut.Up -> Shortcut.Up
        IosShortcut.Down -> Shortcut.Down
    }
