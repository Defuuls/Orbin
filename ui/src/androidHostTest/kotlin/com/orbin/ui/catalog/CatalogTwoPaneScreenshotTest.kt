package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.orbin.presentation.thread.ThreadAction
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.chrome.ChromeTags
import com.orbin.ui.chrome.OrbinTwoPaneTags
import com.orbin.ui.media.CoilMediaRenderer
import com.orbin.ui.media.LocalCoilImageLoader
import com.orbin.ui.media.LocalMediaRenderer
import com.orbin.ui.theme.DensityChoice
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadScreen
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Catalog list beside the open thread, and the same thread alone below 700 dp. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
class CatalogTwoPaneScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun dark840() = capture("dark_840", AppearancePreference.Dark, 1f, width = 840)

    @Test fun light840() = capture("light_840", AppearancePreference.Light, 1f, width = 840)

    @Test fun darkRtl840() = capture("dark_rtl_840", AppearancePreference.Dark, 1f, width = 840, rtl = true)

    @Test fun darkLarge840() = capture("dark_large_840", AppearancePreference.Dark, LARGE, width = 840)

    @Test fun dark1024() = capture("dark_1024", AppearancePreference.Dark, 1f, width = 1024)

    @Test fun light1024() = capture("light_1024", AppearancePreference.Light, 1f, width = 1024)

    @Test fun darkRtl1024() = capture("dark_rtl_1024", AppearancePreference.Dark, 1f, width = 1024, rtl = true)

    @Test fun darkLarge1024() = capture("dark_large_1024", AppearancePreference.Dark, LARGE, width = 1024)

    @Test fun single640() = capture("single_640", AppearancePreference.Dark, 1f, width = 640, open = false)

    @Test fun dark600() = capture("dark_600", AppearancePreference.Dark, 1f, width = 600, open = false, chips = true)

    @Test fun light600() = capture("light_600", AppearancePreference.Light, 1f, width = 600, open = false, chips = true)

    @Test fun dark700() = capture("dark_700", AppearancePreference.Dark, 1f, width = 700, chips = true)

    @Test fun light700() = capture("light_700", AppearancePreference.Light, 1f, width = 700, chips = true)

    @Test fun listDark840() = capture("dark_840", AppearancePreference.Dark, 1f, width = 840, list = true)

    @Test fun listLight840() = capture("light_840", AppearancePreference.Light, 1f, width = 840, list = true)

    @Test fun listDark1024() = capture("dark_1024", AppearancePreference.Dark, 1f, width = 1024, list = true)

    @Test fun listLight1024() = capture("light_1024", AppearancePreference.Light, 1f, width = 1024, list = true)

    @Test
    fun listDarkRtl840() = capture("dark_rtl_840", AppearancePreference.Dark, 1f, width = 840, rtl = true, list = true)

    @Test fun listDark600() = capture("dark_600", AppearancePreference.Dark, 1f, width = 600, open = false, list = true)

    @Test fun listLight600() =
        capture(
            "light_600",
            AppearancePreference.Light,
            1f,
            width = 600,
            open = false,
            list = true,
        )

    @Test fun listDark700() = capture("dark_700", AppearancePreference.Dark, 1f, width = 700, list = true)

    @Test fun listLight700() = capture("light_700", AppearancePreference.Light, 1f, width = 700, list = true)

    @Test
    fun listDarkLarge840() = capture("dark_large_840", AppearancePreference.Dark, LARGE, width = 840, list = true)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        width: Int,
        rtl: Boolean = false,
        open: Boolean = true,
        list: Boolean = false,
        chips: Boolean = false,
    ) {
        val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        val base = if (rtl) rtlFixture() else fixture()
        val data =
            when {
                list -> base.copy(mode = CatalogMode.LIST)
                chips -> base.copy(rows = base.rows.withKindChips())
                else -> base
            }
        val selected =
            if (list) {
                MIDDLE_ROW
            } else if (rtl) {
                RTL_ROW
            } else {
                OPEN_ROW
            }
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, density = DensityChoice.Compact, textScale = scale) {
                    CompositionLocalProvider(
                        LocalCoilImageLoader provides sampleImages(),
                        LocalMediaRenderer provides CoilMediaRenderer,
                    ) {
                        Box(Modifier.size(width.dp, PANE_HEIGHT.dp)) {
                            CatalogContent(
                                title = "/wsg/",
                                state = ScreenState.Content(data),
                                onIntent = {},
                                threadPane = { id ->
                                    ThreadScreen(
                                        state = ScreenState.Content(threadFixture(id, rtl)),
                                        onIntent = {},
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        if (open) {
            composeRule.onNodeWithTag(CatalogTags.row(selected)).performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        composeRule.mainClock.advanceTimeBy(FRAME)
        composeRule.waitForIdle()
        if (open) {
            val expected = data.rows.first { it.threadId == selected }.title
            val headers =
                composeRule.onAllNodesWithTag(ChromeTags.TITLE).fetchSemanticsNodes().map { node ->
                    node.config
                        .getOrNull(SemanticsProperties.Text)
                        .orEmpty()
                        .joinToString { it.text }
                }
            check(expected in headers) { "pane header should be \"$expected\", saw $headers" }
        }
        val file =
            when {
                name == "single_640" -> "catalog_single_pane_640"
                list -> "catalog_list_two_pane_$name"
                else -> "catalog_two_pane_$name"
            }
        composeRule.onNodeWithTag(OrbinTwoPaneTags.ROOT).captureRoboImage(
            "src/androidHostTest/screenshots/$file.png",
        )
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

private fun fixture() =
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
        sortOpen = false,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )

private fun rtlFixture() =
    fixture().copy(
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
                row(4, "Closed example thread", closed = true, files = 1, replies = 4),
            ),
    )

/** A video row and a GIF row, each with Closed and another chip. Other rows stay as they are. */
private fun List<CatalogRow>.withKindChips(): List<CatalogRow> =
    map { row ->
        when (row.threadId) {
            2L -> row.copy(sticky = true, closed = true, media = CatalogMedia.Video, durationLabel = "0:24")
            3L -> row.copy(sticky = true, closed = true, media = CatalogMedia.Gif, durationLabel = null)
            else -> row
        }
    }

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

private fun threadFixture(
    id: Long,
    rtl: Boolean,
): ThreadContent {
    val rows = if (rtl) rtlFixture().rows else fixture().rows
    val title = rows.first { it.threadId == id }.title
    return ThreadContent(
        title = title,
        board = "wsg",
        posts =
            listOf(
                ThreadPost(
                    id = 1,
                    opening = true,
                    author = "op",
                    time = "1970-01-01 00:00",
                    depth = 0,
                    originalPoster = true,
                    fresh = false,
                    collapsed = false,
                    hiddenChildren = 0,
                    body = listOf(ThreadRun.Words("Opening post with a wide picture.", ThreadStyle.Plain)),
                    plain = "Opening post with a wide picture.",
                    media = emptyList(),
                    actions = listOf(ThreadAction.Watch, ThreadAction.Save),
                ),
                ThreadPost(
                    id = 2,
                    opening = false,
                    author = "reader",
                    time = "1970-01-01 00:05",
                    depth = 1,
                    originalPoster = false,
                    fresh = true,
                    parentId = 1,
                    collapsed = false,
                    hiddenChildren = 0,
                    body =
                        listOf(
                            ThreadRun.Quote(postId = 1, label = ">>1", reachable = true),
                            ThreadRun.Break,
                            ThreadRun.Words("A reply under the opening post.", ThreadStyle.Plain),
                        ),
                    plain = ">>1 A reply under the opening post.",
                    media = emptyList(),
                    actions = listOf(ThreadAction.Collapse),
                ),
            ),
        newCount = 1,
        highlightId = null,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )
}

private const val FRAME = 32L
private const val PANE_HEIGHT = 800
private const val LARGE = 2f
private const val OPEN_ROW = 1L
private const val RTL_ROW = 3L

/** Not the first row and not the last, so the bar cannot be mistaken for a neighbour's edge. */
private const val MIDDLE_ROW = 2L
