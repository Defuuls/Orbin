package com.orbin.ui.library

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.library.LibraryAvailability
import com.orbin.presentation.library.LibraryPage
import com.orbin.presentation.library.LibraryTab
import com.orbin.presentation.library.LibraryThreadRow
import com.orbin.presentation.state.ScreenState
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

/** Library in dark, AMOLED and light, and at the largest font scale. */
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

    @Test fun dark() = capture("dark", AppearancePreference.Dark, 1f)

    @Test fun amoled() = capture("amoled", AppearancePreference.Amoled, 1f)

    @Test fun light() = capture("light", AppearancePreference.Light, 1f)

    @Test fun darkLarge() = capture("dark_large", AppearancePreference.Dark, LARGE)

    @Test fun amoledLarge() = capture("amoled_large", AppearancePreference.Amoled, LARGE)

    @Test fun lightLarge() = capture("light_large", AppearancePreference.Light, LARGE)

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLibraryTime provides pinnedLibraryTime()) {
                OrbinTheme(preference = preference, textScale = textScale) {
                    LibraryScreen(
                        state = ScreenState.Content(samplePage()),
                        onIntent = {},
                        modifier = Modifier.width(PHONE_WIDTH.dp).height(PHONE_HEIGHT.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/library_$name.png")
    }
}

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

private const val PHONE_WIDTH = 390
private const val PHONE_HEIGHT = 844
private const val LARGE = 2f
private const val TIME = 1_700_000_000_000L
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
