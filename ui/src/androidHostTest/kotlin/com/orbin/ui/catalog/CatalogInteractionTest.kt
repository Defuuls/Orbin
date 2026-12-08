package com.orbin.ui.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.media.MediaTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class CatalogInteractionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun tappingACellOpensTheThreadAndTheSortTabIsAFullHit() {
        var intent: CatalogIntent? = null
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent("/wsg/", ScreenState.Content(sample()), onIntent = { intent = it })
            }
        }
        composeRule
            .onNodeWithTag(
                CatalogTags.tab(CatalogSort.BUMP_ORDER.name),
            ).assertHeightIsAtLeast(OrbinMetrics.TOUCH_ANDROID.dp)
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        assertEquals(1L, assertIs<CatalogIntent.OpenThread>(intent).threadId)
    }

    @Test
    fun sortControlOpensTheSheetAndARowSelectsThatOrder() {
        var shown by mutableStateOf(sample())
        val intents = mutableListOf<CatalogIntent>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent("/wsg/", ScreenState.Content(shown), onIntent = { intents += it })
            }
        }
        composeRule.onNodeWithContentDescription("Sort").performClick()
        shown = shown.copy(sortOpen = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(CatalogTags.SHEET).assertExists()
        composeRule.onNodeWithTag(CatalogTags.option(CatalogSort.REPLY_COUNT.name)).performClick()
        assertTrue(intents.any { it is CatalogIntent.SetSort && it.sort == CatalogSort.REPLY_COUNT })
    }

    @Test
    fun starAndBackAndASpoilerAreLabeled() {
        val intents = mutableListOf<CatalogIntent>()
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent(
                    "/wsg/",
                    ScreenState.Content(sample(spoiler = true)),
                    onIntent = { intents += it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithContentDescription("Star board").performClick()
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).assertExists()
        assertTrue(intents.any { it is CatalogIntent.Back })
        assertTrue(intents.any { it is CatalogIntent.StarBoard })
    }
}

private fun sample(spoiler: Boolean = false) =
    CatalogData(
        providerId = ProviderId("fourchan"),
        boardId = BoardId("wsg"),
        title = "Example board",
        siteName = "4chan",
        threadCount = 2,
        description = "Worksafe gif",
        bumpLimit = null,
        imageLimit = null,
        pageCount = null,
        sort = CatalogSort.BUMP_ORDER,
        mode = CatalogMode.GRID,
        query = "",
        favorite = false,
        rows =
            listOf(
                CatalogRow(
                    threadId = 1,
                    title = "Example thread",
                    boardCode = "wsg",
                    replies = 3,
                    files = 1,
                    durationLabel = null,
                    createdAtMillis = 0L,
                    media = CatalogMedia.Still,
                    mediaWidth = 4,
                    mediaHeight = 5,
                    spoiler = spoiler,
                    watched = false,
                    saved = false,
                    visited = false,
                    sticky = true,
                    closed = false,
                    archived = false,
                ),
            ),
        noMatch = false,
        searching = false,
        sortOpen = false,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )
