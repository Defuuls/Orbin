package com.orbin.ui.boards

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
import com.orbin.core.model.Board
import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.presentation.boards.BoardRow
import com.orbin.presentation.boards.BoardSection
import com.orbin.presentation.boards.BoardSectionKind
import com.orbin.presentation.boards.BoardsData
import com.orbin.presentation.copy.MessageKey
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.state.UiError
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-mdpi")
class BoardsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun directory() = capture("directory", ScreenState.Content(sampleDirectory()))

    @Test
    fun darkRtl() = capture("dark_rtl", ScreenState.Content(rtlDirectory()), direction = LayoutDirection.Rtl)

    @Test
    fun darkLarge() = capture("dark_large", ScreenState.Content(largeDirectory()), scale = LARGE)

    @Test
    fun lightLarge() =
        capture(
            "light_large",
            ScreenState.Content(largeDirectory()),
            preference = AppearancePreference.Light,
            scale = LARGE,
        )

    @Test
    fun amoledLarge() =
        capture(
            "amoled_large",
            ScreenState.Content(largeDirectory()),
            preference = AppearancePreference.Amoled,
            scale = LARGE,
        )

    @Test
    fun skeleton() = capture("skeleton", ScreenState.Loading)

    @Test
    fun empty() = capture("empty", ScreenState.Empty(MessageKey.EMPTY_NO_BOARDS))

    @Test
    fun error() =
        capture(
            "error",
            ScreenState.Failed(UiError(MessageKey.ERROR_OFFLINE_TITLE, MessageKey.ERROR_OFFLINE_DETAIL)),
        )

    private fun capture(
        name: String,
        state: ScreenState<BoardsData>,
        preference: AppearancePreference = AppearancePreference.Dark,
        scale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = preference, textScale = scale) {
                    BoardsContent(
                        state = state,
                        onIntent = {},
                        modifier = Modifier.width(PHONE.dp).height(PHONE_HEIGHT.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/boards_$name.png")
    }
}

private fun sampleDirectory() =
    BoardsData(
        query = "",
        sections =
            listOf(
                BoardSection(
                    kind = BoardSectionKind.Favorites,
                    siteName = null,
                    rows = listOf(board("fav", "Favorites example", favorite = true)),
                ),
                BoardSection(
                    kind = BoardSectionKind.Site,
                    siteName = "4chan",
                    rows =
                        listOf(
                            board("g", "Technology", favorite = true),
                            board("wsg", "Worksafe GIF", favorite = false, followed = true),
                        ),
                ),
            ),
        noMatch = false,
        request = null,
    )

private fun largeDirectory(): BoardsData {
    val directory = sampleDirectory()
    return directory.copy(
        sections =
            directory.sections.map { section ->
                if (section.kind != BoardSectionKind.Site) {
                    section
                } else {
                    section.copy(
                        rows =
                            listOf(
                                board("g", "Technology", favorite = true),
                                board("tel", "Telecommunications"),
                                board("r", "Random", nsfw = true),
                                board("wsg", "Worksafe GIF", favorite = false, followed = true),
                            ),
                    )
                }
            },
    )
}

private fun rtlDirectory() =
    BoardsData(
        query = "",
        sections =
            listOf(
                BoardSection(
                    kind = BoardSectionKind.Site,
                    siteName = "4chan",
                    rows =
                        listOf(
                            board("g", "Technology"),
                            board("b", "דיון >>15 https://example.com/orbin"),
                            board("r", "Random", nsfw = true),
                            board("h", "ערוץ", nsfw = true),
                        ),
                ),
            ),
        noMatch = false,
        request = null,
    )

private fun board(
    code: String,
    title: String,
    favorite: Boolean = false,
    followed: Boolean = false,
    nsfw: Boolean = false,
) = BoardRow(
    providerId = ProviderId("fourchan"),
    siteName = "4chan",
    baseUrl = "https://boards.4chan.org",
    board = Board(BoardId(code), title, isNsfw = nsfw),
    favorite = favorite,
    followed = followed,
)

private const val PHONE = 390
private const val PHONE_HEIGHT = 844
private const val LARGE = 2f
