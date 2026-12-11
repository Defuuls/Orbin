package com.orbin.ui.keyboard

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import com.orbin.presentation.nav.Shortcut
import com.orbin.presentation.nav.ShortcutHandler
import com.orbin.presentation.nav.ShortcutSlot
import com.orbin.presentation.nav.ShortcutTitles
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.shortcut_close
import com.orbin.ui.resources.shortcut_down
import com.orbin.ui.resources.shortcut_next
import com.orbin.ui.resources.shortcut_previous
import com.orbin.ui.resources.shortcut_refresh
import com.orbin.ui.resources.shortcut_search
import com.orbin.ui.resources.shortcut_up
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** Set by an iOS host so the Command overlay and the Compose key path share one handler. */
val LocalShortcutSlot = staticCompositionLocalOf<ShortcutSlot?> { null }

/**
 * Whether the last input was a key. The focus ring reads this. A key sets it, a touch clears it.
 * [KeyboardShortcuts] provides one per screen.
 */
@Stable
class KeyboardMode {
    var keyboard by mutableStateOf(false)
        private set

    fun key() {
        keyboard = true
    }

    fun touch() {
        keyboard = false
    }
}

val LocalKeyboardMode = staticCompositionLocalOf { KeyboardMode() }

/** Up and Down inside the rail or the labeled sidebar. Null on a phone, where those keys stay free. */
fun interface SideKeys {
    fun move(forward: Boolean)
}

val LocalSideKeys = staticCompositionLocalOf<SideKeys?> { null }

object ShortcutTags {
    const val ROOT = "keyboard-shortcuts"
}

/**
 * Tracks text-field focus for the shortcut layer. One instance per [KeyboardShortcuts] so a
 * field on one screen cannot mute another.
 */
@Stable
class TextEntryState {
    private val editors = mutableSetOf<Any>()
    var active by mutableStateOf(false)
        private set

    fun set(
        editor: Any,
        focused: Boolean,
    ) {
        if (focused) editors += editor else editors -= editor
        active = editors.isNotEmpty()
    }
}

val LocalTextEntry = staticCompositionLocalOf { TextEntryState() }

/** Marks a text field so shortcuts stay quiet while it has focus. */
fun Modifier.trackTextEntry(): Modifier =
    composed {
        val state = LocalTextEntry.current
        val editor = remember { Any() }
        DisposableEffect(state, editor) {
            onDispose { state.set(editor, false) }
        }
        onFocusChanged { state.set(editor, it.hasFocus || it.isFocused) }
    }

/** Focus handle for Command or Ctrl+L. [focus] does nothing until the field is in the tree. */
@Stable
class SearchFocus {
    val requester = FocusRequester()
    var ready by mutableStateOf(false)

    fun focus() {
        if (ready) requester.requestFocus()
    }
}

fun Modifier.bindSearchFocus(handle: SearchFocus): Modifier =
    composed {
        DisposableEffect(handle) {
            onDispose { handle.ready = false }
        }
        focusRequester(handle.requester)
            .onPlaced { handle.ready = true }
            .trackTextEntry()
    }

/**
 * Installs the shortcut keys for one screen and gives its text fields a private [TextEntryState].
 * The host's modifier is applied to the box, which fills the space the screen already had.
 */
@Composable
fun KeyboardShortcuts(
    onShortcut: (Shortcut) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val entry = remember { TextEntryState() }
    val mode = remember { KeyboardMode() }
    val slot = LocalShortcutSlot.current
    val current = rememberUpdatedState(onShortcut)
    val side = rememberUpdatedState(LocalSideKeys.current)
    val titles =
        ShortcutTitles(
            next = stringResource(Res.string.shortcut_next),
            previous = stringResource(Res.string.shortcut_previous),
            refresh = stringResource(Res.string.shortcut_refresh),
            search = stringResource(Res.string.shortcut_search),
            back = stringResource(Res.string.shortcut_close),
            up = stringResource(Res.string.shortcut_up),
            down = stringResource(Res.string.shortcut_down),
        )
    SideEffect {
        slot?.titles = titles
        slot?.textEntry = entry.active
        slot?.handler =
            ShortcutHandler { shortcut ->
                if (shortcut == Shortcut.Up || shortcut == Shortcut.Down) {
                    side.value?.move(shortcut == Shortcut.Down)
                } else {
                    current.value(shortcut)
                }
            }
    }
    val focus = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    var escapeWhileTyping by remember { mutableStateOf(false) }
    LaunchedEffect(placed) {
        if (placed) focus.requestFocus()
    }
    CompositionLocalProvider(LocalTextEntry provides entry, LocalKeyboardMode provides mode) {
        Box(
            modifier
                .fillMaxSize()
                .testTag(ShortcutTags.ROOT)
                .focusRequester(focus)
                .onPlaced { placed = true }
                .pointerInput(mode) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        mode.touch()
                    }
                }.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) mode.key()
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && entry.active) {
                        escapeWhileTyping = true
                    }
                    val shortcut = event.toShortcut(entry.active) ?: return@onPreviewKeyEvent false
                    // Escape is handled on the way back up, so a sheet can close itself first.
                    if (shortcut == Shortcut.Escape) return@onPreviewKeyEvent false
                    // Up and Down move the sidebar. On a phone they stay with the focused control.
                    if (shortcut == Shortcut.Up || shortcut == Shortcut.Down) {
                        return@onPreviewKeyEvent moveSide(shortcut, side.value)
                    }
                    deliver(slot, current.value, shortcut)
                    true
                }.onKeyEvent { event ->
                    // Key up, after a sheet has had its chance to close on the same key.
                    if (event.type != KeyEventType.KeyUp || entry.active) return@onKeyEvent false
                    if (event.key != Key.Escape || event.isAltPressed || event.isShiftPressed) return@onKeyEvent false
                    if (event.isCtrlPressed || event.isMetaPressed || escapeWhileTyping) {
                        escapeWhileTyping = false
                        return@onKeyEvent false
                    }
                    deliver(slot, current.value, Shortcut.Escape, release = true)
                    true
                }.focusable(),
        ) {
            content()
        }
    }
}

private fun deliver(
    slot: ShortcutSlot?,
    onShortcut: (Shortcut) -> Unit,
    shortcut: Shortcut,
    release: Boolean = false,
) {
    if (slot != null) {
        if (!slot.accepts(shortcut)) return
        slot.dispatch(shortcut, Clock.System.now().toEpochMilliseconds(), release)
    } else {
        onShortcut(shortcut)
    }
}

internal fun KeyEvent.toShortcut(textField: Boolean): Shortcut? {
    if (type != KeyEventType.KeyDown || textField) return null
    if (isAltPressed || isShiftPressed) return null
    val command = isMetaPressed || isCtrlPressed
    return when (key) {
        Key.J -> if (command) null else Shortcut.Next
        Key.K -> if (command) null else Shortcut.Previous
        Key.R -> if (command) Shortcut.Refresh else null
        Key.L -> if (command) Shortcut.FocusSearch else null
        Key.Escape -> if (command) null else Shortcut.Escape
        Key.DirectionUp -> if (command) null else Shortcut.Up
        Key.DirectionDown -> if (command) null else Shortcut.Down
        else -> null
    }
}

private fun moveSide(
    shortcut: Shortcut,
    side: SideKeys?,
): Boolean {
    if (shortcut != Shortcut.Up && shortcut != Shortcut.Down) return false
    val keys = side ?: return false
    keys.move(shortcut == Shortcut.Down)
    return true
}
