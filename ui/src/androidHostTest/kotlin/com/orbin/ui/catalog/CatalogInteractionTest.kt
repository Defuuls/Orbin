package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.EventListener
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.ImageRequest
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogIntent
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.chrome.OrbinTwoPaneTags
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.media.MediaTags
import com.orbin.ui.state.StateTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
                ChromeTags.tab(CatalogSort.BUMP_ORDER.name),
            ).assertHeightIsAtLeast(OrbinMetrics.TOUCH_ANDROID.dp)
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        assertEquals(1L, assertIs<CatalogIntent.OpenThread>(intent).threadId)
    }

    @Test
    fun narrowWindowSendsOpenThreadAndDoesNotSelect() {
        var intent: CatalogIntent? = null
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(640.dp, 800.dp)) {
                    CatalogContent("/wsg/", ScreenState.Content(sample()), onIntent = { intent = it })
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        assertEquals(1L, assertIs<CatalogIntent.OpenThread>(intent).threadId)
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsNotSelected()
        composeRule.onNodeWithTag(CatalogTags.GRID).assertIsDisplayed()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
    fun aWideWindowWithoutThreadsBesideSendsOpenThreadAndShowsNoPanes() {
        var intent: CatalogIntent? = null
        var paneShown = false
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(900.dp, 800.dp)) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(sample()),
                        onIntent = { intent = it },
                        threadPane = { paneShown = true },
                        threadsBeside = false,
                    )
                }
            }
        }
        composeRule.onNodeWithTag(OrbinTwoPaneTags.ROOT).assertDoesNotExist()
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        assertEquals(1L, assertIs<CatalogIntent.OpenThread>(intent).threadId)
        composeRule.onNodeWithTag(CatalogTags.row(1)).assertIsNotSelected()
        composeRule.onNodeWithTag(OrbinTwoPaneTags.DIVIDER).assertDoesNotExist()
        assertFalse(paneShown)
    }

    @Test
    @Config(qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
    fun theSameWideWindowWithThreadsBesideOpensThePaneInstead() {
        var intent: CatalogIntent? = null
        var paneShown = false
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                Box(Modifier.size(900.dp, 800.dp)) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(sample()),
                        onIntent = { intent = it },
                        threadPane = { paneShown = true },
                    )
                }
            }
        }
        composeRule.onNodeWithTag(CatalogTags.row(1)).performClick()
        composeRule.waitForIdle()
        assertTrue(intent !is CatalogIntent.OpenThread)
        assertTrue(paneShown)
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
        composeRule.onNodeWithTag(ChromeTags.SHEET).assertExists()
        val rows = composeRule.onAllNodesWithText("Most replies", useUnmergedTree = true)
        rows[rows.fetchSemanticsNodes().lastIndex].performClick()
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

    @Test
    fun emptyIconLinesUpWithTheTitle() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent(
                    "/wsg/",
                    ScreenState.Empty(com.orbin.presentation.copy.MessageKey.CATALOG_EMPTY_NO_THREADS),
                    onIntent = {},
                )
            }
        }
        assertIconLinesUpWith("No threads")
    }

    @Test
    fun searchMatchUsesAccentText() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent(
                    "/wsg/",
                    ScreenState.Content(sample().copy(query = "example", searching = true)),
                    onIntent = {},
                )
            }
        }
        val text = textLayout("Example thread").layoutInput.text
        val span = text.spanStyles.single()
        assertEquals(Color(0xFFA78BFA), span.item.color)
        assertEquals("Example", text.substring(span.start, span.end))
        assertTrue(
            textLayout("Example board")
                .layoutInput.text.spanStyles
                .isEmpty(),
        )
    }

    @Test
    fun noMatchIconLinesUpWithTheTitle() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent(
                    "/wsg/",
                    ScreenState.Content(sample().copy(rows = emptyList(), query = "zzzz", noMatch = true)),
                    onIntent = {},
                )
            }
        }
        assertIconLinesUpWith("No threads match that search.")
        composeRule.onNodeWithText("Try another word.").assertIsDisplayed()
    }

    @Test
    fun everySortTabIsLaidOut() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent("/wsg/", ScreenState.Content(sample()), onIntent = {})
            }
        }
        composeRule.onNodeWithContentDescription("Sort").assertIsDisplayed()
        val row = composeRule.onNodeWithTag(ChromeTags.TAB_ROW).getUnclippedBoundsInRoot()
        listOf(
            CatalogSort.BUMP_ORDER,
            CatalogSort.REPLY_COUNT,
            CatalogSort.IMAGE_COUNT,
            CatalogSort.CREATION_DATE,
        ).forEach { sort ->
            val node = composeRule.onNodeWithTag(ChromeTags.tab(sort.name), useUnmergedTree = true)
            node.performScrollTo().assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= row.left && bounds.right <= row.right, sort.name)
        }
    }

    @Test
    fun spoilerDoesNotFetchUntilTheReaderRevealsIt() {
        var fetches by mutableIntStateOf(0)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalCoilImageLoader provides countingLoader { fetches += 1 },
                LocalMediaRenderer provides CoilMediaRenderer,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent("/wsg/", ScreenState.Content(sample(spoiler = true)), onIntent = {})
                }
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, fetches)
        composeRule.onNodeWithTag(MediaTags.SPOILER, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertEquals(
            1,
            composeRule.onAllNodesWithTag(MediaTags.REQUEST, useUnmergedTree = true).fetchSemanticsNodes().size,
        )
        composeRule.waitUntil(timeoutMillis = 5_000) { fetches == 1 }
    }

    @Test
    fun tappingTheThumbnailOpensTheFileItShowsAndALeadingVideoStillBadges() {
        var intent: CatalogIntent? = null
        composeRule.setContent {
            CompositionLocalProvider(
                LocalCoilImageLoader provides countingLoader {},
                LocalMediaRenderer provides CoilMediaRenderer,
            ) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CatalogContent(
                        "/wsg/",
                        ScreenState.Content(sample().copy(rows = listOf(videoLeadingRow()))),
                        onIntent = { intent = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Play", useUnmergedTree = true).assertCountEquals(2)
        composeRule.onNodeWithTag(MediaTags.FRAME, useUnmergedTree = true).performTouchInput { click() }
        val open = assertIs<CatalogIntent.OpenShownFile>(intent)
        assertEquals(7L, open.threadId)
        assertEquals("still", open.fileId)
    }
}

private fun countingLoader(onFetch: () -> Unit): ImageLoader {
    val context = RuntimeEnvironment.getApplication()
    return ImageLoader
        .Builder(context)
        .eventListener(
            object : EventListener() {
                override fun onStart(request: ImageRequest) {
                    onFetch()
                }
            },
        ).components {
            add(
                Fetcher.Factory<String> { _, _, _ ->
                    Fetcher {
                        onFetch()
                        ImageFetchResult(
                            image = ColorImage(Color.Magenta.toArgb(), width = 4, height = 4),
                            isSampled = false,
                            dataSource = DataSource.MEMORY,
                        )
                    }
                },
            )
        }.build()
}

private fun CatalogInteractionTest.textLayout(label: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    composeRule
        .onNodeWithText(label, useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.single()
}

private fun CatalogInteractionTest.assertIconLinesUpWith(title: String) {
    val icon = composeRule.onNodeWithTag(StateTags.ICON, useUnmergedTree = true).getUnclippedBoundsInRoot()
    val label = composeRule.onNodeWithText(title).getUnclippedBoundsInRoot()
    assertEquals(label.left.value, icon.left.value, 0.5f, title)
}

private fun videoLeadingRow() =
    CatalogRow(
        threadId = 7,
        title = "Leads with a video",
        boardCode = "wsg",
        replies = 2,
        files = 2,
        durationLabel = "0:24",
        createdAtMillis = 0L,
        media = CatalogMedia.Video,
        mediaWidth = 4,
        mediaHeight = 5,
        spoiler = false,
        sticky = false,
        closed = false,
        archived = false,
        thumbnailUrl = "https://example.org/still",
        shownFileId = "still",
    )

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
                    sticky = true,
                    closed = false,
                    archived = false,
                    thumbnailUrl = "https://example.org/thumb",
                ),
            ),
        noMatch = false,
        searching = false,
        sortOpen = false,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )
