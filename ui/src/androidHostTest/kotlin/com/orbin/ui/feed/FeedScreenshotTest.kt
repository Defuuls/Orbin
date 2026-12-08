package com.orbin.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.feed.FeedAge
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.FeedSortChoice
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.scrim.CaptionScrim
import com.orbin.ui.text.isolateEmbeds
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h1200dp-mdpi")
class FeedScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun cardDark() = capture("card_dark", AppearancePreference.Dark, 1f, FeedLayout.Card, sheet = false)

    @Test fun cardAmoled() = capture("card_amoled", AppearancePreference.Amoled, 1f, FeedLayout.Card, sheet = false)

    @Test fun cardLight() = capture("card_light", AppearancePreference.Light, 1f, FeedLayout.Card, sheet = false)

    @Test fun cardDarkLarge() =
        capture(
            "card_dark_large",
            AppearancePreference.Dark,
            LARGE,
            FeedLayout.Card,
            sheet = false,
        )

    @Test fun listDark() = capture("list_dark", AppearancePreference.Dark, 1f, FeedLayout.Compact, sheet = false)

    @Test fun listAmoled() = capture("list_amoled", AppearancePreference.Amoled, 1f, FeedLayout.Compact, sheet = false)

    @Test fun listLight() = capture("list_light", AppearancePreference.Light, 1f, FeedLayout.Compact, sheet = false)

    @Test fun listDarkLarge() =
        capture("list_dark_large", AppearancePreference.Dark, LARGE, FeedLayout.Compact, sheet = false)

    @Test fun gridDark() = capture("grid_dark", AppearancePreference.Dark, 1f, FeedLayout.Grid, sheet = false)

    @Test fun gridAmoled() = capture("grid_amoled", AppearancePreference.Amoled, 1f, FeedLayout.Grid, sheet = false)

    @Test fun gridLight() = capture("grid_light", AppearancePreference.Light, 1f, FeedLayout.Grid, sheet = false)

    @Test fun gridDarkLarge() =
        capture(
            "grid_dark_large",
            AppearancePreference.Dark,
            LARGE,
            FeedLayout.Grid,
            sheet = false,
        )

    @Test fun cardRtl() = capture("card_rtl", AppearancePreference.Dark, 1f, FeedLayout.Card, sheet = false, rtl = true)

    @Test fun rtlContentDark() = captureContent("rtl_content")

    @Test fun listRtl() =
        capture(
            "list_rtl",
            AppearancePreference.Dark,
            1f,
            FeedLayout.Compact,
            sheet = false,
            rtl = true,
        )

    @Test fun gridRtl() = capture("grid_rtl", AppearancePreference.Dark, 1f, FeedLayout.Grid, sheet = false, rtl = true)

    @Test fun layoutSheetDark() = captureSheet("sheet_dark", AppearancePreference.Dark, 1f)

    @Test fun layoutSheetLight() = captureSheet("sheet_light", AppearancePreference.Light, 1f)

    @Test fun layoutSheetAmoled() = captureSheet("sheet_amoled", AppearancePreference.Amoled, 1f)

    @Test fun layoutSheetDarkLarge() = captureSheet("sheet_dark_large", AppearancePreference.Dark, LARGE)

    @Test fun captionScrimLargeDark() = scrim("scrim_dark_large", AppearancePreference.Dark)

    @Test fun captionScrimLargeLight() = scrim("scrim_light_large", AppearancePreference.Light)

    @Test fun captionScrimLargeAmoled() = scrim("scrim_amoled_large", AppearancePreference.Amoled)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        layout: FeedLayout,
        sheet: Boolean,
        rtl: Boolean = false,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = preference, textScale = scale) {
                    FeedScreen(
                        state = ScreenState.Content(sample(layout, sheet)),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                        renderer = swatch,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/feed_$name.png")
    }

    private fun captureContent(name: String) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OrbinTheme(preference = AppearancePreference.Dark, textScale = 1f) {
                    FeedScreen(
                        state = ScreenState.Content(rtlMixed()),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                        renderer = swatch,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/feed_$name.png")
    }

    private fun captureSheet(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = scale) {
                FeedSheetPanel(
                    content = sample(FeedLayout.Card, sheet = true),
                    onIntent = {},
                    modifier = Modifier.width(PHONE.dp),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/feed_$name.png")
    }

    private fun scrim(
        name: String,
        preference: AppearancePreference,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = LARGE) {
                Box(
                    Modifier
                        .width(PHONE.dp)
                        .background(MID_TONE),
                ) {
                    CaptionScrim(caption = LONG_CAPTION.isolateEmbeds())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/feed_$name.png")
    }
}

private val swatch =
    MediaRenderer { _, _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF7C3AED)))
    }

internal fun rtlMixed(): FeedContent =
    FeedContent(
        heading = FeedHeading.Home,
        posts =
            persistentListOf(
                textPost.copy(title = "Latin title with >greentext at the start"),
                videoPost.copy(title = "موضوع بالعربية يظهر من اليمين"),
                spoilerPost.copy(title = "דיון בעברית https://example.com/orbin וציטוט >>42"),
            ),
        layout = FeedLayout.Compact,
        sort = FeedSortChoice.Recent,
        newCount = 12,
    )

internal fun sample(
    layout: FeedLayout,
    sheet: Boolean,
): FeedContent =
    FeedContent(
        heading = FeedHeading.Home,
        posts = persistentListOf(videoPost, spoilerPost, textPost),
        layout = layout,
        sort = FeedSortChoice.Recent,
        newCount = 12,
        layoutSheet = sheet,
    )

private val videoPost =
    post(
        id = 1,
        title = "Example thread title that wraps onto a second line to show the clamp",
        kind = FeedMediaKind.Video,
        unread = 12,
        replies = 142,
        images = 38,
        duration = 24_000L,
    )

private val spoilerPost =
    post(
        id = 2,
        title = "Spoiler thread: the cover is drawn without the image until you tap",
        kind = FeedMediaKind.Still,
        spoiler = true,
        unread = 3,
        replies = 53,
        images = 9,
    )

private val textPost =
    post(
        id = 3,
        title = "Text-only thread: no media, so the card is just meta, title and counts",
        kind = null,
        unread = 0,
        replies = 1200,
        images = 0,
    )

private fun post(
    id: Long,
    title: String,
    kind: FeedMediaKind?,
    unread: Int,
    replies: Int,
    images: Int,
    spoiler: Boolean = false,
    duration: Long? = null,
): FeedPost =
    FeedPost(
        key = ThreadKey(ProviderId("alpha"), BoardId("wsg"), ThreadId(id)),
        title = title,
        board = "/wsg/",
        replies = replies,
        images = images,
        age = FeedAge.Hours,
        ageCount = 2,
        media =
            kind?.let {
                FeedMedia(
                    id = "file-$id",
                    fileName = "file-$id",
                    extension = "jpg",
                    kind = it,
                    spoiler = spoiler,
                    width = 16,
                    height = 9,
                    thumbnailUrl = "thumb-$id",
                    sourceUrl = "source-$id",
                    description = title,
                    durationMs = duration,
                )
            },
        saved = false,
        watched = unread > 0,
        unread = unread,
    )

private const val PHONE = 390

/** Mid gray so the scrim band and the 24 dp fade read on Light, Dark, and AMOLED. */
private val MID_TONE = Color(0xFF8C8378)
private const val LARGE = 2f
private const val LONG_CAPTION =
    "A caption long enough to wrap onto several lines when the font scale is at its largest, so the scrim grows with it."
