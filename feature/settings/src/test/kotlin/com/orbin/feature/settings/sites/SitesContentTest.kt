package com.orbin.feature.settings.sites

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import com.orbin.core.model.ProviderId
import com.orbin.domain.sites.AddSiteResult
import com.orbin.domain.sites.SiteListEntry
import com.orbin.domain.sites.SiteListState
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SitesContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val added = mutableListOf<String>()
    private val picked = mutableListOf<EngineKind>()
    private val removed = mutableListOf<ProviderId>()
    private var cancelled = 0

    private fun show(state: SiteListState) {
        composeRule.setContent {
            SitesContent(
                state = state,
                onBack = {},
                onAdd = { added += it },
                onPick = { picked += it },
                onCancelChoice = { cancelled++ },
                onRemove = { removed += it },
                onInputChanged = {},
            )
        }
    }

    @Test
    fun typingAnAddressAndTappingAddAsksForThatAddress() {
        show(SiteListState())
        composeRule.onNodeWithText("Add").assertIsNotEnabled()
        composeRule.onNodeWithTag("site-address").performTextInput("example.org")
        composeRule.onNodeWithText("Add").assertIsEnabled().performClick()
        assertThat(added).containsExactly("example.org")
        composeRule.onNodeWithText("No sites added yet.").assertExists()
    }

    @Test
    fun whileASiteIsBeingLookedAtTheFormWaits() {
        show(SiteListState(adding = true))
        composeRule.onNodeWithText("Looking at the site…").assertExists()
        composeRule.onNodeWithText("Add").assertIsNotEnabled()
    }

    @Test
    fun theMessageAndTheEngineChoiceAreShown() {
        val address = (SiteAddress.parse("example.org") as SiteAddress.Parsed.Valid).address
        show(
            SiteListState(
                message = "This site is already built in.",
                choice = AddSiteResult.ChooseEngine(address, listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)),
            ),
        )
        composeRule.onNodeWithText("This site is already built in.").assertExists()
        composeRule.onNodeWithText("LynxChan").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertThat(picked).containsExactly(EngineKind.LYNXCHAN)
        assertThat(cancelled).isEqualTo(1)
    }

    @Test
    fun sitesCanBeRemovedAndRemovedSitesAddedAgain() {
        show(
            SiteListState(
                sites =
                    listOf(
                        SiteListEntry(ProviderId("site:a.org"), "a.org", EngineKind.VICHAN, readable = true),
                        SiteListEntry(ProviderId("site:b.org"), "b.org", EngineKind.WAKABA, readable = false),
                    ),
                removedHosts = listOf("old.org"),
            ),
        )
        composeRule.onNodeWithText("vichan").assertExists()
        composeRule.onNodeWithText("This version of Orbin can't read this site").assertExists()
        composeRule.onNodeWithContentDescription("Remove b.org").performClick()
        assertThat(removed).containsExactly(ProviderId("site:b.org"))

        composeRule.onNodeWithTag("sites-list").performScrollToNode(hasText("old.org"))
        composeRule.onNodeWithText("Add again").performClick()
        assertThat(added).containsExactly("old.org")
    }
}
