package com.orbin.presentation.nav

/**
 * Hardware-keyboard actions shared by the new screens.
 *
 * `j` and `k` move the selection. Feed, Thread, and the catalog scroll that row into view.
 * [openBeside] is [split]: the catalog passes it on a two-pane window, so the move opens the
 * row in the other pane. Feed and Thread leave [split] false. Escape closes an open detail
 * first, then goes back. Command or Ctrl+R refreshes. Command or Ctrl+L focuses the search
 * field. Up and Down move inside the sidebar or the rail. They do not move the Feed, Thread,
 * or catalog selection.
 *
 * The catalog calls [dispatchShortcut] from its own screen and passes the window's split.
 */
enum class Shortcut {
    Next,
    Previous,
    Refresh,
    FocusSearch,
    Escape,
    Up,
    Down,
}

/** What [dispatchShortcut] asks the screen's ViewModel to do. */
sealed interface ShortcutStep {
    data class Move(
        val forward: Boolean,
        val openBeside: Boolean,
    ) : ShortcutStep

    data object Refresh : ShortcutStep

    data object FocusSearch : ShortcutStep

    data object CloseDetail : ShortcutStep

    data object Back : ShortcutStep

    /** Up or Down in the sidebar. [forward] is Down. */
    data class Side(
        val forward: Boolean,
    ) : ShortcutStep
}

/**
 * [detailOpen] is the detail pane, not a text field. [split] is the two-pane window. The catalog
 * passes it, so [ShortcutStep.Move.openBeside] opens the focused row beside the list. Feed and
 * Thread leave it false.
 */
fun dispatchShortcut(
    shortcut: Shortcut,
    detailOpen: Boolean,
    split: Boolean,
): ShortcutStep =
    when (shortcut) {
        Shortcut.Next -> ShortcutStep.Move(forward = true, openBeside = split)
        Shortcut.Previous -> ShortcutStep.Move(forward = false, openBeside = split)
        Shortcut.Refresh -> ShortcutStep.Refresh
        Shortcut.FocusSearch -> ShortcutStep.FocusSearch
        Shortcut.Escape -> if (detailOpen) ShortcutStep.CloseDetail else ShortcutStep.Back
        Shortcut.Up -> ShortcutStep.Side(forward = false)
        Shortcut.Down -> ShortcutStep.Side(forward = true)
    }

/**
 * Turns a [Shortcut] into the callbacks a screen already has. Defaults do nothing, so a screen
 * only fills in the actions it owns. Selection stays in that screen's ViewModel.
 */
class ShortcutSink(
    private val detailOpen: Boolean = false,
    private val split: Boolean = false,
    private val onMove: (forward: Boolean, openBeside: Boolean) -> Unit = { _, _ -> },
    private val onRefresh: () -> Unit = {},
    private val onFocusSearch: () -> Unit = {},
    private val onCloseDetail: () -> Unit = {},
    private val onBack: () -> Unit = {},
    private val onSide: (forward: Boolean) -> Unit = {},
) {
    fun perform(shortcut: Shortcut) {
        when (val step = dispatchShortcut(shortcut, detailOpen, split)) {
            is ShortcutStep.Move -> onMove(step.forward, step.openBeside)
            ShortcutStep.Refresh -> onRefresh()
            ShortcutStep.FocusSearch -> onFocusSearch()
            ShortcutStep.CloseDetail -> onCloseDetail()
            ShortcutStep.Back -> onBack()
            is ShortcutStep.Side -> onSide(step.forward)
        }
    }
}

/**
 * Titles the iPad Command overlay shows. The screen fills these from string resources.
 * [back] is Escape: close an open pane, or go back.
 */
data class ShortcutTitles(
    val next: String,
    val previous: String,
    val refresh: String,
    val search: String,
    val back: String,
    val up: String,
    val down: String,
)

/**
 * What one shortcut asks the screen to do. A protocol, not a function type, so a class that
 * holds one can still be compiled for iOS.
 */
fun interface ShortcutHandler {
    fun onShortcut(shortcut: Shortcut)
}

/**
 * Bridge from the iPad key-command overlay to the same handler the Compose key path uses.
 * A second delivery of the same shortcut within a few milliseconds is dropped, because the
 * overlay and the Compose key event can both see one key. Escape is special: UIKit reports it
 * on the way down and Compose reports it on the way up. The key-down marks that press consumed,
 * and the key-up of the same press does not run again, however long the key was held. A new
 * key-down is a new press. A missed key-up does not swallow it.
 */
class ShortcutSlot {
    var titles: ShortcutTitles? = null
    var handler: ShortcutHandler = ShortcutHandler {}

    /** Set while a text field has focus. `j`, `k`, and Escape wait; refresh and search do not. */
    var textEntry: Boolean = false
    private var last: Shortcut? = null
    private var lastAt: Long = 0L
    private var escapeDown: Boolean = false

    /** False for `j`, `k`, and Escape while [textEntry] is set. Call this before [dispatch]. */
    fun accepts(shortcut: Shortcut): Boolean {
        if (!textEntry) return true
        return shortcut == Shortcut.Refresh || shortcut == Shortcut.FocusSearch
    }

    fun dispatch(
        shortcut: Shortcut,
        now: Long,
        release: Boolean = false,
    ) {
        if (!accepts(shortcut)) return
        if (isPairedEscapeRelease(shortcut, release)) {
            escapeDown = false
            return
        }
        if (shortcut == last && now - lastAt < DUPLICATE_WINDOW_MS) return
        // A new key-down consumes that press. Anything else leaves no Escape press open,
        // so a missed key-up cannot swallow the next one.
        escapeDown = shortcut == Shortcut.Escape && !release
        last = shortcut
        lastAt = now
        handler.onShortcut(shortcut)
    }

    /** The Compose key-up of the press whose UIKit key-down already ran. */
    private fun isPairedEscapeRelease(
        shortcut: Shortcut,
        release: Boolean,
    ): Boolean = shortcut == Shortcut.Escape && release && escapeDown

    private companion object {
        const val DUPLICATE_WINDOW_MS = 40L
    }
}
