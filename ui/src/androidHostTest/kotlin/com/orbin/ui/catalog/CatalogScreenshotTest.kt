package com.orbin.ui.catalog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.catalog.CatalogMedia
import com.orbin.presentation.catalog.CatalogRow
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.scrim.CaptionScrim
import com.orbin.ui.scrim.CaptionScrimTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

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
    fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f, sortOpen = false)

    @Test
    fun light() = capture("light", AppearancePreference.Light, 1f, sortOpen = false)

    @Test
    fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGE, sortOpen = false)

    @Test
    fun captionScrimGrowsAtTheLargestFont() {
        composeRule.setContent {
            Column(Modifier.width(PHONE.dp)) {
                OrbinTheme(preference = AppearancePreference.Dark, textScale = 1f) {
                    CaptionScrim(
                        "A caption that wraps onto more than one line when the type is large",
                        Modifier.testTag("scrim-default"),
                    )
                }
                OrbinTheme(preference = AppearancePreference.Dark, textScale = LARGE) {
                    CaptionScrim(
                        "A caption that wraps onto more than one line when the type is large",
                        Modifier.testTag("scrim-large"),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val bands = composeRule.onAllNodesWithTag(CaptionScrimTags.BAND, useUnmergedTree = true)
        val smallBounds = bands[0].getUnclippedBoundsInRoot()
        val smallHeight = (smallBounds.bottom - smallBounds.top).value
        val largeBounds = bands[1].getUnclippedBoundsInRoot()
        val largeHeight = (largeBounds.bottom - largeBounds.top).value
        assertTrue(largeHeight > smallHeight, "scrim band $largeHeight should grow past $smallHeight")
        composeRule.onNodeWithTag("scrim-large").captureRoboImage(
            "src/androidHostTest/screenshots/caption_scrim_dark_large.png",
        )
    }

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        sortOpen: Boolean,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = scale) {
                CatalogContent(
                    title = "/wsg/",
                    state = ScreenState.Content(fixture(sortOpen)),
                    onIntent = {},
                    modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/catalog_$name.png")
    }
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

private fun row(
    id: Long,
    title: String,
    sticky: Boolean = false,
    closed: Boolean = false,
    files: Int = 1,
    replies: Int = 1,
    video: Boolean = false,
) = CatalogRow(
    threadId = id,
    title = title,
    boardCode = "wsg",
    replies = replies,
    files = files,
    durationLabel = if (video) "0:24" else null,
    createdAtMillis = 0L,
    media = if (video) CatalogMedia.Video else CatalogMedia.Still,
    mediaWidth = 4,
    mediaHeight = 5,
    spoiler = false,
    watched = false,
    saved = false,
    visited = false,
    sticky = sticky,
    closed = closed,
    archived = false,
)

private const val PHONE = 390
private const val PHONE_HEIGHT = 844
private const val LARGE = 2f
