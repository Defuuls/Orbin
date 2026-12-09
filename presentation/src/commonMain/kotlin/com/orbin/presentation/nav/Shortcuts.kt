package com.orbin.presentation.nav

/**
 * Hardware-keyboard actions shared by the new screens.
 *
 * `j` and `k` move the selection. A move scrolls that row into view in the screen, and, when
 * [split] is true, also opens it in the other pane. Escape closes the detail pane first, then
 * goes back. Command or Ctrl+R refreshes. Command or Ctrl+L focuses the search field.
 *
 * The catalog screen calls [dispatchShortcut] once its two-pane work has landed. This file does
 * not touch that screen.
 */
enum class Shortcut {
    Next,
    Previous,
    Refresh,
    FocusSearch,
    Escape,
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
}

/**
 * [detailOpen] is the detail pane, not a text field. [split] is a window that already shows two
 * panes, so moving the selection opens the row beside the list.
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
) {
    fun perform(shortcut: Shortcut) {
        when (val step = dispatchShortcut(shortcut, detailOpen, split)) {
            is ShortcutStep.Move -> onMove(step.forward, step.openBeside)
            ShortcutStep.Refresh -> onRefresh()
            ShortcutStep.FocusSearch -> onFocusSearch()
            ShortcutStep.CloseDetail -> onCloseDetail()
            ShortcutStep.Back -> onBack()
        }
    }
}

/**
 * Titles the iPad Command overlay shows. The screen fills these from string resources.
 * [back] is Escape, which closes the detail pane before it leaves the screen.
 */
data class ShortcutTitles(
    val next: String,
    val previous: String,
    val refresh: String,
    val search: String,
    val back: String,
)

/**
 * Bridge from the iPad key-command overlay to the same handler the Compose key path uses.
 * A second delivery of the same shortcut within a few milliseconds is dropped, because the
 * overlay and the Compose key event can both see one key.
 */
class ShortcutSlot {
    var titles: ShortcutTitles? = null
    var handler: (Shortcut) -> Unit = {}
    private var last: Shortcut? = null
    private var lastAt: Long = 0L

    fun dispatch(
        shortcut: Shortcut,
        now: Long,
    ) {
        if (shortcut == last && now - lastAt < DUPLICATE_WINDOW_MS) return
        last = shortcut
        lastAt = now
        handler(shortcut)
    }

    private companion object {
        const val DUPLICATE_WINDOW_MS = 40L
    }
}
