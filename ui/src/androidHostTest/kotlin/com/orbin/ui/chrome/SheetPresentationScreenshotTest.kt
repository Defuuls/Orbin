package com.orbin.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.AppSettings
import com.orbin.core.model.BoardId
import com.orbin.core.model.CatalogMode
import com.orbin.core.model.CatalogSort
import com.orbin.core.model.ProviderId
import com.orbin.presentation.catalog.CatalogData
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.firstrun.FirstRun
import com.orbin.presentation.firstrun.FirstRunBoards
import com.orbin.presentation.firstrun.FirstRunSheet
import com.orbin.presentation.firstrun.FirstRunSite
import com.orbin.presentation.firstrun.FirstRunStep
import com.orbin.presentation.firstrun.FirstRunTheme
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.settings.SettingPlatform
import com.orbin.presentation.settings.SettingsCatalog
import com.orbin.presentation.settings.SettingsPage
import com.orbin.presentation.settings.SettingsSnapshot
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.catalog.CatalogContent
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.feed.sample
import com.orbin.ui.library.LibraryScreen
import com.orbin.ui.onboarding.FirstRunScreen
import com.orbin.ui.settings.SettingsScreen
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Sheet goldens at the phase 3 window classes. 600 is the phone sheet. 700 and wider, when the
 * window is at least 600 tall, fill the window.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SheetPresentationScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun windowDark600() = window("dark_600", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun windowLight600() = window("light_600", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun windowDark700() = window("dark_700", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun windowLight700() = window("light_700", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun windowDark840() = window("dark_840", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun windowLight840() = window("light_840", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun windowDark1024() = window("dark_1024", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun windowLight1024() = window("light_1024", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun windowRtl840() = window("rtl_840", AppearancePreference.Dark, 1f, rtl = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun windowLarge1024() = window("large_1024", AppearancePreference.Dark, LARGE, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun feedDark600() = feed("dark_600", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun feedLight600() = feed("light_600", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun feedDark700() = feed("dark_700", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun feedLight700() = feed("light_700", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun catalogDark600() = catalog("dark_600", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun catalogLight600() = catalog("light_600", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun catalogDark700() = catalog("dark_700", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun catalogLight700() = catalog("light_700", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun libraryDark600() = library("dark_600", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun libraryLight600() = library("light_600", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun libraryDark700() = library("dark_700", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun libraryLight700() = library("light_700", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun settingsDark600() = settings("dark_600", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun settingsLight600() = settings("light_600", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun settingsDark700() = settings("dark_700", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun settingsLight700() = settings("light_700", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun settingsDark840() = settings("dark_840", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun settingsLight840() = settings("light_840", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun settingsDark1024() = settings("dark_1024", AppearancePreference.Dark, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun settingsLight1024() = settings("light_1024", AppearancePreference.Light, 1f, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun settingsRtl840() = settings("rtl_840", AppearancePreference.Dark, 1f, rtl = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun settingsLarge1024() = settings("large_1024", AppearancePreference.Dark, LARGE, rtl = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun firstRunDark600() = firstRun("dark_600", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun firstRunLight600() = firstRun("light_600", AppearancePreference.Light, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun firstRunDark700() = firstRun("dark_700", AppearancePreference.Dark, 1f)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun firstRunLight700() = firstRun("light_700", AppearancePreference.Light, 1f)

    private fun window(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
    ) {
        capture("window_$name", preference, scale, rtl, dialog = false) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(com.orbin.ui.theme.LocalScheme.current.scrim))
                OrbinSheet(onDismiss = {}, reserveIconSlot = true, modifier = Modifier.align(Alignment.BottomCenter)) {
                    OrbinSheetRow(label = "Dark", selected = true, onClick = {}, icon = OrbinIcons.Layout)
                    OrbinSheetRow(label = "Light", selected = false, onClick = {})
                    OrbinSheetRow(label = "AMOLED", selected = false, onClick = {}, icon = OrbinIcons.Watch)
                }
            }
        }
    }

    private fun feed(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        capture("feed_$name", preference, scale, rtl = false, dialog = false) {
            FeedScreen(
                state = ScreenState.Content(sample(FeedLayout.Card, sheet = true)),
                onIntent = {},
            )
        }
    }

    private fun catalog(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        capture("catalog_$name", preference, scale, rtl = false, dialog = false) {
            CatalogContent(title = "/wsg/", state = ScreenState.Content(sortOpen()), onIntent = {})
        }
    }

    private fun library(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        capture("library_$name", preference, scale, rtl = false, dialog = false) {
            LibraryScreen(state = ScreenState.Content(clearPage()), onIntent = {})
        }
    }

    private fun settings(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
    ) {
        capture("settings_$name", preference, scale, rtl, dialog = true) {
            SettingsScreen(state = ScreenState.Content(choicePage()), onIntent = {})
        }
    }

    private fun firstRun(
        name: String,
        preference: AppearancePreference,
        scale: Float,
    ) {
        capture("first_run_$name", preference, scale, rtl = false, dialog = false) {
            FirstRunScreen(
                state = ScreenState.Content(themeSheet()),
                onIntent = {},
                insets =
                    WindowInsets(
                        top = OrbinMetrics.TOP_INSET_ANDROID.dp,
                        bottom = OrbinMetrics.BOTTOM_INSET_ANDROID.dp,
                    ),
            )
        }
    }

    private fun capture(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
        dialog: Boolean,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                OrbinTheme(preference = preference, textScale = scale) {
                    Box(Modifier.fillMaxSize(), content = { content() })
                }
            }
        }
        composeRule.waitForIdle()
        val node = if (dialog) composeRule.onNodeWithTag(ChromeTags.SHEET) else composeRule.onRoot()
        node.captureRoboImage("src/androidHostTest/screenshots/sheet_$name.png")
    }
}

private fun sortOpen() =
    CatalogData(
        providerId = ProviderId("fourchan"),
        boardId = BoardId("wsg"),
        title = "Example board",
        siteName = "4chan",
        threadCount = 1,
        description = "",
        bumpLimit = null,
        imageLimit = null,
        pageCount = null,
        sort = CatalogSort.BUMP_ORDER,
        mode = CatalogMode.GRID,
        query = "",
        favorite = false,
        rows = emptyList(),
        noMatch = false,
        searching = false,
        sortOpen = true,
        aboutOpen = false,
        refreshError = null,
        request = null,
    )

private fun clearPage() =
    LibraryPage(
        tab = LibraryTab.WATCHED,
        ready = true,
        newestFirst = true,
        refreshing = false,
        watchedUnread = 0,
        threads = emptyList(),
        transfers = emptyList(),
        files = emptyList(),
        pendingClear = true,
        revealedFileIds = emptySet(),
        scrollToken = 0,
        showSavedFiles = true,
    )

private fun choicePage(): SettingsPage {
    val snapshot = SettingsSnapshot(settings = AppSettings(), device = SettingPlatform.ANDROID, layoutName = "Cards")
    return SettingsPage(snapshot = snapshot, rows = SettingsCatalog.rows(snapshot), openChoiceId = "themeMode")
}

private fun themeSheet() =
    FirstRun(
        step = FirstRunStep.Home,
        theme = FirstRunTheme.Dark,
        saveHistory = true,
        strictDns = false,
        sites = listOf(FirstRunSite("fourchan", "4chan")),
        selectedSiteId = "fourchan",
        boards = FirstRunBoards.Loading,
        following = emptySet(),
        totalFollowing = 0,
        saving = false,
        problem = null,
        completed = false,
        browsing = false,
        sheet = FirstRunSheet.Theme,
    )

private const val LARGE = 2f
