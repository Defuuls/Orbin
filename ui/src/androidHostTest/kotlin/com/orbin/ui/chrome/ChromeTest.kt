package com.orbin.ui.chrome

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-mdpi")
class ChromeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun iconButtonCarriesItsLabelAndA48Target() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinIconButton(icon = OrbinIcons.Back, label = "Back", onClick = {})
            }
        }
        composeRule
            .onNodeWithContentDescription("Back")
            .assertHeightIsEqualTo(OrbinMetrics.ICON_BUTTON.dp)
    }

    @Test
    fun tabHitTargetStays48AtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinTabs(
                    tabs = listOf(OrbinTabSpec("posts", "A very long board name that must stay on one line")),
                    selectedId = "posts",
                    onSelect = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        composeRule.onNodeWithTag(ChromeTags.tab("posts")).assertHeightIsEqualTo(OrbinMetrics.ICON_BUTTON.dp)
    }

    @Test
    fun navLabelsStayOnOneLineAtTheLargestFont() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                OrbinBottomNav(selected = OrbinTab.Home, onSelect = {})
            }
        }
        OrbinTab.entries.forEach { tab ->
            val bounds = composeRule.onNodeWithTag(ChromeTags.navLabel(tab.name)).getUnclippedBoundsInRoot()
            val height = bounds.bottom - bounds.top
            val oneLine = (OrbinMetrics.caption.line * LARGEST + 4).dp
            assertTrue(height < oneLine, "${tab.name} wrapped to $height")
        }
    }

    @Test
    fun sheetIsADialogAndEscapeOrBackDismissesIt() {
        var dismissed = 0
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinSheet(onDismiss = { dismissed += 1 }) {
                    OrbinSheetRow(label = "Dark", selected = true, onClick = {}, icon = OrbinIcons.Layout)
                }
            }
        }
        composeRule.onNodeWithTag(ChromeTags.SHEET_CLOSE).assertContentDescriptionEquals("Close")
        composeRule.onNodeWithTag(ChromeTags.SHEET).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.IsDialog))
        composeRule.onNodeWithTag(ChromeTags.SHEET).performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        composeRule.waitForIdle()
        assertTrue(dismissed >= 1)
        composeRule.onNodeWithTag(ChromeTags.SHEET).performKeyInput {
            keyDown(Key.Back)
            keyUp(Key.Back)
        }
        composeRule.waitForIdle()
        assertTrue(dismissed >= 2)
    }

    @Test
    fun topBarTitleEllipsizesOnOneLine() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGEST) {
                Column {
                    OrbinTopBar(
                        title = "A title long enough that it must ellipsize beside the icon buttons",
                        back = BarAction(OrbinIcons.Back, "Back") {},
                        actions =
                            listOf(
                                BarAction(OrbinIcons.Search, "Search") {},
                                BarAction(OrbinIcons.Refresh, "Refresh") {},
                            ),
                        overflow = listOf(BarAction(OrbinIcons.Sort, "Sort") {}),
                        insets = WindowInsets(top = OrbinMetrics.TOP_INSET_ANDROID.dp),
                    )
                }
            }
        }
        val title = composeRule.onNodeWithTag(ChromeTags.TITLE).getUnclippedBoundsInRoot()
        val titleHeight = title.bottom - title.top
        val oneLine = (OrbinMetrics.header.line * LARGEST + 8).dp
        assertTrue(titleHeight < oneLine, "title wrapped to $titleHeight")
        composeRule.onNodeWithContentDescription("Back").assertHeightIsEqualTo(OrbinMetrics.ICON_BUTTON.dp)
        composeRule.onNodeWithContentDescription("Search").assertExists()
        composeRule.onNodeWithContentDescription("Refresh").assertExists()
        composeRule.onNodeWithContentDescription("More").assertExists()
    }
}

private const val LARGEST = 2f
