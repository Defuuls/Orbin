@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.orbin.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import com.orbin.presentation.feed.FeedContent
import com.orbin.presentation.feed.FeedHeading
import com.orbin.presentation.feed.FeedLayout
import com.orbin.presentation.state.ScreenState
import com.orbin.presentation.thread.ThreadContent
import com.orbin.presentation.thread.ThreadPost
import com.orbin.presentation.thread.ThreadRun
import com.orbin.presentation.thread.ThreadStyle
import com.orbin.ui.feed.FeedScreen
import com.orbin.ui.feed.FeedTags
import com.orbin.ui.feed.rtlMixed
import com.orbin.ui.feed.sample
import com.orbin.ui.media.MediaRenderer
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.thread.ThreadScreen
import com.orbin.ui.thread.ThreadTags
import com.orbin.ui.tokens.AppearancePreference
import kotlinx.collections.immutable.toPersistentList
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Focus-ring goldens for the screens that draw it. Feed and Thread have no two-pane layout
 * here, so the ring sits on the j/k row in one column. 600 is the phone width. One capture
 * in each set puts that row at the end of the viewport.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class KeyboardFocusScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun feedDark600() = feed("dark_600", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun feedLight600() = feed("light_600", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun feedDark700() = feed("dark_700", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun feedLight700() = feed("light_700", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun feedDark840() = feed("dark_840", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun feedLight840() = feed("light_840", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun feedDark1024() = feed("dark_1024", AppearancePreference.Dark, 1f, rtl = false, last = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun feedLight1024() = feed("light_1024", AppearancePreference.Light, 1f, rtl = false, last = true)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun feedRtl840() = feed("rtl_840", AppearancePreference.Dark, 1f, rtl = true, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun feedLarge1024() = feed("large_1024", AppearancePreference.Dark, LARGE, rtl = false, last = true)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun threadDark600() = thread("dark_600", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w600dp-h640dp-mdpi")
    fun threadLight600() = thread("light_600", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun threadDark700() = thread("dark_700", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w700dp-h640dp-mdpi")
    fun threadLight700() = thread("light_700", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun threadDark840() = thread("dark_840", AppearancePreference.Dark, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun threadLight840() = thread("light_840", AppearancePreference.Light, 1f, rtl = false, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun threadDark1024() = thread("dark_1024", AppearancePreference.Dark, 1f, rtl = false, last = true)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h640dp-mdpi")
    fun threadLight1024() = thread("light_1024", AppearancePreference.Light, 1f, rtl = false, last = true)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h640dp-mdpi")
    fun threadRtl840() = thread("rtl_840", AppearancePreference.Dark, 1f, rtl = true, last = false)

    @Test
    @Config(qualifiers = "en-rUS-w1024dp-h900dp-mdpi")
    fun threadLarge1024() = thread("large_1024", AppearancePreference.Dark, LARGE, rtl = false, last = true)

    private fun feed(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
        last: Boolean,
    ) {
        val page = feedPage(rtl, last)
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction(rtl)) {
                OrbinTheme(preference = preference, textScale = scale, reduceMotion = true) {
                    FeedScreen(
                        state = ScreenState.Content(page),
                        onIntent = {},
                        modifier = Modifier.fillMaxSize(),
                        renderer = swatch,
                    )
                }
            }
        }
        showRing()
        val index = page.posts.indexOfFirst { it.id == page.focusId }
        composeRule.onNodeWithTag(FeedTags.LIST).performScrollToIndex(index)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/feed_keyboard_$name.png")
    }

    private fun thread(
        name: String,
        preference: AppearancePreference,
        scale: Float,
        rtl: Boolean,
        last: Boolean,
    ) {
        val page = threadPage(rtl, last)
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction(rtl)) {
                OrbinTheme(preference = preference, textScale = scale, reduceMotion = true) {
                    ThreadScreen(state = ScreenState.Content(page), onIntent = {}, modifier = Modifier.fillMaxSize())
                }
            }
        }
        showRing()
        val index = page.posts.indexOfFirst { it.id == page.highlightId }
        composeRule.onNodeWithTag(ThreadTags.LIST).performScrollToIndex(index)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/androidHostTest/screenshots/thread_keyboard_$name.png")
    }

    private fun showRing() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput {
            keyDown(Key.MoveEnd)
            keyUp(Key.MoveEnd)
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val LARGE = 2f
    }
}

private fun direction(rtl: Boolean): LayoutDirection = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr

private fun feedPage(
    rtl: Boolean,
    last: Boolean,
): FeedContent {
    val seed = if (rtl) rtlMixed().posts else sample(FeedLayout.Compact, sheet = false).posts
    val posts =
        List(ROWS) { index ->
            val base = seed[index % seed.size]
            base.copy(key = ThreadKey(base.key.provider, base.key.board, ThreadId((index + 1).toLong())))
        }.toPersistentList()
    val focus = if (last) posts.last().id else posts.first().id
    return FeedContent(
        heading = FeedHeading.Home,
        posts = posts,
        layout = FeedLayout.Compact,
        focusId = focus,
        focusToken = 1,
    )
}

private fun threadPage(
    rtl: Boolean,
    last: Boolean,
): ThreadContent {
    val posts = List(ROWS) { index -> threadPost(index + 1L, rtl) }
    val highlight = if (last) posts.last().id else posts.first().id
    return ThreadContent(
        title = if (rtl) keyboardRtlTitle() else "A long thread title",
        board = "g",
        posts = posts,
        newCount = 0,
        highlightId = highlight,
        search = "",
        textSelect = false,
        saved = false,
        watched = false,
        fromSavedCopy = false,
        refreshError = null,
        effect = null,
    )
}

private fun threadPost(
    id: Long,
    rtl: Boolean,
): ThreadPost {
    val text = if (rtl) keyboardRtlTitle() else "Reply $id with enough words to fill a row"
    return ThreadPost(
        id = id,
        opening = id == 1L,
        author = "reader",
        time = "1970-01-01 00:00",
        depth = if (id == 1L) 0 else 1,
        originalPoster = id == 1L,
        fresh = false,
        collapsed = false,
        hiddenChildren = 0,
        body = listOf(ThreadRun.Words(text, ThreadStyle.Plain)),
        plain = text,
        media = emptyList(),
        actions = emptyList(),
    )
}

private val swatch =
    MediaRenderer { _, _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF7C3AED)))
    }

private const val ROWS = 12
