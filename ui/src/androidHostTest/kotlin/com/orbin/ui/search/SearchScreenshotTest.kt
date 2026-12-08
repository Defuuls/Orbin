package com.orbin.ui.search

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.presentation.search.SavedQuery
import com.orbin.presentation.search.SearchContent
import com.orbin.presentation.search.SearchHit
import com.orbin.presentation.search.SearchResultsPhase
import com.orbin.presentation.state.ScreenState
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Results and no-matches, in each theme and at the largest font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h2400dp-mdpi")
class SearchScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun resultsDark() = capture("results_dark", AppearancePreference.Dark, 1f, results())

    @Test fun resultsAmoled() = capture("results_amoled", AppearancePreference.Amoled, 1f, results())

    @Test fun resultsLight() = capture("results_light", AppearancePreference.Light, 1f, results())

    @Test fun resultsDarkLarge() = capture("results_dark_large", AppearancePreference.Dark, LARGE_FONT, results())

    @Test fun resultsAmoledLarge() = capture("results_amoled_large", AppearancePreference.Amoled, LARGE_FONT, results())

    @Test fun resultsLightLarge() = capture("results_light_large", AppearancePreference.Light, LARGE_FONT, results())

    @Test fun noMatchesDark() = capture("nomatch_dark", AppearancePreference.Dark, 1f, noMatches())

    @Test fun noMatchesAmoled() = capture("nomatch_amoled", AppearancePreference.Amoled, 1f, noMatches())

    @Test fun noMatchesLight() = capture("nomatch_light", AppearancePreference.Light, 1f, noMatches())

    @Test fun noMatchesDarkLarge() = capture("nomatch_dark_large", AppearancePreference.Dark, LARGE_FONT, noMatches())

    @Test fun noMatchesAmoledLarge() =
        capture(
            "nomatch_amoled_large",
            AppearancePreference.Amoled,
            LARGE_FONT,
            noMatches(),
        )

    @Test fun noMatchesLightLarge() =
        capture(
            "nomatch_light_large",
            AppearancePreference.Light,
            LARGE_FONT,
            noMatches(),
        )

    private fun capture(
        name: String,
        preference: AppearancePreference,
        textScale: Float,
        state: ScreenState<SearchContent>,
    ) {
        composeRule.setContent {
            OrbinTheme(preference = preference, textScale = textScale) {
                SearchScreen(state = state, onIntent = {}, modifier = Modifier.width(390.dp))
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/search_$name.png")
    }
}

private const val LARGE_FONT = 2f

private fun results(): ScreenState<SearchContent> {
    val rows =
        listOf(
            hit("g", "3h", "Example search result for the query", 64, 12),
            hit(
                "wsg",
                "6h",
                "Another example result with a longer title that wraps",
                120,
                30,
                fresh = 4,
                covered = false,
                video = false,
            ),
            hit(
                "a",
                "9h",
                "Spoiler result: no thumbnail is requested",
                21,
                3,
                fresh = null,
                covered = true,
                video = false,
            ),
            hit("v", "1d", "Example result four", 9, 2, fresh = null, covered = false, video = true),
        )
    return ScreenState.Content(
        SearchContent(
            query = "example",
            matches = rows,
            rows = rows,
            phase = SearchResultsPhase.HITS,
            saved =
                listOf(
                    SavedQuery(1, "example saved search"),
                    SavedQuery(2, "another saved search"),
                ),
        ),
    )
}

private fun noMatches() =
    ScreenState.Content(
        SearchContent(query = "example", phase = SearchResultsPhase.NO_MATCHES),
    )

private fun hit(
    board: String,
    time: String,
    title: String,
    replies: Int,
    files: Int,
    fresh: Int? = null,
    covered: Boolean = false,
    video: Boolean = false,
) = SearchHit(
    id = "$board/$title",
    providerId = "fourchan",
    providerLabel = "4chan",
    board = board,
    thread = 1,
    post = 1,
    title = title,
    snippet = "",
    thumbnailUrl = if (covered) null else "https://example.test/$board.jpg",
    time = time,
    replies = replies,
    files = files,
    freshCount = fresh,
    covered = covered,
    video = video,
)
