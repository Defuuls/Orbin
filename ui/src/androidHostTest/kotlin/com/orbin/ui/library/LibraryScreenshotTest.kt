package com.orbin.ui.library

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryFileRow
import com.orbin.presentation.library.LibraryMediaKind
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryThreadRow
import com.orbin.presentation.library.LibraryTransferRow
import com.orbin.presentation.library.LibraryTransferStatus
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import kotlinx.datetime.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Library in dark, AMOLED and light, including empty, error, sheet, overflow, RTL and large type. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class LibraryScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun pinLocaleAndZone() {
        Locale.setDefault(Locale.US)
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(PINNED_ZONE))
    }

    @Test fun dark() = capture("dark", AppearancePreference.Dark)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled)

    @Test fun light() = capture("light", AppearancePreference.Light)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, textScale = LARGE)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, textScale = LARGE)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, textScale = LARGE)

    @Test fun savedDark() = capture("saved_dark", AppearancePreference.Dark, state = content(savedPage()))

    @Test fun savedLight() = capture("saved_light", AppearancePreference.Light, state = content(savedPage()))

    @Test fun savedAmoled() = capture("saved_amoled", AppearancePreference.Amoled, state = content(savedPage()))

    @Test fun historyDark() = capture("history_dark", AppearancePreference.Dark, state = content(historyPage()))

    @Test fun historyLight() = capture("history_light", AppearancePreference.Light, state = content(historyPage()))

    @Test fun historyAmoled() = capture("history_amoled", AppearancePreference.Amoled, state = content(historyPage()))

    @Test fun downloadsDark() = capture("downloads_dark", AppearancePreference.Dark, state = content(downloadsPage()))

    @Test fun downloadsLight() =
        capture(
            "downloads_light",
            AppearancePreference.Light,
            state = content(downloadsPage()),
        )

    @Test fun downloadsAmoled() =
        capture(
            "downloads_amoled",
            AppearancePreference.Amoled,
            state = content(downloadsPage()),
        )

    @Test fun downloadsRtlDark() =
        capture(
            "downloads_rtl_dark",
            AppearancePreference.Dark,
            rtl = true,
            state = content(downloadsPage()),
        )

    @Test fun downloadsLarge() =
        capture(
            "downloads_dark_large",
            AppearancePreference.Dark,
            textScale = LARGE,
            state = content(downloadsPage()),
        )

    @Test fun emptyWatchedDark() =
        capture("empty_watched_dark", AppearancePreference.Dark, state = content(emptyPage(LibraryTab.WATCHED)))

    @Test fun emptyWatchedLight() =
        capture("empty_watched_light", AppearancePreference.Light, state = content(emptyPage(LibraryTab.WATCHED)))

    @Test fun emptyWatchedAmoled() =
        capture("empty_watched_amoled", AppearancePreference.Amoled, state = content(emptyPage(LibraryTab.WATCHED)))

    @Test fun emptySavedDark() =
        capture("empty_saved_dark", AppearancePreference.Dark, state = content(emptyPage(LibraryTab.SAVED)))

    @Test fun emptySavedLight() =
        capture("empty_saved_light", AppearancePreference.Light, state = content(emptyPage(LibraryTab.SAVED)))

    @Test fun emptySavedAmoled() =
        capture("empty_saved_amoled", AppearancePreference.Amoled, state = content(emptyPage(LibraryTab.SAVED)))

    @Test fun emptyHistoryDark() =
        capture("empty_history_dark", AppearancePreference.Dark, state = content(emptyPage(LibraryTab.HISTORY)))

    @Test fun emptyHistoryLight() =
        capture("empty_history_light", AppearancePreference.Light, state = content(emptyPage(LibraryTab.HISTORY)))

    @Test fun emptyHistoryAmoled() =
        capture("empty_history_amoled", AppearancePreference.Amoled, state = content(emptyPage(LibraryTab.HISTORY)))

    @Test fun emptyDownloadsDark() =
        capture("empty_downloads_dark", AppearancePreference.Dark, state = content(emptyPage(LibraryTab.DOWNLOADS)))

    @Test fun emptyDownloadsLight() =
        capture("empty_downloads_light", AppearancePreference.Light, state = content(emptyPage(LibraryTab.DOWNLOADS)))

    @Test fun emptyDownloadsAmoled() =
        capture("empty_downloads_amoled", AppearancePreference.Amoled, state = content(emptyPage(LibraryTab.DOWNLOADS)))

    @Test fun emptyRtlDark() =
        capture(
            "empty_rtl_dark",
            AppearancePreference.Dark,
            rtl = true,
            state = content(emptyPage(LibraryTab.WATCHED)),
        )

    @Test fun sortDark() = capture("sort_dark", AppearancePreference.Dark, state = content(sortPage()))

    @Test fun errorDark() = capture("error_dark", AppearancePreference.Dark, state = failed())

    @Test fun errorLight() = capture("error_light", AppearancePreference.Light, state = failed())

    @Test fun errorAmoled() = capture("error_amoled", AppearancePreference.Amoled, state = failed())

    @Test fun sheetDark() =
        capture("sheet_dark", AppearancePreference.Dark, state = content(samplePage().copy(pendingClear = true)))

    @Test fun sheetLight() =
        capture("sheet_light", AppearancePreference.Light, state = content(samplePage().copy(pendingClear = true)))

    @Test fun sheetAmoled() =
        capture("sheet_amoled", AppearancePreference.Amoled, state = content(samplePage().copy(pendingClear = true)))

    @Test fun overflowDark() = capture("overflow_dark", AppearancePreference.Dark, openOverflow = true)

    @Test fun overflowLight() = capture("overflow_light", AppearancePreference.Light, openOverflow = true)

    @Test fun overflowAmoled() = capture("overflow_amoled", AppearancePreference.Amoled, openOverflow = true)

    @Test fun rtlDark() = capture("rtl_dark", AppearancePreference.Dark, rtl = true, state = content(bidiPage()))

    @Test fun rtlLight() = capture("rtl_light", AppearancePreference.Light, rtl = true)

    @Test fun rtlAmoled() = capture("rtl_amoled", AppearancePreference.Amoled, rtl = true)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float = 1f,
        rtl: Boolean = false,
        openOverflow: Boolean = false,
        state: ScreenState<LibraryPage> = content(samplePage()),
    ) {
        val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
        composeRule.setContent {
            CompositionLocalProvider(
                LocalLibraryTime provides pinnedLibraryTime(),
                LocalLayoutDirection provides direction,
            ) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    LibraryScreen(
                        state = state,
                        onIntent = {},
                        modifier = Modifier.width(PHONE_WIDTH.dp).height(PHONE_HEIGHT.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        if (openOverflow) {
            composeRule.onNodeWithContentDescription("More").performClick()
            composeRule.waitForIdle()
        }
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/library_$name.png")
    }
}

private fun content(page: LibraryPage): ScreenState<LibraryPage> = ScreenState.Content(page)

private fun failed(): ScreenState<LibraryPage> =
    ScreenState.Failed(UiError(MessageKey.ERROR_UNKNOWN_TITLE, MessageKey.ERROR_UNKNOWN_DETAIL))

private fun samplePage(): LibraryPage =
    LibraryPage(
        tab = LibraryTab.WATCHED,
        ready = true,
        newestFirst = true,
        refreshing = false,
        watchedUnread = 2,
        threads = listOf(watchedFixture, deletedFixture),
        transfers = emptyList(),
        files = emptyList(),
        pendingClear = false,
        revealedFileIds = emptySet(),
        scrollToken = 0,
        showSavedFiles = true,
    )

private fun savedPage(): LibraryPage =
    samplePage().copy(
        tab = LibraryTab.SAVED,
        watchedUnread = 0,
        threads = listOf(watchedFixture.copy(id = "site/g/9", title = "Kept", unread = 0, watched = false)),
    )

private fun historyPage(): LibraryPage =
    samplePage().copy(
        tab = LibraryTab.HISTORY,
        watchedUnread = 0,
        threads =
            listOf(
                watchedFixture.copy(
                    id = "site/g/4",
                    title = "Opened once",
                    unread = 0,
                    availability = LibraryAvailability.ARCHIVED,
                    watched = false,
                    saved = false,
                ),
            ),
    )

private fun downloadsPage(): LibraryPage =
    samplePage().copy(
        tab = LibraryTab.DOWNLOADS,
        watchedUnread = 0,
        threads = emptyList(),
        transfers = listOf(LibraryTransferRow(7, "clip.webm", LibraryTransferStatus.FAILED, null, TIME)),
        files =
            listOf(
                LibraryFileRow(
                    id = "clip",
                    fileName = "clip.jpg",
                    boardId = "g",
                    timeMillis = TIME,
                    covered = false,
                    width = 4,
                    height = 3,
                    kind = LibraryMediaKind.STILL,
                    imageKey = null,
                ),
            ),
    )

private fun bidiPage(): LibraryPage =
    samplePage().copy(
        threads =
            listOf(
                watchedFixture.copy(id = "site/g/3", title = "Sunset on the roof", unread = 0),
                watchedFixture.copy(id = "site/a/8", title = "غروب على السطح", site = "مثال", unread = 0),
                watchedFixture.copy(
                    id = "site/h/9",
                    title = "דיון https://example.com/a >>42",
                    site = "דנה",
                    unread = 1,
                ),
            ),
    )

private fun sortPage(): LibraryPage =
    samplePage().copy(
        newestFirst = false,
        threads =
            listOf(
                watchedFixture.copy(
                    id = "site/g/old",
                    title = "Older thread",
                    timeMillis = TIME - DAY,
                    unread = 0,
                ),
                watchedFixture.copy(
                    id = "site/g/new",
                    title = "Newer thread",
                    timeMillis = TIME,
                    unread = 0,
                ),
            ),
    )

private fun emptyPage(tab: LibraryTab): LibraryPage =
    samplePage().copy(tab = tab, watchedUnread = 0, threads = emptyList(), transfers = emptyList(), files = emptyList())

private const val PHONE_WIDTH = 390
private const val PHONE_HEIGHT = 844
private const val LARGE = 2f
private const val TIME = 1_700_000_000_000L
private const val DAY = 86_400_000L
private const val PINNED_ZONE = "America/New_York"

private fun pinnedLibraryTime(): LibraryTime =
    LibraryTime(
        clock =
            object : kotlin.time.Clock {
                override fun now(): kotlin.time.Instant = kotlin.time.Instant.fromEpochMilliseconds(TIME)
            },
        zone = TimeZone.of(PINNED_ZONE),
    )

private val deletedFixture =
    LibraryThreadRow(
        id = "site/g/2",
        providerId = "site",
        boardId = "g",
        threadId = 2,
        title = "Pruned",
        site = "Example",
        timeMillis = TIME,
        unread = 0,
        availability = LibraryAvailability.DELETED,
        watched = true,
        saved = true,
    )

private val watchedFixture =
    LibraryThreadRow(
        id = "site/g/1",
        providerId = "site",
        boardId = "g",
        threadId = 1,
        title = "A long title that wraps when the font scale is at its largest",
        site = "Example",
        timeMillis = TIME,
        unread = 2,
        availability = LibraryAvailability.LIVE,
        watched = true,
        saved = true,
    )
