package com.orbin.ui.archive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.archive.ArchiveErrorKind
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.presentation.archive.ArchivePost
import com.orbin.presentation.archive.ArchiveState
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadNotFoundWithArchive
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Archive offer, copy, loading, and error at the window classes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
class ArchiveScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun offerWindows() = capture("offer", offerPage())

    @Test fun loadingWindows() = capture("loading", ArchiveState.Loading)

    @Test fun copyWindows() = capture("copy", copyPage())

    @Test fun error() = capture("error", ArchiveState.Failed(ArchiveFailure(ArchiveErrorKind.Offline)))

    private fun capture(
        name: String,
        state: ArchiveState,
    ) {
        val selected = mutableStateOf(windows.first())
        composeRule.setContent {
            val window = selected.value
            CompositionLocalProvider(LocalLayoutDirection provides window.direction) {
                OrbinTheme(preference = window.preference, textScale = window.scale) {
                    Box(Modifier.width(window.width.dp).height(window.height.dp)) {
                        if (state is ArchiveState.Copy) {
                            ArchiveScreen(state = state, onIntent = {}, onClose = {})
                        } else {
                            ThreadNotFoundWithArchive(
                                title = "Gone",
                                threadState =
                                    ScreenState.Failed(
                                        UiError(
                                            MessageKey.ERROR_NOT_FOUND_TITLE,
                                            MessageKey.ERROR_NOT_FOUND_DETAIL,
                                        ),
                                    ),
                                archiveState = state,
                                onThread = {},
                                onArchive = {},
                            )
                        }
                    }
                }
            }
        }
        windows.forEach { window ->
            selected.value = window
            composeRule.waitForIdle()
            composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/archive_${name}_${window.label}.png")
        }
    }
}

private data class Window(
    val label: String,
    val preference: AppearancePreference,
    val scale: Float,
    val width: Int,
    val height: Int,
    val direction: LayoutDirection,
)

private val windows =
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

private fun offerPage() = ArchiveState.Offer(board = "adv", number = 100L, hostName = "4plebs")

private fun copyPage() =
    ArchiveState.Copy(
        host = "archive.4plebs.org",
        board = "adv",
        number = 100L,
        title = "Daily check",
        posts =
            listOf(
                ArchivePost(id = 100L, author = "Anonymous", body = "Hello there"),
                ArchivePost(id = 101L, author = "", body = "A reply that stays on the archive."),
            ),
    )
