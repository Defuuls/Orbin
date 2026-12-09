package com.orbin.presentation.nav

/**
 * Hardware-keyboard actions shared by the new screens.
 *
 * `j` and `k` move the selection. Feed and Thread scroll that row into view. [openBeside] is
 * kept for a future two-pane host: no screen passes [split], so a move does not open another
 * pane. Escape closes an open detail first, then goes back. Command or Ctrl+R refreshes.
 * Command or Ctrl+L focuses the search field.
 *
 * Catalog calls [dispatchShortcut] from its own screen. This file does not touch that screen.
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
 * [detailOpen] is the detail pane, not a text field. [split] is reserved for a future two-pane
 * host. Every screen leaves it false, so [ShortcutStep.Move.openBeside] stays false.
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
 * [back] is Escape: close an open pane, or go back.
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
 * overlay and the Compose key event can both see one key. Escape is special: UIKit reports it
 * on the way down and Compose reports it on the way up, so the key-up of a press the overlay
 * already ran is the same press and does not run again.
 */
class ShortcutSlot {
    var titles: ShortcutTitles? = null
    var handler: (Shortcut) -> Unit = {}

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
        // A different key means the outstanding Escape up was missed. Drop the flag so it
        // cannot swallow the next Escape.
        if (shortcut != Shortcut.Escape) escapeDown = false
        if (pairedEscapeRelease(shortcut, release, now)) {
            escapeDown = false
            return
        }
        if (shortcut == last && now - lastAt < DUPLICATE_WINDOW_MS) return
        escapeDown = shortcut == Shortcut.Escape && !release
        last = shortcut
        lastAt = now
        handler(shortcut)
    }

    /** The key-up of a press whose key-down already ran, within [ESCAPE_PAIR_MS]. */
    private fun pairedEscapeRelease(
        shortcut: Shortcut,
        release: Boolean,
        now: Long,
    ): Boolean {
        if (shortcut != Shortcut.Escape || !release || !escapeDown) return false
        return now - lastAt < ESCAPE_PAIR_MS
    }

    private companion object {
        const val DUPLICATE_WINDOW_MS = 40L

        /** A later Escape than this is a new press, even if the earlier key-up never arrived. */
        const val ESCAPE_PAIR_MS = 1_000L
    }
}
