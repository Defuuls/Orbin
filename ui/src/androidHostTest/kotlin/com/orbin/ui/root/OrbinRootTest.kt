package com.orbin.ui.root

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabs
import com.orbin.presentation.nav.TabFlags
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The root draws the selected tab only, loads tabs lazily and shares one host for existing screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h800dp-mdpi")
class OrbinRootTest {
    @get:Rule
    val composeRule = createComposeRule()

    /** Library and Settings are redesigned; Home and Boards still show existing screens. */
    private val flags = TabFlags(feed = false, boards = false, library = true, settings = true)
    private val created = mutableListOf<String>()
    private val disposed = mutableListOf<String>()
    private val existingShown = mutableListOf<RootTab>()

    private fun show(tabs: RootTabs) {
        composeRule.setContent {
            val state by tabs.state.collectAsState()
            OrbinTheme(preference = AppearancePreference.Dark) {
                OrbinRoot(
                    state = state,
                    onSelect = tabs::select,
                    existing = { tab ->
                        Tracked("existing")
                        existingShown += tab
                        BasicText("existing ${tab.name}")
                    },
                    redesigned = { tab ->
                        Tracked("redesigned ${tab.name}")
                        BasicText("redesigned ${tab.name}")
                    },
                    flags = flags,
                    insets = WindowInsets(0.dp),
                )
            }
        }
        composeRule.waitForIdle()
    }

    @androidx.compose.runtime.Composable
    private fun Tracked(name: String) {
        DisposableEffect(Unit) {
            created += name
            onDispose { disposed += name }
        }
    }

    @Test
    fun onlyTheSelectedTabLoadsAtFirst() {
        show(RootTabs(SavedStateHandle(), flags = flags))

        assertEquals(listOf("existing"), created)
        composeRule.onNodeWithText("existing Home").assertIsDisplayed()
        composeRule.onNodeWithTag(ChromeTags.navItem("Home")).assertIsSelected()
    }

    @Test
    fun existingTabsShareOneHostThatIsToldWhichTabToShow() {
        show(RootTabs(SavedStateHandle(), flags = flags))

        composeRule.onNodeWithText("Boards").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("existing"), created)
        assertEquals(RootTab.Boards, existingShown.last())
        composeRule.onNodeWithText("existing Boards").assertIsDisplayed()
    }

    @Test
    fun aRedesignedTabLoadsWhenFirstOpenedAndTheExistingHostStaysLoadedButHidden() {
        show(RootTabs(SavedStateHandle(), flags = flags))

        composeRule.onNodeWithText("Library").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("existing", "redesigned Library"), created)
        assertEquals(emptyList(), disposed)
        composeRule.onNodeWithText("redesigned Library").assertIsDisplayed()
        composeRule.onNodeWithText("existing Home").assertIsNotDisplayed()
        assertEquals(RootTab.Home, existingShown.last())
    }

    @Test
    fun goingBackToAVisitedTabReusesItsScreen() {
        show(RootTabs(SavedStateHandle(), flags = flags))

        listOf("Library", "Home", "Settings", "Library").forEach {
            composeRule.onNodeWithText(it).performClick()
            composeRule.waitForIdle()
        }

        assertEquals(listOf("existing", "redesigned Library", "redesigned Settings"), created)
        assertEquals(emptyList(), disposed)
        composeRule.onNodeWithText("redesigned Library").assertIsDisplayed()
        composeRule.onNodeWithText("redesigned Settings").assertIsNotDisplayed()
    }

    @Test
    fun aMemoryWarningReleasesHiddenTabs() {
        val tabs = RootTabs(SavedStateHandle(), flags = flags)
        show(tabs)
        listOf("Library", "Settings").forEach {
            composeRule.onNodeWithText(it).performClick()
            composeRule.waitForIdle()
        }

        tabs.onMemoryWarning()
        composeRule.waitForIdle()

        assertEquals(listOf("existing", "redesigned Library"), disposed.sorted())
        composeRule.onNodeWithText("redesigned Settings").assertIsDisplayed()
    }
}
