package com.orbin.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoard
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** First run in dark, AMOLED and light, including the largest font scale. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class FirstRunScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun homeDark() = capture("home_dark", AppearancePreference.Dark, DEFAULT, home())

    @Test fun homeAmoled() = capture("home_amoled", AppearancePreference.Amoled, DEFAULT, home())

    @Test fun homeLight() = capture("home_light", AppearancePreference.Light, DEFAULT, home())

    @Test fun homeDarkRtl() = capture("home_dark_rtl", AppearancePreference.Dark, DEFAULT, home(), LayoutDirection.Rtl)

    @Test fun homeDarkLarge() = capture("home_dark_large", AppearancePreference.Dark, LARGE, home())

    @Test fun homeAmoledLarge() = capture("home_amoled_large", AppearancePreference.Amoled, LARGE, home())

    @Test fun homeLightLarge() = capture("home_light_large", AppearancePreference.Light, LARGE, home())

    @Test fun boardsDark() = capture("boards_dark", AppearancePreference.Dark, DEFAULT, boards())

    @Test fun boardsAmoled() = capture("boards_amoled", AppearancePreference.Amoled, DEFAULT, boards())

    @Test fun boardsLight() = capture("boards_light", AppearancePreference.Light, DEFAULT, boards())

    @Test fun boardsDarkLarge() = capture("boards_dark_large", AppearancePreference.Dark, LARGE, boards())

    @Test fun boardsAmoledLarge() = capture("boards_amoled_large", AppearancePreference.Amoled, LARGE, boards())

    @Test fun boardsLightLarge() = capture("boards_light_large", AppearancePreference.Light, LARGE, boards())

    @Test fun boardsFailedDark() = capture("boards_failed_dark", AppearancePreference.Dark, DEFAULT, failed())

    @Test fun boardsEmptyDark() = capture("boards_empty_dark", AppearancePreference.Dark, DEFAULT, emptyBoards())

    @Test
    fun boardsEmptyDarkRtl() =
        capture("boards_empty_dark_rtl", AppearancePreference.Dark, DEFAULT, emptyBoards(), LayoutDirection.Rtl)

    @Test fun noSitesDark() = capture("no_sites_dark", AppearancePreference.Dark, DEFAULT, noSites())

    @Test
    fun noSitesDarkRtl() =
        capture("no_sites_dark_rtl", AppearancePreference.Dark, DEFAULT, noSites(), LayoutDirection.Rtl)

    @Test fun themeDark() = capture("theme_dark", AppearancePreference.Dark, DEFAULT, themeSheet())

    @Test fun themeLight() = capture("theme_light", AppearancePreference.Light, DEFAULT, themeSheet())

    @Test fun themeAmoled() = capture("theme_amoled", AppearancePreference.Amoled, DEFAULT, themeSheet())

    @Test fun themeDarkLarge() = capture("theme_dark_large", AppearancePreference.Dark, LARGE, themeSheet())

    @Test fun themeFailedDark() = capture("theme_failed_dark", AppearancePreference.Dark, DEFAULT, themeFailed())

    @Test fun privacyDark() = capture("privacy_dark", AppearancePreference.Dark, DEFAULT, privacySheet())

    @Test fun privacyDarkLarge() = capture("privacy_dark_large", AppearancePreference.Dark, LARGE, privacySheet())

    @Test
    fun privacyDarkRtl() =
        capture("privacy_dark_rtl", AppearancePreference.Dark, DEFAULT, privacySheet(), LayoutDirection.Rtl)

    @Test fun homeFailedDark() = capture("home_failed_dark", AppearancePreference.Dark, DEFAULT, homeFailed())

    @Test
    fun boardsDarkRtl() =
        capture("boards_dark_rtl", AppearancePreference.Dark, DEFAULT, hebrewBoards(), LayoutDirection.Rtl)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        state: ScreenState<FirstRun>,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = textScale) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp)) {
                        FirstRunScreen(
                            state,
                            onIntent = {},
                            insets =
                                WindowInsets(
                                    top = OrbinMetrics.TOP_INSET_ANDROID.dp,
                                    bottom = OrbinMetrics.BOTTOM_INSET_ANDROID.dp,
                                ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/first_run_$name.png")
    }
}

private fun home(): ScreenState<FirstRun> = ScreenState.Content(sample(step = FirstRunStep.Home))

private fun themeSheet(): ScreenState<FirstRun> =
    ScreenState.Content(sample(step = FirstRunStep.Home).copy(sheet = FirstRunSheet.Theme, theme = FirstRunTheme.Dark))

private fun themeFailed(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Home).copy(
            sheet = FirstRunSheet.Theme,
            theme = FirstRunTheme.Dark,
            saveError = com.orbin.presentation.firstrun.FirstRunSaveError.Theme,
        ),
    )

private fun homeFailed(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Home).copy(saveError = com.orbin.presentation.firstrun.FirstRunSaveError.Theme),
    )

private fun privacySheet(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Home).copy(sheet = FirstRunSheet.Privacy, saveHistory = true, strictDns = true),
    )

private fun hebrewBoards(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Boards).copy(
            boards =
                FirstRunBoards.Ready(
                    listOf(FirstRunBoard("h", "שלום", "ראו >>12", adult = false)),
                ),
        ),
    )

private fun boards(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Boards).copy(
            boards =
                FirstRunBoards.Ready(
                    listOf(
                        FirstRunBoard("g", "Technology", "Technology and software", adult = false),
                        FirstRunBoard(
                            "long",
                            "A very long board title that has to wrap when the font is at its largest",
                            "A description that also wraps instead of being cut off",
                            adult = true,
                        ),
                    ),
                ),
            following = setOf("g"),
            totalFollowing = 1,
        ),
    )

private fun failed(): ScreenState<FirstRun> =
    ScreenState.Content(
        sample(step = FirstRunStep.Boards).copy(
            boards =
                FirstRunBoards.Failed(
                    UiError(
                        MessageKey.ERROR_OFFLINE_TITLE,
                        MessageKey.ERROR_OFFLINE_DETAIL,
                        MessageKey.ERROR_NETWORK_DNS_HINT,
                    ),
                ),
        ),
    )

private fun emptyBoards(): ScreenState<FirstRun> =
    ScreenState.Content(sample(step = FirstRunStep.Boards).copy(boards = FirstRunBoards.Ready(emptyList())))

private fun noSites(): ScreenState<FirstRun> = ScreenState.Empty(MessageKey.EMPTY_NO_SITES)

private fun sample(step: FirstRunStep) =
    FirstRun(
        step = step,
        theme = FirstRunTheme.Dark,
        saveHistory = true,
        strictDns = false,
        sites = listOf(FirstRunSite("fourchan", "4chan"), FirstRunSite("lainchan", "lainchan")),
        selectedSiteId = "fourchan",
        boards = FirstRunBoards.Loading,
        following = emptySet(),
        totalFollowing = 0,
        saving = false,
        problem = null,
        completed = false,
        browsing = false,
    )

private const val PHONE = 390
private const val PHONE_HEIGHT = 844
private const val DEFAULT = 1f
private const val LARGE = 2f
