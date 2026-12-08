package com.orbin.ui.boards

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.boards_empty_body
import com.orbin.ui.resources.boards_favorite
import com.orbin.ui.resources.boards_favorites
import com.orbin.ui.resources.boards_follow
import com.orbin.ui.resources.boards_followed
import com.orbin.ui.resources.boards_following
import com.orbin.ui.resources.boards_no_match
import com.orbin.ui.resources.boards_nsfw
import com.orbin.ui.resources.boards_open
import com.orbin.ui.resources.boards_open_browser
import com.orbin.ui.resources.boards_refresh
import com.orbin.ui.resources.boards_search
import com.orbin.ui.resources.boards_site_failed
import com.orbin.ui.resources.boards_title
import com.orbin.ui.resources.boards_unfavorite
import com.orbin.ui.theme.OrbinTheme
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Compose resources show a backslash that Android would have eaten. A boards string must be
 * written with a plain apostrophe, and the text the screen loads must not contain `\`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS")
class BoardsStringsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noBoardsStringContainsABackslash() {
        val source = boardsStringFile().readText()
        val written = STRING.findAll(source).associate { it.groupValues[1] to it.groupValues[2] }
        assertTrue(written.isNotEmpty(), "strings_boards.xml has no <string> entries")
        written.forEach { (name, value) ->
            assertFalse(value.contains('\\'), "$name is written as \"$value\"")
        }

        val shown = mutableMapOf<String, String>()
        composeRule.setContent {
            OrbinTheme {
                shown.clear()
                shown.putAll(loadedBoardsStrings())
            }
        }
        composeRule.waitForIdle()
        assertEquals(written.keys, shown.keys)
        shown.forEach { (name, value) ->
            assertFalse(value.contains('\\'), "$name is shown as \"$value\"")
        }
    }

    private companion object {
        val STRING = Regex("""<string name="([^"]+)">([^<]*)</string>""")

        fun boardsStringFile(): File {
            val candidates =
                listOf(
                    File("src/commonMain/composeResources/values/strings_boards.xml"),
                    File("ui/src/commonMain/composeResources/values/strings_boards.xml"),
                )
            return candidates.firstOrNull { it.isFile }
                ?: error("strings_boards.xml not found from ${File(".").absolutePath}")
        }
    }
}

@Composable
private fun loadedBoardsStrings(): Map<String, String> =
    mapOf(
        "boards_title" to stringResource(Res.string.boards_title),
        "boards_search" to stringResource(Res.string.boards_search),
        "boards_refresh" to stringResource(Res.string.boards_refresh),
        "boards_favorites" to stringResource(Res.string.boards_favorites),
        "boards_followed" to stringResource(Res.string.boards_followed),
        "boards_no_match" to stringResource(Res.string.boards_no_match),
        "boards_favorite" to stringResource(Res.string.boards_favorite),
        "boards_unfavorite" to stringResource(Res.string.boards_unfavorite),
        "boards_follow" to stringResource(Res.string.boards_follow),
        "boards_following" to stringResource(Res.string.boards_following),
        "boards_open" to stringResource(Res.string.boards_open),
        "boards_open_browser" to stringResource(Res.string.boards_open_browser),
        "boards_nsfw" to stringResource(Res.string.boards_nsfw),
        "boards_site_failed" to stringResource(Res.string.boards_site_failed, "Example"),
        "boards_empty_body" to stringResource(Res.string.boards_empty_body),
    )
