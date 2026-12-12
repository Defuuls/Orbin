package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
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
import com.orbin.ui.chrome.LocalWindowDirectory
import com.orbin.ui.chrome.LocalWindowId
import com.orbin.ui.chrome.WindowDirectory
import com.orbin.ui.keyboard.KeyboardRingKey
import com.orbin.ui.keyboard.ShortcutTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
class CatalogKeyboardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun jOpensBesideOnAWideWindowAndEscapeClosesItBeforeBack() {
        val intents = mutableListOf<CatalogIntent>()
        show(width = 1280, intents = intents)
        hit(Key.J)
        composeRule.onNodeWithTag(CatalogTags.row(0)).assertIsSelected().assert(ring(true))
        composeRule.onNodeWithTag(OPENED).assertIsDisplayed()
        hit(Key.J)
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsSelected()
        composeRule.onNodeWithTag(CatalogTags.row(0)).assertIsNotSelected()
        hit(Key.Escape)
        composeRule.onNodeWithTag(OPENED).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.DETAIL_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsNotSelected().assert(ring(true))
        assertTrue(intents.none { it is CatalogIntent.Back })
        hit(Key.Escape)
        assertEquals(listOf(CatalogIntent.Back), intents.filterIsInstance<CatalogIntent.Back>())
    }

    @Test
    fun jOnANarrowWindowMovesTheRingAndDoesNotOpenTheThread() {
        val intents = mutableListOf<CatalogIntent>()
        show(width = 640, intents = intents)
        hit(Key.J)
        hit(Key.K)
        composeRule.onNodeWithTag(OPENED).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.row(0)).assert(ring(true)).assertIsNotSelected()
        assertTrue(intents.none { it is CatalogIntent.OpenThread })
    }

    @Test
    fun refreshAndSearchUseTheSameChords() {
        val intents = mutableListOf<CatalogIntent>()
        var shown by mutableStateOf(board())
        show(width = 1280, intents = intents, state = { ScreenState.Content(shown) }, onIntent = { intent ->
            intents += intent
            if (intent == CatalogIntent.ToggleSearch) shown = shown.copy(searching = !shown.searching)
        })
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { chord(Key.CtrlLeft, Key.R) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { chord(Key.CtrlLeft, Key.L) }
        composeRule.waitForIdle()
        assertEquals(CatalogIntent.Refresh, intents.first())
        assertEquals(CatalogIntent.ToggleSearch, intents[1])
        composeRule.onNodeWithTag(CatalogTags.FIELD).assertIsDisplayed()
    }

    @Test
    fun theOpenItemStaysInThisWindowWhenTheWidthCrosses700dp() {
        val windows = WindowDirectory()
        windows.attach("pad", 1280.dp, 900.dp)
        var width by mutableStateOf(1280.dp)
        composeRule.setContent {
            CompositionLocalProvider(LocalWindowDirectory provides windows, LocalWindowId provides "pad") {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(width, 900.dp)) {
                        CatalogContent(
                            "/wsg/",
                            ScreenState.Content(board()),
                            onIntent = {},
                            threadPane = { Box(Modifier.size(48.dp).testTag(OPENED)) },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        hit(Key.J)
        assertEquals(0L, windows.session("pad")?.keys?.openId)
        width = 640.dp
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(OPENED).assertIsDisplayed()
        assertEquals(0L, windows.session("pad")?.keys?.openId)
        windows.attach("phone", 390.dp, 800.dp)
        assertNull(windows.session("phone")?.keys?.openId)
        assertEquals(0L, windows.session("pad")?.keys?.openId)
    }

    private fun show(
        width: Int,
        intents: MutableList<CatalogIntent>,
        state: () -> ScreenState<CatalogData> = { ScreenState.Content(board()) },
        onIntent: (CatalogIntent) -> Unit = { intents += it },
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(width.dp, 900.dp)) {
                    CatalogContent(
                        "/wsg/",
                        state(),
                        onIntent = onIntent,
                        threadPane = { Box(Modifier.size(48.dp).testTag(OPENED)) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun hit(key: Key) {
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput { press(key) }
        composeRule.waitForIdle()
    }
}

private const val OPENED = "catalog-keyboard-opened"

private fun ring(on: Boolean) = SemanticsMatcher.expectValue(KeyboardRingKey, on)

private fun board() =
    CatalogData(
        providerId = ProviderId("fourchan"),
        boardId = BoardId("wsg"),
        title = "Example board",
        siteName = "4chan",
        threadCount = 3,
        description = "",
        bumpLimit = null,
        imageLimit = null,
        pageCount = null,
        sort = CatalogSort.BUMP_ORDER,
        mode = CatalogMode.GRID,
        query = "",
        favorite = false,
        rows = List(3) { index -> row(index.toLong()) },
        noMatch = false,
        searching = false,
        sortOpen = false,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )

private fun row(id: Long) =
    CatalogRow(
        threadId = id,
        title = "Thread $id",
        boardCode = "wsg",
        replies = 1,
        files = 1,
        durationLabel = null,
        createdAtMillis = 0L,
        media = CatalogMedia.None,
        mediaWidth = 0,
        mediaHeight = 0,
        spoiler = false,
        sticky = false,
        closed = false,
        archived = false,
    )

@OptIn(ExperimentalTestApi::class)
private fun androidx.compose.ui.test.KeyInjectionScope.press(key: Key) {
    keyDown(key)
    keyUp(key)
}

@OptIn(ExperimentalTestApi::class)
private fun androidx.compose.ui.test.KeyInjectionScope.chord(
    modifier: Key,
    key: Key,
) {
    keyDown(modifier)
    keyDown(key)
    keyUp(key)
    keyUp(modifier)
}
