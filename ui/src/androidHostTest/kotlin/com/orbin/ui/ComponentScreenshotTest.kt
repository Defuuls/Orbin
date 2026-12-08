package com.orbin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.ui.media.MediaImage
import com.orbin.ui.media.MediaKind
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.media.MediaVisual
import com.orbin.ui.post.PostCard
import com.orbin.ui.post.PostRow
import com.orbin.ui.post.PostSummary
import com.orbin.ui.post.ReplyRow
import com.orbin.ui.post.ReplySummary
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.ui_empty_body
import com.orbin.ui.resources.ui_empty_title
import com.orbin.ui.resources.ui_error_body
import com.orbin.ui.scrim.CaptionScrim
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.Accents
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** One golden per component, in each appearance, font scale, and layout direction. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2400dp-mdpi")
class ComponentScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun lightDefaultLtr() =
        capture(
            "light_default_ltr",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
        )

    @Test fun lightDefaultRtl() =
        capture(
            "light_default_rtl",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
        )

    @Test fun lightLargeLtr() = capture("light_large_ltr", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Ltr)

    @Test fun lightLargeRtl() = capture("light_large_rtl", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Rtl)

    @Test fun darkDefaultLtr() =
        capture(
            "dark_default_ltr",
            AppearancePreference.Dark,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
        )

    @Test fun darkDefaultRtl() =
        capture(
            "dark_default_rtl",
            AppearancePreference.Dark,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
        )

    @Test fun darkLargeLtr() = capture("dark_large_ltr", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Ltr)

    @Test fun darkLargeRtl() = capture("dark_large_rtl", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Rtl)

    @Test fun amoledDefaultLtr() =
        capture("amoled_default_ltr", AppearancePreference.Amoled, DEFAULT_SCALE, LayoutDirection.Ltr)

    @Test fun amoledDefaultRtl() =
        capture("amoled_default_rtl", AppearancePreference.Amoled, DEFAULT_SCALE, LayoutDirection.Rtl)

    @Test fun amoledLargeLtr() =
        capture(
            "amoled_large_ltr",
            AppearancePreference.Amoled,
            LARGE_SCALE,
            LayoutDirection.Ltr,
        )

    @Test fun amoledLargeRtl() =
        capture(
            "amoled_large_rtl",
            AppearancePreference.Amoled,
            LARGE_SCALE,
            LayoutDirection.Rtl,
        )

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        direction: LayoutDirection,
    ) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    Column(Modifier.width(COLUMN_WIDTH.dp)) {
                        MediaColumn()
                        PostRowFixture()
                        PostCardFixture()
                        ReplyColumn()
                        StatesColumn()
                        ScrimColumn()
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/components_$name.png")
    }
}

@Composable
private fun MediaColumn() {
    Column {
        listOf(still, gifMedia, video, covered, failedMedia).forEach { media ->
            MediaImage(
                media = media,
                revealed = !media.spoiler,
                failed = media === failedMedia,
                onReveal = {},
                onRetry = {},
                modifier = Modifier.width(COLUMN_WIDTH.dp),
                renderer = swatch,
            )
        }
    }
}

@Composable
private fun PostRowFixture() {
    PostRow(
        post = samplePost,
        mediaRevealed = true,
        onClick = {},
        onRevealMedia = {},
        onRetryMedia = {},
        renderer = swatch,
    )
}

@Composable
private fun PostCardFixture() {
    PostCard(
        post = samplePost,
        mediaRevealed = true,
        onClick = {},
        onRevealMedia = {},
        onRetryMedia = {},
        renderer = swatch,
    )
}

@Composable
private fun ReplyColumn() {
    Column {
        replies.forEach { ReplyRow(it) }
    }
}

@Composable
private fun StatesColumn() {
    Column {
        SkeletonState()
        EmptyState(stringResource(Res.string.ui_empty_title), stringResource(Res.string.ui_empty_body))
        ErrorState(stringResource(Res.string.ui_error_body), onRetry = {}, focused = true)
    }
}

@Composable
private fun ScrimColumn() {
    Column {
        ScrimOn(Color.White)
        Spacer(Modifier.height(OrbinMetrics.TIGHT.dp))
        ScrimOn(Color.Black)
    }
}

@Composable
private fun ScrimOn(backing: Color) {
    Box(Modifier.width(COLUMN_WIDTH.dp).height(SCRIM_HEIGHT.dp).background(backing)) {
        CaptionScrim(caption = "Caption on the media", modifier = Modifier.fillMaxSize())
    }
}

private val swatch =
    MediaRenderer {
        Box(Modifier.fillMaxSize().background(Accents.Violet.mark))
    }

private val still =
    MediaVisual(width = 16, height = 9, kind = MediaKind.Still, spoiler = false, description = "Landscape")
private val gifMedia = still.copy(kind = MediaKind.Gif, width = 1, height = 1)
private val video = still.copy(kind = MediaKind.Video, width = 4, height = 3)
private val covered = still.copy(spoiler = true)
private val failedMedia = still.copy(width = 3, height = 2)

private val samplePost =
    PostSummary(
        title = "A long title that wraps when the font scale is at its largest",
        board = "g",
        replies = 128,
        time = "02:14",
        media = still,
        saved = true,
    )

private val replies =
    listOf(
        ReplySummary("anon", "First reply from the opener.", "02:14", depth = 0, originalPoster = true, fresh = true),
        ReplySummary(
            "reader",
            "A flat reply one step down.",
            "02:20",
            depth = 1,
            originalPoster = false,
            fresh = false,
        ),
        ReplySummary("reader", "Deeper, still a flat row.", "02:28", depth = 3, originalPoster = false, fresh = true),
    )

private const val COLUMN_WIDTH = 340
private const val SCRIM_HEIGHT = 96
private const val DEFAULT_SCALE = 1f
private const val LARGE_SCALE = 2f
