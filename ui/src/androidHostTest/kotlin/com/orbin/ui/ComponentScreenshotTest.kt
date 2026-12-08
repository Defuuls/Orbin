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
import com.orbin.ui.chrome.OrbinIcons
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
import com.orbin.ui.settings.SettingsSwitchRow
import com.orbin.ui.state.EmptyState
import com.orbin.ui.state.ErrorState
import com.orbin.ui.state.SkeletonState
import com.orbin.ui.theme.LocalScheme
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
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h4800dp-mdpi")
class ComponentScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun lightDefaultLtrFeed() =
        capture(
            "light_default_ltr_feed",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
            states = false,
        )

    @Test fun lightDefaultLtrStates() =
        capture(
            "light_default_ltr_states",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
            states = true,
        )

    @Test fun lightDefaultRtlFeed() =
        capture(
            "light_default_rtl_feed",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
            states = false,
        )

    @Test fun lightDefaultRtlStates() =
        capture(
            "light_default_rtl_states",
            AppearancePreference.Light,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
            states = true,
        )

    @Test fun lightLargeLtrFeed() =
        capture("light_large_ltr_feed", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Ltr, states = false)

    @Test fun lightLargeLtrStates() =
        capture("light_large_ltr_states", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Ltr, states = true)

    @Test fun lightLargeRtlFeed() =
        capture("light_large_rtl_feed", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Rtl, states = false)

    @Test fun lightLargeRtlStates() =
        capture("light_large_rtl_states", AppearancePreference.Light, LARGE_SCALE, LayoutDirection.Rtl, states = true)

    @Test fun darkDefaultLtrFeed() =
        capture("dark_default_ltr_feed", AppearancePreference.Dark, DEFAULT_SCALE, LayoutDirection.Ltr, states = false)

    @Test fun darkDefaultLtrStates() =
        capture("dark_default_ltr_states", AppearancePreference.Dark, DEFAULT_SCALE, LayoutDirection.Ltr, states = true)

    @Test fun darkDefaultRtlFeed() =
        capture("dark_default_rtl_feed", AppearancePreference.Dark, DEFAULT_SCALE, LayoutDirection.Rtl, states = false)

    @Test fun darkDefaultRtlStates() =
        capture("dark_default_rtl_states", AppearancePreference.Dark, DEFAULT_SCALE, LayoutDirection.Rtl, states = true)

    @Test fun darkLargeLtrFeed() =
        capture("dark_large_ltr_feed", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Ltr, states = false)

    @Test fun darkLargeLtrStates() =
        capture("dark_large_ltr_states", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Ltr, states = true)

    @Test fun darkLargeRtlFeed() =
        capture("dark_large_rtl_feed", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Rtl, states = false)

    @Test fun darkLargeRtlStates() =
        capture("dark_large_rtl_states", AppearancePreference.Dark, LARGE_SCALE, LayoutDirection.Rtl, states = true)

    @Test fun amoledDefaultLtrFeed() =
        capture(
            "amoled_default_ltr_feed",
            AppearancePreference.Amoled,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
            states = false,
        )

    @Test fun amoledDefaultLtrStates() =
        capture(
            "amoled_default_ltr_states",
            AppearancePreference.Amoled,
            DEFAULT_SCALE,
            LayoutDirection.Ltr,
            states = true,
        )

    @Test fun amoledDefaultRtlFeed() =
        capture(
            "amoled_default_rtl_feed",
            AppearancePreference.Amoled,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
            states = false,
        )

    @Test fun amoledDefaultRtlStates() =
        capture(
            "amoled_default_rtl_states",
            AppearancePreference.Amoled,
            DEFAULT_SCALE,
            LayoutDirection.Rtl,
            states = true,
        )

    @Test fun amoledLargeLtrFeed() =
        capture("amoled_large_ltr_feed", AppearancePreference.Amoled, LARGE_SCALE, LayoutDirection.Ltr, states = false)

    @Test fun amoledLargeLtrStates() =
        capture("amoled_large_ltr_states", AppearancePreference.Amoled, LARGE_SCALE, LayoutDirection.Ltr, states = true)

    @Test fun amoledLargeRtlFeed() =
        capture("amoled_large_rtl_feed", AppearancePreference.Amoled, LARGE_SCALE, LayoutDirection.Rtl, states = false)

    @Test fun amoledLargeRtlStates() =
        capture("amoled_large_rtl_states", AppearancePreference.Amoled, LARGE_SCALE, LayoutDirection.Rtl, states = true)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        direction: LayoutDirection,
        states: Boolean,
    ) {
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    Column(Modifier.width(COLUMN_WIDTH.dp).background(LocalScheme.current.ground)) {
                        if (states) {
                            ReplyColumn()
                            StatesColumn()
                            ScrimColumn()
                        } else {
                            MediaColumn()
                            PostRowFixture()
                            PostCardFixture()
                        }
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
        ErrorState(
            title = "Couldn't load",
            body = stringResource(Res.string.ui_error_body),
            onRetry = {},
            icon = OrbinIcons.HomeEmpty,
        )
        SettingsSwitchRow(label = "Show previews", checked = false, onCheckedChange = {})
        SettingsSwitchRow(label = "Show previews", checked = true, onCheckedChange = {})
        SettingsSwitchRow(label = "Show previews", checked = false, onCheckedChange = {}, enabled = false)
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
    MediaRenderer { _, _ ->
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
