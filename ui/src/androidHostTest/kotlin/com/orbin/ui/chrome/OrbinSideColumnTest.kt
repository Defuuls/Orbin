package com.orbin.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.orbin.presentation.nav.RootTab
import com.orbin.presentation.nav.RootTabsState
import com.orbin.presentation.nav.TabFlags
import com.orbin.ui.keyboard.KeyboardShortcuts
import com.orbin.ui.keyboard.ShortcutTags
import com.orbin.ui.root.OrbinRoot
import com.orbin.ui.root.RootTags
import com.orbin.ui.theme.OrbinTheme
import com.orbin.ui.tokens.AppearancePreference
import com.orbin.ui.tokens.OrbinMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w1280dp-h900dp-mdpi")
class OrbinSideColumnTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val favorite = SideFavorite("fourchan", "g", "g", "Technology")

    @Test
    fun railIs80DpWithoutLabelsOrFavoritesAndShowsATooltip() {
        show(width = 700, favoriteSelected = null)
        val column = composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.RAIL.toFloat(), (column.right - column.left).value, 0.5f)
        composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).assertDoesNotExist()
        composeRule.onNodeWithTag(ChromeTags.SIDE_FAVORITES).assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        val item = composeRule.onNodeWithTag(ChromeTags.sideItem("Home"))
        val bounds = item.getUnclippedBoundsInRoot()
        assertTrue((bounds.right - bounds.left).value >= OrbinMetrics.TOUCH_ANDROID.toFloat())
        assertTrue((bounds.bottom - bounds.top).value >= OrbinMetrics.TOUCH_ANDROID.toFloat())
        item.performMouseInput { enter(center) }
        composeRule.onNodeWithTag(ChromeTags.TOOLTIP).assertIsDisplayed()
    }

    @Test
    fun labeledSidebarShowsFavoritesAndDoesNotTooltipTheRow() {
        var picked by mutableStateOf<String?>(null)
        show(width = 840, onFavorite = { picked = it.key })
        val column = composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SIDEBAR.toFloat(), (column.right - column.left).value, 0.5f)
        composeRule.onNodeWithTag(ChromeTags.BOTTOM_NAV).assertDoesNotExist()
        composeRule.onNodeWithText("FAVORITES").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithTag(ChromeTags.sideItem("Home")).performMouseInput { enter(center) }
        composeRule.onNodeWithTag(ChromeTags.TOOLTIP).assertDoesNotExist()
        composeRule.onNodeWithTag(ChromeTags.sideItem(favorite.key)).performClick()
        composeRule.waitForIdle()
        assertEquals(favorite.key, picked)
        composeRule.onNodeWithTag(ChromeTags.sideItem(favorite.key)).assertIsSelected()
        composeRule.onNodeWithTag(ChromeTags.sideItem("Boards")).assertIsNotSelected()
    }

    @Test
    fun wideSidebarIs280Dp() {
        show(width = 1200)
        val column = composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).getUnclippedBoundsInRoot()
        assertEquals(OrbinMetrics.SIDEBAR_WIDE.toFloat(), (column.right - column.left).value, 0.5f)
    }

    @Test
    fun rtlPutsTheColumnAndTheIndicatorOnTheStartEdge() {
        show(width = 840, rtl = true)
        val root = composeRule.onNodeWithTag(RootTags.ROOT).getUnclippedBoundsInRoot()
        val column = composeRule.onNodeWithTag(ChromeTags.SIDE_COLUMN).getUnclippedBoundsInRoot()
        val item = composeRule.onNodeWithTag(ChromeTags.sideItem("Home")).getUnclippedBoundsInRoot()
        assertEquals(root.right.value, column.right.value, 0.5f)
        assertTrue(column.left.value > root.left.value)
        val image = composeRule.onNodeWithTag(ChromeTags.sideItem("Home")).captureToImage()
        val scale = image.width / (item.right - item.left).value
        val x = (image.width - 2).coerceAtLeast(0)
        assertEquals(ACCENT_MARK, image.argb(x, image.height / 2))
        assertTrue(scale > 0f)
    }

    @Test
    fun upAndDownMoveTheSidebarAndLeaveTheFeedAlone() {
        var tab by mutableStateOf(RootTab.Home)
        val feed = mutableListOf<String>()
        show(width = 840, onSelect = { tab = it }, feedMoves = feed)
        composeRule.onNodeWithTag(ShortcutTags.ROOT).performKeyInput {
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }
        composeRule.waitForIdle()
        assertEquals(RootTab.Boards, tab)
        assertTrue(feed.isEmpty())
    }

    @Test
    fun hoverFillsTheItemWithTextAtHoverAlpha() {
        show(width = 840)
        val item = composeRule.onNodeWithTag(ChromeTags.sideItem("Library"))
        val before = item.captureToImage()
        item.performMouseInput { enter(center) }
        val after = item.captureToImage()
        val x = after.width / 2
        val y = after.height / 2
        assertTrue(before.argb(x, y) != after.argb(x, y))
    }

    private fun show(
        width: Int,
        rtl: Boolean = false,
        favoriteSelected: String? = null,
        onSelect: (RootTab) -> Unit = {},
        onFavorite: (SideFavorite) -> Unit = {},
        feedMoves: MutableList<String>? = null,
    ) {
        val state = RootTabsState(RootTab.Home, setOf(RootTab.Home), existingTab = RootTab.Home)
        composeRule.setContent {
            var currentFavorite by remember { mutableStateOf(favoriteSelected) }
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                OrbinTheme(preference = AppearancePreference.Dark) {
                    Box(Modifier.size(width.dp, 640.dp)) {
                        OrbinRoot(
                            state = state,
                            onSelect = {
                                currentFavorite = null
                                onSelect(it)
                            },
                            existing = {
                                if (feedMoves != null) {
                                    KeyboardShortcuts(onShortcut = { feedMoves += it.name }) {
                                        Box(Modifier.fillMaxSize())
                                    }
                                }
                            },
                            redesigned = {},
                            flags = TabFlags(feed = false, boards = false, library = false, settings = false),
                            insets =
                                androidx.compose.foundation.layout
                                    .WindowInsets(0.dp),
                            favorites = listOf(favorite),
                            selectedFavorite = currentFavorite,
                            onSelectFavorite = {
                                currentFavorite = it.key
                                onFavorite(it)
                            },
                            onClearFavorite = { currentFavorite = null },
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val ACCENT_MARK = 0xFF8B5CF6.toInt()
    }
}

private fun ImageBitmap.argb(
    x: Int,
    y: Int,
): Int {
    val buffer = IntArray(1)
    readPixels(buffer, startX = x, startY = y, width = 1, height = 1)
    return buffer[0]
}
