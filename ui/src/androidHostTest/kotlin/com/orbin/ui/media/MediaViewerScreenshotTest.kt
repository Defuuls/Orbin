package com.orbin.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.media.PageLoad
import com.orbin.presentation.media.ViewerActions
import com.orbin.presentation.media.ViewerFile
import com.orbin.presentation.media.ViewerKind
import com.orbin.presentation.media.ViewerLoad
import com.orbin.presentation.media.ViewerState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hooks for the 65 media viewer goldens. The PNGs are recorded later; this test does not add them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
class MediaViewerScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun image() = capture("image", ViewerKind.Image, ViewerLoad.Ready, chrome = true, spoiler = false)

    @Test fun chromeHidden() =
        capture(
            "chrome_hidden",
            ViewerKind.Image,
            ViewerLoad.Ready,
            chrome = false,
            spoiler = false,
        )

    @Test fun spoiler() = capture("spoiler", ViewerKind.Image, ViewerLoad.Ready, chrome = true, spoiler = true)

    @Test fun videoStill() = capture("video_still", ViewerKind.Video, ViewerLoad.Ready, chrome = true, spoiler = false)

    @Test fun loading() = capture("loading", ViewerKind.Image, ViewerLoad.Loading, chrome = true, spoiler = false)

    @Test fun failed() = capture("failed", ViewerKind.Image, ViewerLoad.Failed, chrome = true, spoiler = false)

    private fun capture(
        name: String,
        kind: ViewerKind,
        phase: ViewerLoad,
        chrome: Boolean,
        spoiler: Boolean,
    ) {
        val files = sampleFiles(kind, spoiler)
        val selected = mutableStateOf(windowsFor(name).first())
        composeRule.setContent {
            val window = selected.value
            CompositionLocalProvider(LocalLayoutDirection provides window.direction) {
                OrbinTheme(preference = window.preference, textScale = window.scale) {
                    CompositionLocalProvider(LocalViewerFrames provides stillFrames) {
                        Box(Modifier.width(window.width.dp).height(window.height.dp)) {
                            MediaViewerScreen(
                                files = files,
                                state = shotState(chrome, phase, files[PAGE].key),
                                onIntent = {},
                                actions = ViewerActions(),
                                requestBytes = phase == ViewerLoad.Ready,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
        windowsFor(name).forEach { window ->
            selected.value = window
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage(
                "src/androidHostTest/screenshots/media_viewer_${name}_${window.label}.png",
            )
        }
    }
}

private const val PAGE = 1

private val stillFrames =
    ViewerFrames { _, _, _, _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF2F5D8C)))
    }

private fun shotState(
    chrome: Boolean,
    phase: ViewerLoad,
    key: String,
) = ViewerState(
    index = PAGE,
    chrome = chrome,
    loads =
        mapOf(
            key to
                PageLoad(
                    phase = phase,
                    network = phase == ViewerLoad.Failed,
                    failures = if (phase == ViewerLoad.Failed) 3 else 0,
                ),
        ),
)

private fun sampleFiles(
    kind: ViewerKind,
    spoiler: Boolean,
): List<ViewerFile> =
    List(FILE_COUNT) { index ->
        ViewerFile(
            key = "file-$index",
            name = if (index == PAGE) LONG_NAME else "file-$index.jpg",
            url = "https://example.com/$index.jpg",
            still = "https://example.com/$index.jpg",
            width = 1200,
            height = 800,
            sizeBytes = 240_000,
            kind = if (index == PAGE) kind else ViewerKind.Image,
            spoiler = index == PAGE && spoiler,
        )
    }

private const val FILE_COUNT = 7
private const val LONG_NAME = "evening-board-capture-very-long-file-name.jpg"

private data class Window(
    val label: String,
    val preference: AppearancePreference,
    val scale: Float,
    val width: Int,
    val height: Int,
    val direction: LayoutDirection,
)

private val baseWindows =
    listOf(
        Window("dark_600", AppearancePreference.Dark, 1f, 600, 640, LayoutDirection.Ltr),
        Window("light_600", AppearancePreference.Light, 1f, 600, 640, LayoutDirection.Ltr),
        Window("dark_700", AppearancePreference.Dark, 1f, 700, 640, LayoutDirection.Ltr),
        Window("light_700", AppearancePreference.Light, 1f, 700, 640, LayoutDirection.Ltr),
        Window("dark_840", AppearancePreference.Dark, 1f, 840, 640, LayoutDirection.Ltr),
        Window("light_840", AppearancePreference.Light, 1f, 840, 640, LayoutDirection.Ltr),
        Window("dark_1024", AppearancePreference.Dark, 1f, 1024, 640, LayoutDirection.Ltr),
        Window("light_1024", AppearancePreference.Light, 1f, 1024, 640, LayoutDirection.Ltr),
        Window("rtl_840", AppearancePreference.Dark, 1f, 840, 640, LayoutDirection.Rtl),
        Window("large_1024", AppearancePreference.Dark, 2f, 1024, 900, LayoutDirection.Ltr),
    )

private val amoled = Window("amoled_840", AppearancePreference.Amoled, 1f, 840, 640, LayoutDirection.Ltr)
private val large600 = Window("large_600", AppearancePreference.Dark, 2f, 600, 640, LayoutDirection.Ltr)

private fun windowsFor(name: String): List<Window> =
    when (name) {
        "image" -> baseWindows + amoled + large600
        "spoiler", "video_still" -> baseWindows + amoled
        "failed" -> baseWindows + large600
        else -> baseWindows
    }
