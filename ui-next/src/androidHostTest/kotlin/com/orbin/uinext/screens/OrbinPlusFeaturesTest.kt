package com.orbin.uinext.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.ThreadTabChip
import com.orbin.uinext.components.ThreadTabsBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrbinPlusFeaturesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun threadTabsBarSelectsAndClosesTabs() {
        var selected: String? = null
        var closed: String? = null
        compose.setContent {
            NextTheme {
                ThreadTabsBar(
                    tabs =
                        listOf(
                            ThreadTabChip("a", "/g/ #100", unreadCount = 2),
                            ThreadTabChip("b", "/v/ #200"),
                        ),
                    activeId = "a",
                    onSelect = { selected = it },
                    onClose = { closed = it },
                )
            }
        }
        compose.onNodeWithText("/g/ #100").assertIsDisplayed()
        compose.onNodeWithText("/v/ #200").performClick()
        compose.runOnIdle { assertEquals("b", selected) }
        compose.onNodeWithContentDescription("Close /v/ #200", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals("b", closed) }
    }

    @Test
    fun threadScreenDisplaysHighlightedPostAndReplyChainStepping() {
        val op =
            Post(
                number = "1",
                author = "OP",
                time = "1m",
                body = "Opening post",
                replies = 2,
                descendantIds = setOf("2", "3"),
            )
        val highlighted =
            Post(
                number = "2",
                author = "Anon",
                time = "1m",
                body = "Highlighted reply",
                highlightedReason = "Highlighted · keyword",
                depth = 1,
            )
        val third =
            Post(
                number = "3",
                author = "Anon",
                time = "1m",
                body = "Second reply",
                depth = 1,
            )
        compose.setContent {
            NextTheme {
                ThreadScreen(
                    subject = "Topic",
                    board = "g",
                    posts = listOf(op, highlighted, third),
                    allPosts = listOf(op, highlighted, third),
                )
            }
        }
        compose.onNodeWithText("Highlighted · keyword").assertIsDisplayed()
        compose.onNodeWithText("Highlighted reply").assertIsDisplayed()
        compose
            .onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and
                    androidx.compose.ui.test
                        .hasText("2 replies"),
            ).performClick()
        compose.onNodeWithText("Prev").assertIsDisplayed()
        compose.onNodeWithText("Next").assertIsDisplayed()
        compose.onNodeWithText("1 / 2").assertIsDisplayed()
    }

    @Test
    fun settingsFilterEditorCommitsHighlightAction() {
        var committed = emptyList<SettingFilterRule>()
        compose.setContent {
            NextTheme {
                var rules by remember { mutableStateOf(emptyList<SettingFilterRule>()) }
                SettingsFilterEditor(
                    item = SettingItem("postFilterRules", "Hidden posts", "0", filterRules = rules),
                    onCommit = { _, updated ->
                        rules = updated
                        committed = updated
                    },
                )
            }
        }
        compose.onNodeWithText("Highlight").performClick()
        compose.onNodeWithContentDescription("Filter pattern").performTextInput("pinned")
        compose.onNodeWithText("Add filter").performClick()
        compose.runOnIdle {
            assertEquals(listOf(SettingFilterRule(pattern = "pinned", action = "HIGHLIGHT")), committed)
        }
    }
}
