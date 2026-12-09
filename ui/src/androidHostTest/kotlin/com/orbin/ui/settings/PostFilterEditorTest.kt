@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.orbin.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.orbin.core.model.AppSettings
import com.orbin.core.model.PostFilterAction
import com.orbin.core.model.PostFilterKind
import com.orbin.core.model.PostFilterRule
import com.orbin.presentation.settings.PostFilterEditorDraft
import com.orbin.presentation.settings.PostFilterPatternState
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingRow
import com.orbin.presentation.settings.SettingValue
import com.orbin.presentation.settings.SettingsCopy
import com.orbin.presentation.settings.SettingsIntent
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSection
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.settings.assessPostFilterPattern
import com.orbin.presentation.settings.postFilterEditorPage
import com.orbin.presentation.settings.reducePostFilterDraft
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.keyboard.ShortcutTags
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.settings_filter_invalid
import com.orbin.ui.theme.OrbinTheme
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w600dp-h900dp-mdpi")
class PostFilterEditorTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theRejectionSitsUnderTheFieldAndThereIsNoToast() {
        lateinit var message: String
        composeRule.setContent {
            message = stringResource(Res.string.settings_filter_invalid)
            OrbinTheme {
                PostFilterEditorScreen(rejectedPage(), onIntent = {}, onBack = {})
            }
        }
        composeRule.onNodeWithTag(POST_FILTER_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithTag(postFilterRuleMessageTag(0)).assertIsDisplayed()
        composeRule.onAllNodesWithText(message).assertCountEquals(2)
        val field = composeRule.onNodeWithTag(POST_FILTER_FIELD).getUnclippedBoundsInRoot()
        val note = composeRule.onNodeWithTag(POST_FILTER_MESSAGE).getUnclippedBoundsInRoot()
        assertTrue(note.top.value >= field.bottom.value, "message top ${note.top} field bottom ${field.bottom}")
        assertTrue(note.top.value - field.bottom.value < 24f)
        val pattern = composeRule.onNodeWithTag(postFilterRuleTextTag(0)).getUnclippedBoundsInRoot()
        val stored = composeRule.onNodeWithTag(postFilterRuleMessageTag(0)).getUnclippedBoundsInRoot()
        assertTrue(stored.top.value >= pattern.bottom.value)
        composeRule.onAllNodes(isDialog()).assertCountEquals(0)
        composeRule.onAllNodes(isPopup()).assertCountEquals(0)
        // The message is the inline text above. A dialog or popup would be a toast.
    }

    @Test
    fun theInlineMessageClearsWhenTheFieldBecomesValid() {
        var draft by mutableStateOf(PostFilterEditorDraft(text = "(", regex = true))
        composeRule.setContent {
            OrbinTheme {
                PostFilterEditorScreen(
                    page = postFilterEditorPage(storedRules(), draft),
                    onIntent = { draft = reducePostFilterDraft(draft, it) },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag(POST_FILTER_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithTag(POST_FILTER_FIELD).performTextReplacement("garden")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(POST_FILTER_MESSAGE).assertDoesNotExist()
        composeRule.onNodeWithTag(postFilterRuleMessageTag(0)).assertIsDisplayed()
        assertEquals("garden", draft.text)
        assertIs<PostFilterPatternState.Accepted>(assessPostFilterPattern(draft.text, draft.regex))
    }

    @Test
    fun escapeAndBackLeaveAndAFocusedFieldKeepsEscape() {
        var backs = 0
        composeRule.setContent {
            OrbinTheme {
                PostFilterEditorScreen(
                    page = postFilterEditorPage(emptyList(), PostFilterEditorDraft()),
                    onIntent = {},
                    onBack = { backs += 1 },
                )
            }
        }
        val root = composeRule.onNodeWithTag(ShortcutTags.ROOT)
        root.performKeyInput {
            press(Key.J)
            press(Key.K)
        }
        assertEquals(0, backs)
        root.performKeyInput { press(Key.Escape) }
        assertEquals(1, backs)
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(2, backs)
        composeRule.onNodeWithTag(POST_FILTER_FIELD).performClick()
        root.performKeyInput { press(Key.Escape) }
        assertEquals(2, backs)
    }

    @Test
    fun settingsShowsTheEditorWhenItIsOpen() {
        var closed = 0
        val page =
            SettingsPage(
                snapshot = SettingsSnapshot(AppSettings(), SettingPlatform.ANDROID),
                rows = emptyList(),
                postFilterEditor = rejectedPage(),
            )
        composeRule.setContent {
            OrbinTheme {
                SettingsScreen(
                    state = ScreenState.Content(page),
                    onIntent = { if (it == SettingsIntent.ClosePostFilters) closed += 1 },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag(POST_FILTER_SCREEN).assertIsDisplayed()
        composeRule.onNodeWithTag(POST_FILTER_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithTag(SETTINGS_SCREEN).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun theSelectedChoiceIsARadioButton() {
        composeRule.setContent {
            OrbinTheme {
                PostFilterEditorScreen(rejectedPage(), onIntent = {}, onBack = {})
            }
        }
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        composeRule.onNodeWithText("Text").assertIsSelected().assert(radio)
        composeRule.onNodeWithText("Hide").assertIsSelected().assert(radio)
        composeRule.onNodeWithText("Name").assertIsNotSelected()
        composeRule.onNodeWithText("Highlight").assertIsNotSelected()
    }

    @Test
    fun postFiltersOpensOnTapAndEnter() {
        var opens = 0
        composeRule.setContent {
            OrbinTheme {
                SettingsRows(
                    row =
                        SettingRow(
                            id = "postFilterRules",
                            section = SettingsSection.READING,
                            label = SettingsCopy.FILTER_RULES,
                            value = SettingValue.Action(""),
                        ),
                    label = "Post filters",
                    hint = null,
                    onIntent = { if (it == SettingsIntent.OpenPostFilters) opens += 1 },
                    themeName = "",
                    importText = "",
                )
            }
        }
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeRule.onNodeWithText("Post filters").performClick()
        assertEquals(1, opens)
        composeRule.onNodeWithTag(POST_FILTER_OPEN).requestFocus().performKeyInput { press(Key.Enter) }
        assertEquals(2, opens)
    }
}

private fun storedRules(): List<PostFilterRule> =
    listOf(
        PostFilterRule(PostFilterKind.TEXT, "(", regex = true),
        PostFilterRule(PostFilterKind.NAME, "garden", action = PostFilterAction.HIGHLIGHT),
    )

private fun rejectedPage() =
    postFilterEditorPage(
        storedRules(),
        PostFilterEditorDraft(text = "(", regex = true),
    )

private fun KeyScope.press(key: Key) {
    keyDown(key)
    keyUp(key)
}

private typealias KeyScope = androidx.compose.ui.test.KeyInjectionScope
