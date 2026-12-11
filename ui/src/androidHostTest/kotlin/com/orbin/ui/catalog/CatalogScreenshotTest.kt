package com.orbin.ui.catalog

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class CatalogScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dark() = capture("dark", AppearancePreference.Dark, 1f, sortOpen = false)

    @Test
    fun darkSortSheet() = capture("dark_sort", AppearancePreference.Dark, 1f, sortOpen = true)

    @Test
    fun darkSearch() =
        capture(
            "dark_search",
            AppearancePreference.Dark,
            1f,
            sortOpen = false,
            data = fixture(false).copy(query = "example", searching = true),
        )

    @Test
    fun darkNoMatch() =
        capture(
            "dark_no_match",
            AppearancePreference.Dark,
            1f,
            sortOpen = false,
            data =
                fixture(false).copy(
                    query = "zzzz",
                    searching = true,
                    rows = emptyList(),
                    noMatch = true,
                ),
        )

    @Test
    fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f, sortOpen = false)

    @Test
    fun light() = capture("light", AppearancePreference.Light, 1f, sortOpen = false)

    @Test
    fun darkRtl() = captureRtl()

    @Test
    fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGE, sortOpen = false)

    @Test
    fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGE, sortOpen = false)

    @Test
    fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGE, sortOpen = false)

    @Test
    fun skeleton() = captureState("skeleton", ScreenState.Loading)

    /**
     * A post that leads with a video, then a still. The card badges the video and draws the still.
     * Design records `catalog_video_leading_dark.png` from this composition.
     */
    @Test
    fun videoLeading() {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CompositionLocalProvider(
                    LocalCoilImageLoader provides sampleImages(),
                    LocalMediaRenderer provides CoilMediaRenderer,
                ) {
                    CatalogContent(
                        title = "/wsg/",
                        state = ScreenState.Content(fixture(false).copy(rows = listOf(videoLeadingRow()))),
                        onIntent = {},
                        modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(FRAME)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Leads with a video").assertExists()
        composeRule.onAllNodesWithContentDescription("Play", useUnmergedTree = true).assertCountEquals(2)
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/catalog_video_leading_dark.png")
    }

    @Test
    fun empty() =
        captureState(
            "empty",
            ScreenState.Empty(com.orbin.presentation.copy.MessageKey.CATALOG_EMPTY_NO_THREADS),
        )

    @Test
    fun error() =
        captureState(
            "error",
            ScreenState.Failed(
                com.orbin.presentation.state.UiError(
                    com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_TITLE,
                    com.orbin.presentation.copy.MessageKey.ERROR_OFFLINE_DETAIL,
                ),
            ),
        )

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        sortOpen: Boolean,
        data: CatalogData? = null,
    ) {
        val shown = data ?: fixture(sortOpen)
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = scale) {
                CompositionLocalProvider(
                    LocalCoilImageLoader provides sampleImages(),
                    LocalMediaRenderer provides CoilMediaRenderer,
                ) {
                    CatalogContent(
                        title = "/wsg/",
                        state = ScreenState.Content(shown),
                        onIntent = {},
                        modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(FRAME)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/catalog_$name.png")
    }

    private fun captureRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    CompositionLocalProvider(
                        LocalCoilImageLoader provides sampleImages(),
                        LocalMediaRenderer provides CoilMediaRenderer,
                    ) {
                        CatalogContent(
                            title = "/wsg/",
                            state = ScreenState.Content(rtlFixture()),
                            onIntent = {},
                            modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(FRAME)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/catalog_dark_rtl.png")
    }

    private fun captureState(
        name: String,
        state: ScreenState<CatalogData>,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = AppearancePreference.Dark) {
                CatalogContent(
                    title = "/wsg/",
                    state = state,
                    onIntent = {},
                    modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/catalog_$name.png")
    }
}

private fun sampleImages(): ImageLoader {
    val context = RuntimeEnvironment.getApplication()
    return ImageLoader
        .Builder(context)
        .components {
            add(
                Fetcher.Factory<String> { data, _, _ ->
                    Fetcher {
                        val color = if (data.hashCode() % 2 == 0) Color(0xFF5B4B8A) else Color(0xFF7C6BB5)
                        ImageFetchResult(
                            image = ColorImage(color.toArgb(), width = 8, height = 10),
                            isSampled = false,
                            dataSource = DataSource.MEMORY,
                        )
                    }
                },
            )
        }.build()
}

private fun fixture(sortOpen: Boolean) =
    CatalogData(
        providerId = ProviderId("fourchan"),
        boardId = BoardId("wsg"),
        title = "Example board",
        siteName = "4chan",
        threadCount = 312,
        description = "",
        bumpLimit = null,
        imageLimit = null,
        pageCount = null,
        sort = CatalogSort.BUMP_ORDER,
        mode = CatalogMode.GRID,
        query = "",
        favorite = false,
        rows =
            listOf(
                row(1, "Sticky: board rules and example announcement", sticky = true, files = 1, replies = 3),
                row(
                    2,
                    "Sticky and closed example thread",
                    sticky = true,
                    closed = true,
                    files = 2,
                    replies = 12,
                    video = true,
                ),
                row(3, "Example thread title that wraps onto a second line", files = 1, replies = 0),
                row(4, "Closed example thread", closed = true, files = 1, replies = 4),
            ),
        noMatch = false,
        searching = false,
        sortOpen = sortOpen,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )

private fun rtlFixture() =
    fixture(sortOpen = false).copy(
        title = "Example board",
        rows =
            listOf(
                row(1, "Example thread", files = 2, replies = 12),
                row(2, "موضوع عربي", files = 1, replies = 1),
                row(
                    3,
                    "דיון >>15 https://example.com/orbin",
                    files = 1,
                    replies = 4,
                    video = true,
                    duration = "14:30 8 Dec 2026",
                ),
            ),
    )

private fun videoLeadingRow() =
    row(
        id = 8,
        title = "Leads with a video",
        files = 2,
        replies = 4,
        video = true,
    ).copy(thumbnailUrl = "https://example.org/still", shownFileId = "still")

private fun row(
    id: Long,
    title: String,
    sticky: Boolean = false,
    closed: Boolean = false,
    files: Int = 1,
    replies: Int = 1,
    video: Boolean = false,
    duration: String = "0:24",
) = CatalogRow(
    threadId = id,
    title = title,
    boardCode = "wsg",
    replies = replies,
    files = files,
    durationLabel = if (video) duration else null,
    createdAtMillis = 0L,
    media = if (video) CatalogMedia.Video else CatalogMedia.Still,
    mediaWidth = 4,
    mediaHeight = 5,
    spoiler = false,
    sticky = sticky,
    closed = closed,
    archived = false,
    thumbnailUrl = "https://example.org/thumb/$id",
)

private const val FRAME = 32L

private const val PHONE = 390
private const val PHONE_HEIGHT = 844
private const val LARGE = 2f
