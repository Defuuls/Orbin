package com.orbin.ui.keyboard

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.orbin.presentation.nav.Shortcut
import com.orbin.presentation.nav.ShortcutSink
import com.orbin.ui.theme.OrbinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeyboardShortcutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun jMovesToTheNextItem() = expect(Shortcut.Next) { press(Key.J) }

    @Test fun kMovesToThePreviousItem() = expect(Shortcut.Previous) { press(Key.K) }

    @Test fun ctrlRRefreshes() = expect(Shortcut.Refresh) { chord(Key.CtrlLeft, Key.R) }

    @Test fun metaRRefreshes() = expect(Shortcut.Refresh) { chord(Key.MetaLeft, Key.R) }

    @Test fun ctrlLFocusesSearch() = expect(Shortcut.FocusSearch) { chord(Key.CtrlLeft, Key.L) }

    @Test fun metaLFocusesSearch() = expect(Shortcut.FocusSearch) { chord(Key.MetaLeft, Key.L) }

    @Test fun escapeGoesBack() = expect(Shortcut.Escape) { press(Key.Escape) }

    @Test
    fun shortcutsAreIgnoredWhileATextFieldIsFocused() {
        val seen = mutableListOf<Shortcut>()
        show(field = true) { seen += it }
        composeRule.onNodeWithTag(FIELD).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput {
            press(Key.J)
            press(Key.K)
            chord(Key.CtrlLeft, Key.R)
            chord(Key.MetaLeft, Key.L)
            press(Key.Escape)
        }
        assertTrue(seen.isEmpty(), "shortcuts while typing: $seen")
    }

    @Test
    fun escapeClosesTheDetailPaneBeforeItGoesBack() {
        val log = mutableListOf<String>()
        var open by mutableStateOf(true)
        composeRule.setContent {
            OrbinTheme {
                KeyboardShortcuts(
                    onShortcut = { shortcut ->
                        ShortcutSink(
                            detailOpen = open,
                            onCloseDetail = {
                                log += "close"
                                open = false
                            },
                            onBack = { log += "back" },
                        ).perform(shortcut)
                    },
                ) {
                    BasicText("list")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.Escape) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.Escape) }
        composeRule.waitForIdle()
        assertEquals(listOf("close", "back"), log)
    }

    @Test
    fun shiftJDoesNotMove() {
        val seen = mutableListOf<Shortcut>()
        show(field = false) { seen += it }
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput {
            keyDown(Key.ShiftLeft)
            keyDown(Key.J)
            keyUp(Key.J)
            keyUp(Key.ShiftLeft)
        }
        assertTrue(seen.isEmpty(), "shift+j: $seen")
    }

    @Test
    fun ctrlJDoesNotMove() {
        val seen = mutableListOf<Shortcut>()
        show(field = false) { seen += it }
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { chord(Key.CtrlLeft, Key.J) }
        assertTrue(seen.isEmpty(), "ctrl+j: $seen")
    }

    @Test
    fun aKeyShowsTheRingAndATapHidesIt() {
        composeRule.setContent {
            OrbinTheme {
                KeyboardShortcuts(onShortcut = {}) {
                    Box(
                        Modifier
                            .testTag(ROW)
                            .size(80.dp)
                            .keyboardFocusRing(selected = true),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(Key.MoveEnd) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ROW).assert(ring(true))
        composeRule.onNodeWithTag(ROW).performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ROW).assert(ring(false))
    }

    @Test
    fun theSampleDrawsTheRingOnlyOnTheSelectedRow() {
        composeRule.setContent {
            OrbinTheme {
                KeyboardFocusSample(listOf("First", "Second", "Third"))
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(KeyboardSampleTags.ROW + 1).assert(ring(true))
        composeRule.onNodeWithTag(KeyboardSampleTags.ROW + 0).assert(ring(false))
        composeRule.onNodeWithTag(KeyboardSampleTags.ROW + 2).assert(ring(false))
    }

    @Test
    fun theRingIsAbsentAfterTouchAndPresentAfterKeyboardFocus() {
        composeRule.setContent {
            OrbinTheme {
                Box(
                    Modifier
                        .testTag(ROW)
                        .size(80.dp)
                        .keyboardFocusRing(selected = true)
                        .focusable(),
                )
            }
        }
        composeRule.onNodeWithTag(ROW).performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ROW).assert(ring(false))
        composeRule.onNodeWithTag(ROW).requestFocus()
        composeRule.onNodeWithTag(ROW).performKeyInput { press(Key.MoveEnd) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ROW).assert(ring(true))
    }

    private fun expect(
        shortcut: Shortcut,
        keys: KeyInjection.() -> Unit,
    ) {
        val seen = mutableListOf<Shortcut>()
        show(field = false) { seen += it }
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { keys() }
        assertEquals(listOf(shortcut), seen)
    }

    private fun show(
        field: Boolean,
        onShortcut: (Shortcut) -> Unit,
    ) {
        composeRule.setContent {
            OrbinTheme {
                KeyboardShortcuts(onShortcut = onShortcut) {
                    if (field) {
                        BasicTextField(
                            state = rememberTextFieldState(),
                            modifier = Modifier.testTag(FIELD).trackTextEntry(),
                        )
                    } else {
                        BasicText("list")
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }
}

private const val FIELD = "shortcut-field"
private const val ROW = "shortcut-row"

private fun ring(on: Boolean) = SemanticsMatcher.expectValue(KeyboardRingKey, on)

@OptIn(ExperimentalTestApi::class)
private fun KeyInjection.press(key: Key) {
    keyDown(key)
    keyUp(key)
}

@OptIn(ExperimentalTestApi::class)
private fun KeyInjection.chord(
    modifier: Key,
    key: Key,
) {
    keyDown(modifier)
    keyDown(key)
    keyUp(key)
    keyUp(modifier)
}

private typealias KeyInjection =
    androidx.compose.ui.test.KeyInjectionScope
