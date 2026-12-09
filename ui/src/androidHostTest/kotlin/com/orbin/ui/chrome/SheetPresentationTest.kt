package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.orbin.core.model.AppSettings
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.settings.SettingsScreen
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet fills a two-pane window and hugs its rows on a phone window. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w700dp-h640dp-mdpi")
class SheetPresentationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sevenHundredFillsTheWindow() = assertHostedSheet(fills = true)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun sixHundredHugsItsRows() = assertHostedSheet(fills = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun eightFortyFillsTheWindow() = assertHostedSheet(fills = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun tenTwentyFourFillsTheWindow() = assertHostedSheet(fills = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h599dp-mdpi")
    fun aShortWindowHugsItsRows() = assertHostedSheet(fills = false)

    @Test
    fun settingsChoiceFillsTheWindow() = assertChoice(fills = true)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun settingsChoiceStaysThePhoneDialog() = assertChoice(fills = false)

    @Test
    fun fullSizeHidesTheHandleAndStillDismisses() {
        var dismissed = 0
        val dispatcher = NavigationEventDispatcher()
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher = dispatcher
            }
        composeRule.setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                OrbinTheme {
                    Box(Modifier.fillMaxSize()) {
                        OrbinSheet(onDismiss = { dismissed += 1 }, modifier = Modifier.fillMaxSize()) {
                            OrbinSheetRow(label = "System", selected = true, onClick = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ChromeTags.SHEET_HANDLE).assertDoesNotExist()
        val row = composeRule.onNodeWithTag(ChromeTags.sheetRow("System")).getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SHEET_CONTENT_MAX.toFloat(), (row.right - row.left).value, 1f)
        assertEquals((root.left + root.right).value / 2f, (row.left + row.right).value / 2f, 1f)
        composeRule.onNodeWithTag(ChromeTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
        composeRule.onNodeWithTag(ChromeTags.SHEET).performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        composeRule.waitForIdle()
        assertEquals(2, dismissed)
        val input = DirectNavigationEventInput()
        composeRule.runOnUiThread {
            dispatcher.addInput(input)
            input.backCompleted()
        }
        composeRule.waitForIdle()
        assertEquals(3, dismissed)
        composeRule.runOnUiThread { dispatcher.removeInput(input) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun phoneSheetKeepsTheHandle() {
        composeRule.setContent {
            OrbinTheme {
                Box(Modifier.fillMaxSize()) {
                    OrbinSheet(onDismiss = {}, modifier = Modifier.align(Alignment.BottomCenter)) {
                        OrbinSheetRow(label = "System", selected = true, onClick = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ChromeTags.SHEET_HANDLE).assertExists()
    }

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun aSheetOpenedInsideAPaneCoversTheWindow() {
        composeRule.setContent {
            OrbinTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .width(280.dp)
                            .height(320.dp)
                            .align(Alignment.TopStart),
                    ) {
                        OrbinSheet(onDismiss = {}, modifier = Modifier.fillMaxSize()) {
                            OrbinSheetRow(label = "System", selected = true, onClick = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val sheet = composeRule.onNodeWithTag(ChromeTags.SHEET).fetchSemanticsNode().boundsInWindow
        val window =
            composeRule
                .onAllNodes(isRoot())
                .fetchSemanticsNodes()
                .maxBy { it.boundsInWindow.height }
                .boundsInWindow
        assertEquals(window.width, sheet.width, 1f)
        assertEquals(window.height, sheet.height, 1f)
        val row = composeRule.onNodeWithTag(ChromeTags.sheetRow("System")).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SHEET_CONTENT_MAX.toFloat(), (row.right - row.left).value, 1f)
    }

    private fun assertHostedSheet(fills: Boolean) {
        composeRule.setContent {
            OrbinTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.fillMaxSize().background(
                            androidx.compose.ui.graphics.Color.Black
                                .copy(alpha = 0.4f),
                        ),
                    )
                    OrbinSheet(onDismiss = {}, modifier = Modifier.align(Alignment.BottomCenter)) {
                        OrbinSheetRow(label = "Dark", selected = true, onClick = {})
                        OrbinSheetRow(label = "Light", selected = false, onClick = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val sheet = composeRule.onNodeWithTag(ChromeTags.SHEET).getUnclippedBoundsInRoot()
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        assertClose(root.right - root.left, sheet.right - sheet.left)
        if (fills) {
            assertClose(root.bottom - root.top, sheet.bottom - sheet.top)
        } else {
            assertTrue(sheet.bottom - sheet.top < root.bottom - root.top)
            assertEquals(root.bottom.value, sheet.bottom.value, 1f)
        }
    }

    private fun assertChoice(fills: Boolean) {
        composeRule.setContent {
            OrbinTheme {
                SettingsScreen(state = ScreenState.Content(choicePage()), onIntent = {})
            }
        }
        composeRule.waitForIdle()
        val sheet = composeRule.onNodeWithTag(ChromeTags.SHEET).fetchSemanticsNode().boundsInWindow
        val window =
            composeRule
                .onAllNodes(isRoot())
                .fetchSemanticsNodes()
                .maxBy { it.boundsInWindow.height }
                .boundsInWindow
        if (fills) {
            assertEquals(window.width, sheet.width, 1f)
            assertEquals(window.height, sheet.height, 1f)
        } else {
            assertTrue(sheet.height < window.height - 1f)
        }
    }
}

private fun assertClose(
    expected: Dp,
    actual: Dp,
) {
    assertEquals(expected.value, actual.value, 1f)
}

private fun choicePage(): SettingsPage {
    val snapshot = SettingsSnapshot(settings = AppSettings(), device = SettingPlatform.ANDROID, layoutName = "Cards")
    return SettingsPage(
        snapshot = snapshot,
        rows = SettingsCatalog.rows(snapshot),
        openChoiceId = "themeMode",
    )
}
