package com.orbin.ui.immersive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.feed.FeedAge
import com.orbin.presentation.feed.FeedMedia
import com.orbin.presentation.feed.FeedMediaKind
import com.orbin.presentation.feed.FeedPost
import com.orbin.presentation.feed.immersiveFiles
import com.orbin.presentation.immersive.ImmersiveContent
import com.orbin.presentation.immersive.ImmersiveDecode
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Goldens for the immersive card scroll. 600 is the phone width. 840 and 1024 keep the phone
 * column centred, and 1024 opens the reply panel. The ground is black in every appearance.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ImmersiveScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun imageDark600() = capture("image_dark_600", AppearancePreference.Dark, imagePage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun imageLight600() = capture("image_light_600", AppearancePreference.Light, imagePage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun imageAmoled600() = capture("image_amoled_600", AppearancePreference.Amoled, imagePage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun spoilerDark600() = capture("spoiler_dark_600", AppearancePreference.Dark, spoilerPage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun textDark600() = capture("text_dark_600", AppearancePreference.Dark, textPage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun videoStillDark600() = capture("video_still_dark_600", AppearancePreference.Dark, videoPage())

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun overlayHiddenDark600() =
        capture("overlay_hidden_dark_600", AppearancePreference.Dark, imagePage(overlay = false))

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun repliesDark1024() = capture("replies_dark_1024", AppearancePreference.Dark, repliesPage())

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun rtl840() = capture("rtl_840", AppearancePreference.Dark, rtlPage(), rtl = true)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h900dp-mdpi")
    fun large600() = capture("large_600", AppearancePreference.Dark, imagePage(), scale = LARGE)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        content: ImmersiveContent,
        scale: Float = 1f,
        rtl: Boolean = false,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = preference, textScale = scale, reduceMotion = true, immersive = true) {
                    ImmersiveScreen(
                        state = ScreenState.Content(content),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                        renderer = swatch,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(OVERLAY_FADE_MS)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/immersive_$name.png")
    }
}

private val swatch =
    MediaRenderer { _, _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF7C3AED)))
    }

private fun imagePage(overlay: Boolean = true): ImmersiveContent =
    page(
        thread(
            id = 1,
            title = "Example thread title that wraps onto a second line to show the clamp",
            files = listOf(still("still"), still("next")),
            replies = 142,
        ),
        overlay = overlay,
    )

private fun spoilerPage(): ImmersiveContent =
    page(
        thread(
            id = 2,
            title = "Spoiler thread: the cover stays up until you reveal it",
            files = listOf(still("secret", spoiler = true)),
            replies = 53,
        ),
    )

private fun textPage(): ImmersiveContent =
    page(
        thread(
            id = 3,
            title = "Text-only thread: no media, so the card is the title and the post",
            files = emptyList(),
            body = "Just words, with no file to decode.",
            replies = 12,
        ),
    )

private fun videoPage(): ImmersiveContent =
    page(
        thread(
            id = 4,
            title = "Video thread: the still and the play control",
            files = listOf(still("clip", kind = FeedMediaKind.Video)),
            replies = 8,
        ),
    )

private fun repliesPage(): ImmersiveContent =
    page(
        thread(
            id = 5,
            title = "Example thread title that wraps onto a second line to show the clamp",
            files = listOf(still("still"), still("next")),
            body = "Body copy that stays in the side panel.",
            replies = 4,
            previews = listOf("a reply"),
        ),
        repliesOpen = true,
    )

private fun rtlPage(): ImmersiveContent =
    page(
        thread(
            id = 6,
            title = "موضوع بالعربية يظهر من اليمين",
            files = listOf(still("still"), still("next")),
            body = "Latin body with >>42 and https://example.com/orbin",
            replies = 4,
            previews = listOf("דיון בעברית"),
        ),
        repliesOpen = true,
    )

private fun page(
    post: FeedPost,
    overlay: Boolean = true,
    repliesOpen: Boolean = false,
): ImmersiveContent {
    val file = post.immersiveFiles().firstOrNull()?.takeUnless { it.spoiler }
    val decode =
        file?.let {
            val url = if (it.kind == FeedMediaKind.Video) it.thumbnailUrl else it.sourceUrl
            ImmersiveDecode(post.id, it.id, url)
        }
    return ImmersiveContent(
        posts = persistentListOf(post),
        overlayVisible = overlay,
        repliesOpen = repliesOpen,
        reduceMotion = true,
        decode = listOfNotNull(decode),
    )
}

private fun thread(
    id: Long,
    title: String,
    files: List<FeedMedia>,
    body: String = "",
    replies: Int,
    previews: List<String> = emptyList(),
): FeedPost =
    FeedPost(
        key = ThreadKey(ProviderId("alpha"), BoardId("wsg"), ThreadId(id)),
        title = title,
        board = "/wsg/",
        replies = replies,
        images = files.size,
        age = FeedAge.Hours,
        ageCount = 2,
        media = files.firstOrNull(),
        saved = false,
        watched = false,
        unread = 0,
        files = files.toPersistentList(),
        body = body,
        previews = previews.toPersistentList(),
    )

private fun still(
    id: String,
    kind: FeedMediaKind = FeedMediaKind.Still,
    spoiler: Boolean = false,
): FeedMedia =
    FeedMedia(
        id = id,
        fileName = id,
        extension = "jpg",
        kind = kind,
        spoiler = spoiler,
        width = 16,
        height = 9,
        thumbnailUrl = "https://example.test/$id-thumb",
        sourceUrl = "https://example.test/$id",
        description = id,
    )

private const val LARGE = 2f

/** The overlay fades in over [com.orbin.ui.tokens.OrbinMotion.STANDARD]. */
private const val OVERLAY_FADE_MS = 200L
